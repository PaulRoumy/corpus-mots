package fr.corpusmots.fiches.service;

import fr.corpusmots.commun.api.ErreurMetier;
import fr.corpusmots.preparations.service.MotPreparationVue;
import fr.corpusmots.preparations.service.PreparationVue;
import fr.corpusmots.preparations.service.PreparationsService;
import fr.corpusmots.vocabulaire.service.CategorieGrammaticale;
import fr.corpusmots.vocabulaire.service.ImageVue;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Fiches de cartes (story 4.1) : le calcul unique de la composition d'une Fiche, que reprennent l'Aperçu et les
 * exports (AD-12, UX-DR-34). Rien n'est stocké. La Préparation et ses Mots sont lus par {@link PreparationsService}
 * (AD-1), qui répond {@code 404 ressource.introuvable} pour la Préparation d'un collègue ; les Images arrivent telles
 * que {@code vocabulaire} les montre à l'enseignant courant, sans autre filtre ici (AD-2).
 */
@ApplicationScoped
public class Fiches {

    static final String CODE_REQUETE_INVALIDE = "requete.invalide";

    /** Nombres de cartes par page possibles (grilles A4 portrait 1×1, 1×2, 2×2, 2×3, 2×4). */
    static final Set<Integer> CARTES_PAR_PAGE = Set.of(1, 2, 4, 6, 8);

    /** Valeur de {@code ImageVue.aRemplacer} pour une Image supprimée (renvoyée à partir de l'Epic 6). */
    static final String SUPPRIMEE = "supprimee";

    @Inject
    PreparationsService preparations;

    /**
     * Aperçu de la Fiche de cartes de la Préparation {@code commande.preparationId()} de l'enseignant courant.
     *
     * @throws ErreurMetier {@code 400 requete.invalide} si la Préparation ou le tri manquent, ou si le nombre de
     *         cartes par page n'est pas 1, 2, 4, 6 ou 8 ; {@code 404 ressource.introuvable} si la Préparation n'existe
     *         pas ou appartient à un collègue
     */
    @Transactional
    public ApercuFicheVue apercu(ApercuFicheCommande commande) {
        valider(commande);
        PreparationVue preparation = preparations.lire(commande.preparationId());
        List<MotPreparationVue> mots = preparations.motsDe(commande.preparationId());
        return composer(preparation.titreAlbum(), mots, commande.tri(), commande.cartesParPage(),
                commande.motsExclus() == null ? List.of() : commande.motsExclus());
    }

    private static void valider(ApercuFicheCommande commande) {
        if (commande == null || commande.preparationId() == null) {
            throw new ErreurMetier(400, CODE_REQUETE_INVALIDE, "La préparation est obligatoire");
        }
        if (commande.tri() == null) {
            throw new ErreurMetier(400, CODE_REQUETE_INVALIDE, "Le tri doit valoir saisie, alphabetique ou categorie");
        }
        if (commande.cartesParPage() == null || !CARTES_PAR_PAGE.contains(commande.cartesParPage())) {
            throw new ErreurMetier(400, CODE_REQUETE_INVALIDE,
                    "Le nombre de cartes par page doit valoir 1, 2, 4, 6 ou 8");
        }
    }

    /**
     * Composition de la Fiche : exclut les Mots {@code exclus} (identifiants inconnus ou nuls ignorés), trie les autres,
     * transforme chacun en carte et découpe en pages de {@code cartesParPage} cartes. Seules les cartes retenues
     * comptent dans {@code nombreImagesSupprimees}.
     *
     * @param mots Mots de la Préparation dans l'ordre de saisie
     */
    static ApercuFicheVue composer(String titre, List<MotPreparationVue> mots, TriFiche tri, int cartesParPage,
            Collection<UUID> exclus) {
        Set<UUID> exclusion = exclus.stream().filter(Objects::nonNull).collect(Collectors.toUnmodifiableSet());
        List<MotFicheVue> motsFiche = mots.stream()
                .map(mot -> new MotFicheVue(mot.id(), mot.forme(), !exclusion.contains(mot.id())))
                .toList();
        List<CarteFicheVue> cartes = mots.stream()
                .filter(mot -> !exclusion.contains(mot.id()))
                .sorted(comparateur(tri))
                .map(Fiches::carte)
                .toList();
        List<PageFicheVue> pages = new ArrayList<>();
        for (int debut = 0; debut < cartes.size(); debut += cartesParPage) {
            pages.add(new PageFicheVue(pages.size() + 1,
                    cartes.subList(debut, Math.min(debut + cartesParPage, cartes.size()))));
        }
        int supprimees = (int) cartes.stream().filter(carte -> carte.cadreVide() == CadreVideFiche.IMAGE_SUPPRIMEE)
                .count();
        return new ApercuFicheVue(titre, motsFiche, List.copyOf(pages), supprimees);
    }

    private static CarteFicheVue carte(MotPreparationVue mot) {
        ImageVue image = mot.image();
        if (image == null) {
            return new CarteFicheVue(mot.id(), mot.forme(), mot.article(), null, CadreVideFiche.A_ILLUSTRER);
        }
        if (SUPPRIMEE.equals(image.aRemplacer())) {
            return new CarteFicheVue(mot.id(), mot.forme(), mot.article(), null, CadreVideFiche.IMAGE_SUPPRIMEE);
        }
        return new CarteFicheVue(mot.id(), mot.forme(), mot.article(), image, null);
    }

    private static Comparator<MotPreparationVue> comparateur(TriFiche tri) {
        Comparator<MotPreparationVue> saisie = Comparator.comparingInt(MotPreparationVue::ordre);
        Collator collator = Collator.getInstance(Locale.FRENCH);
        Comparator<MotPreparationVue> alphabetique = Comparator.comparing(MotPreparationVue::forme, collator);
        return switch (tri) {
            case SAISIE -> saisie;
            case ALPHABETIQUE -> alphabetique.thenComparing(saisie);
            case CATEGORIE -> Comparator.comparingInt(Fiches::rangCategorie).thenComparing(alphabetique)
                    .thenComparing(saisie);
        };
    }

    /** Rang de la catégorie du Sens retenu : nom, verbe, adjectif, adverbe, autre, puis sans catégorie. */
    private static int rangCategorie(MotPreparationVue mot) {
        return CategorieGrammaticale.deValeur(mot.categorieSens()).map(Enum::ordinal)
                .orElse(CategorieGrammaticale.values().length);
    }
}
