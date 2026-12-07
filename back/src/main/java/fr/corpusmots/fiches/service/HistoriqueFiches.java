package fr.corpusmots.fiches.service;

import fr.corpusmots.commun.service.EnseignantCourant;
import fr.corpusmots.commun.service.Section;
import fr.corpusmots.fiches.persistance.Fiche;
import fr.corpusmots.fiches.persistance.FicheRepository;
import fr.corpusmots.preparations.service.PreparationSupprimee;
import fr.corpusmots.referentiels.service.ThemeSupprime;
import fr.corpusmots.vocabulaire.service.CategorieGrammaticale;
import fr.corpusmots.vocabulaire.service.ProvenanceImages;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jboss.logging.Logger;

/**
 * Historique des Fiches (story 4.7, FR-29) : chaque export Word ou PowerPoint réussi y est enregistré par
 * {@link Fiches}, après la génération du fichier, dans une transaction courte ; jamais le fichier, ni le format, ni les
 * Mots retirés (AD-12). Un export identique à la dernière Fiche de l'enseignant (même source, mêmes réglages) ne fait que
 * remettre sa date à jour. Chaque Fiche appartient à l'enseignant qui l'a exportée et lui seul la lit. La suppression de
 * la Préparation source ou du Thème filtré rend la source indisponible, dans la transaction de la suppression (AD-15).
 */
@ApplicationScoped
public class HistoriqueFiches {

    /** Nombre de Fiches rendues par l'historique, les plus récentes (décision de Paul, story 4.7). */
    public static final int TAILLE_HISTORIQUE = 50;

    private static final Logger LOG = Logger.getLogger(HistoriqueFiches.class);

    @Inject
    FicheRepository fiches;

    @Inject
    EnseignantCourant enseignantCourant;

    /**
     * Enregistre l'export réussi de {@code commande} pour l'enseignant courant, déjà validé par {@link Fiches} : la
     * source (Préparation, filtres, ou {@code selection}, déjà normalisée par {@link Fiches} : sans doublon ni nul,
     * dans l'ordre reçu), le libellé de la source pris à l'export, et les réglages (Modèle, Écritures ordonnées sans doublon, article, tri, cartes par page, titre et
     * consigne nettoyés). Si la Fiche la plus récente de l'enseignant a la même source et les mêmes réglages, seules sa
     * date et le libellé de sa source changent ; sinon une nouvelle Fiche est créée. Le verrou de l'historique de
     * l'enseignant, pris d'abord, fait passer deux exports simultanés l'un après l'autre : sans lui, chacun lirait la
     * même dernière Fiche et deux exports identiques créeraient deux lignes.
     */
    @Transactional
    void enregistrer(ExportFicheCommande commande, String titreNettoye, String consigneNettoyee,
            String libelleSource, List<UUID> selection) {
        UUID enseignantId = enseignantCourant.id();
        fiches.verrouillerHistorique(enseignantId);
        Fiche.Source source = source(commande.reglages(), selection, libelleSource);
        Fiche.Reglages reglages = new Fiche.Reglages(commande.reglages().modele().valeur(),
                EcrituresFiche.ordonnees(commande.ecritures()).stream().map(EcritureFiche::valeur)
                        .toArray(String[]::new),
                commande.afficherArticle(), commande.reglages().tri().valeur(), commande.reglages().cartesParPage(),
                titreNettoye == null ? "" : titreNettoye, consigneNettoyee == null ? "" : consigneNettoyee);
        Optional<Fiche> derniere = fiches.derniere(enseignantId);
        if (derniere.isPresent() && memeExport(derniere.get(), source, reglages)) {
            fiches.reexporter(derniere.get().id(), libelleSource);
            return;
        }
        fiches.persist(Fiche.nouvelle(fiches.nouvelIdentifiant(), enseignantId, source, reglages));
    }

    /**
     * Les {@value #TAILLE_HISTORIQUE} Fiches les plus récentes de l'enseignant courant, de la plus récente à la plus
     * ancienne ; vide s'il n'en a aucune. Celles d'un collègue n'y figurent jamais. Une ligne illisible (valeur
     * inconnue, que les contraintes de la table empêchent en principe) est écartée avec un avertissement, sans faire
     * échouer tout l'historique.
     */
    @Transactional
    public List<FicheHistoriqueVue> recentes() {
        return fiches.recentes(enseignantCourant.id(), TAILLE_HISTORIQUE).stream()
                .flatMap(fiche -> vue(fiche).stream())
                .toList();
    }

    /** La Préparation va être supprimée : ses Fiches, de tous les enseignants, n'ont plus de source disponible. */
    @Transactional(Transactional.TxType.MANDATORY)
    void preparationSupprimee(@Observes PreparationSupprimee suppression) {
        fiches.marquerPreparationIndisponible(suppression.preparationId());
    }

    /** Le Thème va être supprimé : les Fiches filtrées sur lui, de tous les enseignants, n'ont plus de source disponible. */
    @Transactional(Transactional.TxType.MANDATORY)
    void themeSupprime(@Observes ThemeSupprime suppression) {
        fiches.marquerThemeIndisponible(suppression.themeId());
    }

    /** Source à enregistrer : la seule source de la commande, validée par {@link Fiches}. */
    private static Fiche.Source source(ApercuFicheCommande reglages, List<UUID> selection, String libelle) {
        if (reglages.preparationId() != null) {
            return new Fiche.Source(TypeSourceFiche.PREPARATION.valeur(), reglages.preparationId(), null, null, null,
                    null, null, libelle);
        }
        FiltresFiche filtres = reglages.filtres();
        if (filtres != null) {
            return new Fiche.Source(TypeSourceFiche.FILTRES.valeur(), null, filtres.provenance().valeur(),
                    filtres.themeId(), filtres.section() == null ? null : filtres.section().valeur(),
                    filtres.categorie() == null ? null : filtres.categorie().valeur(), null, libelle);
        }
        return new Fiche.Source(TypeSourceFiche.SELECTION.valeur(), null, null, null, null, null,
                selection.toArray(UUID[]::new), libelle);
    }

    /** Vrai si la Fiche a cette source (libellé non compris) et ces réglages. */
    private static boolean memeExport(Fiche fiche, Fiche.Source source, Fiche.Reglages reglages) {
        return fiche.sourceType().equals(source.type())
                && Objects.equals(fiche.preparationId(), source.preparationId())
                && Objects.equals(fiche.provenance(), source.provenance())
                && Objects.equals(fiche.themeId(), source.themeId())
                && Objects.equals(fiche.section(), source.section())
                && Objects.equals(fiche.categorie(), source.categorie())
                && Arrays.equals(fiche.imageIds(), source.imageIds())
                && fiche.modele().equals(reglages.modele())
                && Arrays.equals(fiche.ecritures(), reglages.ecritures())
                && fiche.afficherArticle() == reglages.afficherArticle()
                && fiche.tri().equals(reglages.tri())
                && fiche.cartesParPage() == reglages.cartesParPage()
                && fiche.titre().equals(reglages.titre())
                && fiche.consigne().equals(reglages.consigne());
    }

    /** Vue de la Fiche ; vide, avec un avertissement, si une valeur enregistrée est inconnue. */
    private static Optional<FicheHistoriqueVue> vue(Fiche fiche) {
        try {
            return Optional.of(vueLisible(fiche));
        } catch (RuntimeException illisible) {
            LOG.warnf("Fiche %s de l'historique illisible, écartée : %s", fiche.id(), illisible.toString());
            return Optional.empty();
        }
    }

    private static FicheHistoriqueVue vueLisible(Fiche fiche) {
        TypeSourceFiche type = TypeSourceFiche.deValeur(fiche.sourceType()).orElseThrow();
        FiltresFiche filtres = type != TypeSourceFiche.FILTRES ? null
                : new FiltresFiche(ProvenanceImages.deValeur(fiche.provenance()).orElseThrow(), fiche.themeId(),
                        Section.deValeur(fiche.section()).orElse(null),
                        CategorieGrammaticale.deValeur(fiche.categorie()).orElse(null));
        UUID[] imageIds = fiche.imageIds();
        SourceFicheVue source = new SourceFicheVue(type, fiche.preparationId(), filtres,
                imageIds == null ? null : List.of(imageIds), fiche.sourceLibelle());
        return new FicheHistoriqueVue(fiche.id(), fiche.titre(), ModeleFiche.deValeur(fiche.modele()).orElseThrow(),
                Arrays.stream(fiche.ecritures()).map(valeur -> EcritureFiche.deValeur(valeur).orElseThrow()).toList(),
                fiche.afficherArticle(), TriFiche.deValeur(fiche.tri()).orElseThrow(), fiche.cartesParPage(),
                fiche.consigne(), source, fiche.sourceDisponible(), fiche.exporteeLe());
    }
}
