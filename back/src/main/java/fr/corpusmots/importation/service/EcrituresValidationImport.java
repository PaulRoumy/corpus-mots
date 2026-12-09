package fr.corpusmots.importation.service;

import static fr.corpusmots.importation.service.ValidationImport.CODE_PAIRE_BLOQUANTE;
import static fr.corpusmots.importation.service.ValidationImport.RAISON_ALBUM_REQUIS;
import static fr.corpusmots.importation.service.ValidationImport.RAISON_ECARTEE;
import static fr.corpusmots.importation.service.ValidationImport.RAISON_MOT_INVALIDE;
import static fr.corpusmots.importation.service.ValidationImport.RAISON_MOT_MANQUANT;
import static fr.corpusmots.importation.service.ValidationImport.RAISON_SENS_A_CHOISIR;

import fr.corpusmots.commun.api.ErreurMetier;
import fr.corpusmots.commun.service.EnseignantCourant;
import fr.corpusmots.importation.persistance.ImagePaire;
import fr.corpusmots.importation.persistance.ImportBrouillon;
import fr.corpusmots.importation.persistance.ImportBrouillonRepository;
import fr.corpusmots.importation.persistance.ImportPaireRepository;
import fr.corpusmots.importation.persistance.PaireResume;
import fr.corpusmots.preparations.service.LienImageImportee;
import fr.corpusmots.preparations.service.PreparationsService;
import fr.corpusmots.referentiels.service.ModuleVue;
import fr.corpusmots.referentiels.service.ReferentielsService;
import fr.corpusmots.vocabulaire.service.CategorieGrammaticale;
import fr.corpusmots.vocabulaire.service.ClasserImageCommande;
import fr.corpusmots.vocabulaire.service.ImageImportVue;
import fr.corpusmots.vocabulaire.service.ImageReduiteVue;
import fr.corpusmots.vocabulaire.service.ImageVue;
import fr.corpusmots.vocabulaire.service.Images;
import fr.corpusmots.vocabulaire.service.Lexique;
import fr.corpusmots.vocabulaire.service.Licence;
import fr.corpusmots.vocabulaire.service.MotVue;
import fr.corpusmots.vocabulaire.service.TeleverserImageCommande;
import fr.corpusmots.vocabulaire.service.TypeImage;
import fr.corpusmots.vocabulaire.service.Usages;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Transaction de la validation d'une paire d'Import (FR-25, AD-11, AD-17, story 5.4), appelée par
 * {@link ValidationImport}, qui réduit hors transaction le fichier d'une image d'album. {@code importation} n'écrit
 * que ses propres tables : le Mot et le Sens sont obtenus ou créés par {@link Lexique} et {@link Usages} (AD-19),
 * l'Image par {@link Images} (AD-3), le lien à la Préparation par {@link PreparationsService} ; Album, Module et Thèmes
 * sont relus par {@link ReferentielsService}.
 */
@ApplicationScoped
public class EcrituresValidationImport {

    @Inject
    EnseignantCourant enseignantCourant;

    @Inject
    ImportBrouillonRepository brouillons;

    @Inject
    ImportPaireRepository paires;

    @Inject
    VerificationImport verification;

    @Inject
    ReferentielsService referentiels;

    @Inject
    Lexique lexique;

    @Inject
    Usages usages;

    @Inject
    Images images;

    @Inject
    PreparationsService preparations;

    /**
     * Résultat d'une transaction : la validation faite, ou les octets d'une image d'album à réduire avant de
     * recommencer ; l'un ou l'autre.
     */
    record Resultat(ValidationPaireImportVue validation, byte[] octetsAReduire) {
    }

    /**
     * Valide la paire {@code paireId} du brouillon {@code brouillonId} de l'enseignant connecté, sous le verrou du
     * brouillon : deux validations de la même paire passent l'une après l'autre.
     * <ul>
     * <li>Paire déjà validée : la même Image, sans en créer, même si le brouillon est {@code valide} ; le lien à la
     * Préparation est tenté.</li>
     * <li>Paire bloquante, selon les règles de la lecture ({@link VerificationImport#vues}) recalculées maintenant : refus,
     * avec la raison.</li>
     * <li>Mot obtenu ou créé par {@link Lexique#obtenirOuCreerMot} ; Sens : le nouveau Sens choisi (obtenu ou créé par
     * {@link Lexique#obtenirOuCreerSensSaisi}), sinon le Sens choisi s'il est encore visible, sinon le Sens unique
     * visible, sinon le {@link Usages#sensParDefaut Sens par défaut} de l'enseignant.</li>
     * <li>Image {@code privee} créée par {@link Images#televerserDepuisImport}, jamais versée, avec le type, la licence,
     * la source et l'Album de la paire, puis classée par {@link Images#classer} (Sections, Module et Thèmes encore
     * existants, relus en verrou partagé).</li>
     * <li>Préparation facultative : l'Image y est liée par {@link PreparationsService#lierImageImportee}.</li>
     * <li>Dernière paire non écartée sans Image : le brouillon passe à {@code valide}, clos maintenant.</li>
     * </ul>
     * Une image d'album sans {@code reduiteAlbum} n'écrit rien : ses octets sont rendus à réduire.
     *
     * @throws ErreurMetier dans cet ordre : {@code 404 ressource.introuvable} pour le brouillon d'un collègue ou
     *         inconnu, ou une paire d'un autre brouillon ; {@code 409 importation.brouillon_clos} si le brouillon est
     *         {@code abandonne}, ou {@code valide} et la paire sans Image ; {@code 404 ressource.introuvable} pour la
     *         Préparation d'un collègue ou inconnue, rejeu compris ; {@code 409 importation.paire_bloquante} avec la
     *         raison ({@code ecartee}, {@code mot_manquant}, {@code mot_invalide}, {@code sens_a_choisir},
     *         {@code album_requis})
     */
    @Transactional
    public Resultat valider(UUID brouillonId, UUID paireId, UUID preparationId, ImageReduiteVue reduiteAlbum) {
        ImportBrouillon brouillon = brouillons.verrouille(brouillonId, enseignantCourant.id())
                .orElseThrow(Imports::introuvable);
        PaireResume paire = paires.resumeDuBrouillon(brouillonId, paireId).orElseThrow(Imports::introuvable);
        if (brouillon.abandonne() || paire.imageId() == null) {
            DepotsImport.ouvert(brouillon);
        }
        if (preparationId != null) {
            // Refusée tôt, avant toute création ou réduction ; revérifiée sous verrou au moment du lien.
            preparations.verifierPreparation(preparationId);
        }
        if (paire.imageId() != null) {
            return new Resultat(rejeu(brouillon, paire, preparationId), null);
        }

        ImportPaireVue vue = verification.vues(List.of(paire)).get(0);
        String raison = raison(paire, vue);
        if (raison != null) {
            throw new ErreurMetier(409, CODE_PAIRE_BLOQUANTE, phrase(raison), raison);
        }
        TypeImage type = TypeImage.deValeur(paire.typeImage())
                .orElseThrow(() -> new IllegalStateException("Type inconnu de la paire " + paire.id()));
        UUID albumId = null;
        ImageReduiteVue fichier;
        if (type == TypeImage.IMAGE_ALBUM) {
            // L'Album vient d'être relu par la vue ({@code albumRequis} sinon) ; un Album ne se supprime pas.
            albumId = vue.album().id();
            if (reduiteAlbum == null) {
                return new Resultat(null, paires.image(paire.id()).octets());
            }
            fichier = reduiteAlbum;
        } else {
            ImagePaire image = paires.image(paire.id());
            fichier = new ImageReduiteVue(image.octets(), image.miniature(), image.typeMime(), image.largeur(),
                    image.hauteur());
        }
        // Module et Thèmes relus en verrou partagé : un référentiel supprimé depuis le lot est ignoré.
        UUID moduleId = paire.moduleId() == null ? null
                : referentiels.moduleVerrouille(paire.moduleId()).map(ModuleVue::id).orElse(null);
        Set<UUID> themesDeLaPaire = paires.themes(List.of(paire.id())).getOrDefault(paire.id(), Set.of());
        Set<UUID> themeIds = themesDeLaPaire.isEmpty() ? Set.of()
                : referentiels.themesVerrouilles(themesDeLaPaire).keySet();

        boolean motExistant = lexique.motExiste(paire.motPropose());
        MotVue mot = lexique.obtenirOuCreerMot(paire.motPropose());
        UUID sensId = sens(mot, vue.sensChoisi());

        Licence licence = paire.licence() == null ? null : Licence.deValeur(paire.licence())
                .orElseThrow(() -> new IllegalStateException("Licence inconnue de la paire " + paire.id()));
        ImageVue image = images.televerserDepuisImport(paire.id(), new TeleverserImageCommande(fichier, sensId, type,
                licence, paire.source(), null, albumId, null, null));
        if (!vue.sections().isEmpty() || moduleId != null || !themeIds.isEmpty()) {
            images.classer(image.id(), new ClasserImageCommande(vue.sections(), moduleId, List.copyOf(themeIds)));
        }
        paires.valider(paire.id(), image.id(), motExistant);

        String preparation = preparationId == null ? ValidationPaireImportVue.AUCUNE
                : lien(preparations.lierImageImportee(preparationId, mot.id(), sensId, image.id()));
        brouillons.toucher(brouillon.id());
        boolean brouillonValide = verification.validerSiTermine(brouillon.id());
        return new Resultat(new ValidationPaireImportVue(image.id(), mot.id(), sensId, motExistant, preparation,
                brouillonValide), null);
    }

    /**
     * Réponse d'une paire déjà validée : la même Image, sans en créer ; avec une Préparation, le lien est tenté
     * ({@link PreparationsService#lierImageImportee}, idempotente) si l'Image existe encore, {@code non_liee} sinon.
     */
    private ValidationPaireImportVue rejeu(ImportBrouillon brouillon, PaireResume paire, UUID preparationId) {
        Optional<ImageImportVue> image = images.deLaPaireImport(paire.id());
        String preparation = preparationId == null ? ValidationPaireImportVue.AUCUNE
                : image.isEmpty() ? ValidationPaireImportVue.NON_LIEE
                        : lien(preparations.lierImageImportee(preparationId, image.get().motId(),
                                image.get().sensId(), image.get().imageId()));
        return new ValidationPaireImportVue(paire.imageId(), image.map(ImageImportVue::motId).orElse(null),
                image.map(ImageImportVue::sensId).orElse(null), paires.motExistant(paire.id()), preparation,
                ImportBrouillon.VALIDE.equals(brouillon.etat()));
    }

    private static String lien(LienImageImportee lien) {
        return lien == LienImageImportee.LIEE ? ValidationPaireImportVue.LIEE : ValidationPaireImportVue.NON_LIEE;
    }

    /** Phrase du {@code detail} d'une paire bloquante, pour le journal ; le front traduit la raison. */
    private static String phrase(String raison) {
        return switch (raison) {
            case RAISON_ECARTEE -> "Cette paire est écartée : elle ne sera pas importée";
            case RAISON_MOT_MANQUANT -> "Cette paire n'a pas de mot";
            case RAISON_MOT_INVALIDE -> "Le mot de cette paire compte plus de " + Lexique.LONGUEUR_MAX_FORME
                    + " caractères";
            case RAISON_SENS_A_CHOISIR -> "Le mot de cette paire a plusieurs sens : choisissez-en un";
            case RAISON_ALBUM_REQUIS -> "Cette image d'album n'a pas d'album d'origine";
            default -> throw new IllegalArgumentException("Raison inconnue : " + raison);
        };
    }

    /** Raison qui bloque la paire, {@code null} si elle peut être validée. */
    private static String raison(PaireResume paire, ImportPaireVue vue) {
        if (paire.ecartee()) {
            return RAISON_ECARTEE;
        }
        if (vue.motManquant()) {
            return RAISON_MOT_MANQUANT;
        }
        if (Lexique.normaliser(paire.motPropose()).length() > Lexique.LONGUEUR_MAX_FORME) {
            return RAISON_MOT_INVALIDE;
        }
        if (vue.sensAChoisir()) {
            return RAISON_SENS_A_CHOISIR;
        }
        if (vue.albumRequis()) {
            return RAISON_ALBUM_REQUIS;
        }
        return null;
    }

    /**
     * Sens de l'Image : le Sens choisi par la vue (nouveau Sens, Sens choisi encore visible, ou Sens unique visible), sinon
     * le Sens par défaut de l'enseignant pour ce Mot ; un Mot à plusieurs Sens visibles sans choix a été refusé avant.
     */
    private UUID sens(MotVue mot, ImportSensChoisiVue choisi) {
        if (choisi != null && choisi.nouveauSensLibelle() != null) {
            CategorieGrammaticale categorie = CategorieGrammaticale.deValeur(choisi.nouveauSensCategorie())
                    .orElseThrow(() -> new IllegalStateException("Catégorie inconnue : " + choisi.nouveauSensCategorie()));
            return lexique.obtenirOuCreerSensSaisi(mot.id(), choisi.nouveauSensLibelle(), categorie).id();
        }
        if (choisi != null && choisi.sensId() != null) {
            return choisi.sensId();
        }
        return usages.sensParDefaut(mot.id()).id();
    }
}
