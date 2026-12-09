package fr.corpusmots.importation.service;

import fr.corpusmots.commun.api.ErreurMetier;
import fr.corpusmots.commun.service.EnseignantCourant;
import fr.corpusmots.commun.service.Section;
import fr.corpusmots.importation.persistance.ImportBrouillonRepository;
import fr.corpusmots.importation.persistance.ImportPaireRepository;
import fr.corpusmots.importation.persistance.PaireResume;
import fr.corpusmots.referentiels.service.AlbumVue;
import fr.corpusmots.referentiels.service.ModuleVue;
import fr.corpusmots.referentiels.service.ReferentielsService;
import fr.corpusmots.referentiels.service.ThemeVue;
import fr.corpusmots.vocabulaire.service.DetectionFormeVue;
import fr.corpusmots.vocabulaire.service.DetectionMots;
import fr.corpusmots.vocabulaire.service.Lexique;
import fr.corpusmots.vocabulaire.service.TypeImage;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.text.Collator;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Vérification des paires d'un brouillon d'Import (FR-24, AD-11, story 5.2) : correction du Mot, choix du Sens, écart,
 * et détection des Mots existants, calculée par {@link DetectionMots} (AD-2) ; {@code importation} ne filtre rien.
 * Aucun Mot ni Sens n'est créé avant la validation (AD-19).
 *
 * <p>Sens choisi d'une paire : le Sens existant ou le nouveau Sens enregistré ; à défaut, le Sens d'un Mot existant qui
 * n'a qu'un seul Sens visible, pris d'office à chaque lecture. Un Sens enregistré qui n'est plus visible est ignoré. Un
 * Mot existant à plusieurs Sens visibles, sans Sens choisi, est « Sens à choisir », sauf si la paire est écartée. Un
 * Mot nouveau n'a aucun Sens à choisir : sans nouveau Sens, la validation créera le Sens « à compléter ».
 *
 * <p>Toute écriture verrouille le brouillon, qui doit être {@code en_cours} et appartenir à l'enseignant connecté ; une
 * paire déjà validée (story 5.4) ne se modifie plus : elle contredirait l'Image créée.
 */
@ApplicationScoped
public class VerificationImport {

    public static final String CODE_MOT_INVALIDE = "importation.mot_invalide";
    public static final String CODE_MOT_MANQUANT = "importation.mot_manquant";
    public static final String CODE_SENS_INVALIDE = "importation.sens_invalide";
    public static final String CODE_PAIRE_VALIDEE = "importation.paire_validee";

    /** Ordre des noms de Thèmes : alphabétique en français, sans tenir compte de la casse ni des accents. */
    private static final Collator ORDRE_NOMS = ordreNoms();

    @Inject
    EnseignantCourant enseignantCourant;

    @Inject
    ImportBrouillonRepository brouillons;

    @Inject
    ImportPaireRepository paires;

    @Inject
    DetectionMots detectionMots;

    @Inject
    ReferentielsService referentiels;

    /**
     * Remplace le Mot de la paire {@code paireId} par {@code motPropose}, nettoyé (espaces réduites, rogné) ; un Mot
     * vide est accepté (« mot manquant »). Le Sens choisi est effacé, puis repris d'office si le Mot n'a qu'un Sens.
     *
     * @throws ErreurMetier {@code 404 ressource.introuvable} pour le brouillon d'un collègue ou inconnu, ou une paire
     *         d'un autre brouillon ; {@code 409 importation.brouillon_clos} s'il n'est plus {@code en_cours} ;
     *         {@code 409 importation.paire_validee} si la paire est déjà validée ;
     *         {@code 400 importation.mot_invalide} si le Mot normalisé dépasse {@value Lexique#LONGUEUR_MAX_FORME}
     *         caractères
     */
    @Transactional
    public ImportPaireVue corriger(UUID brouillonId, UUID paireId, String motPropose) {
        PaireResume paire = paireOuverte(brouillonId, paireId);
        String mot = TextePropose.nettoyer(motPropose);
        if (Lexique.normaliser(mot).length() > Lexique.LONGUEUR_MAX_FORME) {
            throw new ErreurMetier(400, CODE_MOT_INVALIDE,
                    "Le mot doit compter au plus " + Lexique.LONGUEUR_MAX_FORME + " caractères");
        }
        paires.corriger(paire.id(), mot);
        return relire(brouillonId, paire.id());
    }

    /**
     * Choisit le Sens de la paire {@code paireId} : un Sens visible de son Mot ({@code sensId}), ou un nouveau Sens
     * ({@code nouveauSens}), qui ne sera créé qu'à la validation.
     *
     * @throws ErreurMetier comme {@link #corriger} ; {@code 400 importation.mot_manquant} si la paire n'a pas de Mot ;
     *         {@code 400 importation.sens_invalide} si {@code sensId} n'est pas un Sens visible du Mot de la paire ;
     *         {@code 400 sens.libelle_invalide} si le libellé du nouveau Sens est vide, trop long ou réservé
     * @throws IllegalArgumentException si aucun ou les deux sont donnés, ou si la catégorie du nouveau Sens manque :
     *         l'appelant le vérifie avant
     */
    @Transactional
    public ImportPaireVue choisirSens(UUID brouillonId, UUID paireId, UUID sensId,
            NouveauSensImportCommande nouveauSens) {
        if ((sensId == null) == (nouveauSens == null) || nouveauSens != null && nouveauSens.categorie() == null) {
            throw new IllegalArgumentException("Un Sens existant ou un nouveau Sens complet, l'un ou l'autre");
        }
        PaireResume paire = paireOuverte(brouillonId, paireId);
        if (Lexique.normaliser(paire.motPropose()).isEmpty()) {
            throw new ErreurMetier(400, CODE_MOT_MANQUANT, "Cette paire n'a pas de mot");
        }
        if (sensId != null) {
            DetectionFormeVue detection = detectionMots.detecterFormes(List.of(paire.motPropose()))
                    .get(paire.motPropose());
            if (detection.mot() == null
                    || detection.sens().stream().noneMatch(propose -> sensId.equals(propose.sens().id()))) {
                throw new ErreurMetier(400, CODE_SENS_INVALIDE, "Ce sens n'est pas un sens visible du mot de la paire");
            }
            paires.choisirSens(paire.id(), sensId, null, null);
        } else {
            paires.choisirSens(paire.id(), null, Lexique.libelleSensSaisi(nouveauSens.libelle()),
                    nouveauSens.categorie().valeur());
        }
        return relire(brouillonId, paire.id());
    }

    /**
     * Écarte la paire {@code paireId}, sans effet si elle l'est déjà. Si c'était la dernière paire à valider et que
     * d'autres ont été validées, le brouillon passe à {@code valide} ({@link #validerSiTermine}).
     *
     * @throws ErreurMetier comme {@link #corriger}
     */
    @Transactional
    public void ecarter(UUID brouillonId, UUID paireId) {
        paires.ecarter(paireOuverte(brouillonId, paireId).id(), true);
        validerSiTermine(brouillonId);
    }

    /**
     * Rétablit la paire écartée {@code paireId}, sans effet si elle ne l'est pas.
     *
     * @throws ErreurMetier comme {@link #corriger}
     */
    @Transactional
    public void retablir(UUID brouillonId, UUID paireId) {
        paires.ecarter(paireOuverte(brouillonId, paireId).id(), false);
    }

    /**
     * Vues de ces paires, dans le même ordre, avec leur détection et leur classement : une seule détection pour toutes,
     * une lecture des Sections, des Thèmes et des noms d'Albums, de Modules et de Thèmes pour toutes. Rejoint la
     * transaction de l'appelant, qui a vérifié que ces paires sont celles d'un brouillon de l'enseignant courant.
     */
    List<ImportPaireVue> vues(List<PaireResume> resumes) {
        if (resumes.isEmpty()) {
            return List.of();
        }
        List<String> saisies = resumes.stream().map(PaireResume::motPropose)
                .filter(mot -> !Lexique.normaliser(mot).isEmpty())
                .distinct()
                .toList();
        Map<String, DetectionFormeVue> detections = saisies.isEmpty() ? Map.of()
                : detectionMots.detecterFormes(saisies);
        Classements classements = classements(resumes);
        return resumes.stream()
                .map(resume -> vue(resume, detections.get(resume.motPropose()), classements))
                .toList();
    }

    /** Sections et Thèmes des paires, par paire, et Albums, Modules et Thèmes qu'elles portent, par identifiant. */
    private record Classements(Map<UUID, Set<Section>> sections, Map<UUID, Set<UUID>> themes,
            Map<UUID, AlbumVue> albums, Map<UUID, ModuleVue> modules, Map<UUID, ThemeVue> nomsThemes) {
    }

    private Classements classements(List<PaireResume> resumes) {
        List<UUID> ids = resumes.stream().map(PaireResume::id).toList();
        Map<UUID, Set<Section>> sections = paires.sections(ids);
        Map<UUID, Set<UUID>> themes = paires.themes(ids);
        Set<UUID> albumIds = resumes.stream().map(PaireResume::albumId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<UUID> moduleIds = resumes.stream().map(PaireResume::moduleId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<UUID> themeIds = themes.values().stream().flatMap(Set::stream).collect(Collectors.toSet());
        return new Classements(sections, themes,
                albumIds.isEmpty() ? Map.of() : referentiels.albums(albumIds),
                moduleIds.isEmpty() ? Map.of() : referentiels.modules(moduleIds),
                themeIds.isEmpty() ? Map.of() : referentiels.themes(themeIds));
    }

    private static ImportPaireVue vue(PaireResume paire, DetectionFormeVue detection, Classements classements) {
        boolean motManquant = Lexique.normaliser(paire.motPropose()).isEmpty();
        ImportDetectionVue detectee = motManquant || detection == null ? null
                : new ImportDetectionVue(detection.forme(), detection.mot() == null ? null : detection.mot().id(),
                        detection.sens().stream()
                                .map(propose -> new ImportSensDetecteVue(propose.sens().id(), propose.sens().libelle(),
                                        propose.sens().categorie(), propose.aCompleter()))
                                .toList());
        List<ImportSensDetecteVue> visibles = detectee == null ? List.of() : detectee.sens();
        ImportSensChoisiVue choisi = null;
        if (paire.nouveauSensLibelle() != null) {
            choisi = new ImportSensChoisiVue(null, paire.nouveauSensLibelle(), paire.nouveauSensCategorie());
        } else if (paire.sensId() != null && visibles.stream().anyMatch(sens -> paire.sensId().equals(sens.id()))) {
            choisi = new ImportSensChoisiVue(paire.sensId(), null, null);
        } else if (visibles.size() == 1) {
            choisi = new ImportSensChoisiVue(visibles.get(0).id(), null, null);
        }
        boolean sensAChoisir = !paire.ecartee() && detectee != null && detectee.motId() != null && visibles.size() > 1
                && choisi == null;

        AlbumVue album = paire.albumId() == null ? null : classements.albums().get(paire.albumId());
        ModuleVue module = paire.moduleId() == null ? null : classements.modules().get(paire.moduleId());
        List<ImportThemeVue> themes = classements.themes().getOrDefault(paire.id(), Set.of()).stream()
                .map(classements.nomsThemes()::get)
                .filter(Objects::nonNull)
                .map(theme -> new ImportThemeVue(theme.id(), theme.nom()))
                .sorted(Comparator.comparing(ImportThemeVue::nom, ORDRE_NOMS).thenComparing(ImportThemeVue::id))
                .toList();
        List<Section> sections = classements.sections().getOrDefault(paire.id(), Set.of()).stream().sorted().toList();
        boolean albumRequis = !paire.ecartee() && TypeImage.IMAGE_ALBUM.valeur().equals(paire.typeImage())
                && album == null;
        return new ImportPaireVue(paire.id(), paire.motPropose(), paire.ordre(), paire.largeur(), paire.hauteur(),
                paire.ecartee(), paire.typeImage(), motManquant, detectee, choisi, sensAChoisir,
                album == null ? null : new ImportAlbumVue(album.id(), album.titre()),
                module == null ? null : new ImportModuleVue(module.id(), module.nom()),
                themes, sections, paire.source(), paire.licence(), albumRequis, paire.imageId());
    }

    private static Collator ordreNoms() {
        Collator collator = Collator.getInstance(Locale.FRENCH);
        collator.setStrength(Collator.PRIMARY);
        return collator;
    }

    /**
     * Passe le brouillon {@code brouillonId}, verrouillé par l'appelant, à {@code valide} (clos maintenant) quand plus
     * aucune paire non écartée n'est sans Image et qu'au moins une Image a été créée (FR-25, story 5.4). Un brouillon
     * dont toutes les paires sont écartées, sans aucune Image, reste {@code en_cours} : il relève de l'abandon.
     *
     * @return vrai si le brouillon vient de passer à {@code valide}
     */
    boolean validerSiTermine(UUID brouillonId) {
        if (paires.nombreAValider(brouillonId) > 0 || paires.nombreValidees(brouillonId) == 0) {
            return false;
        }
        brouillons.valider(brouillonId);
        return true;
    }

    static ErreurMetier paireValidee() {
        return new ErreurMetier(409, CODE_PAIRE_VALIDEE, "Cette paire est déjà validée : elle ne se modifie plus");
    }

    /**
     * Paire {@code paireId} du brouillon {@code brouillonId} de l'enseignant connecté, brouillon verrouillé et ouvert,
     * paire non validée.
     */
    private PaireResume paireOuverte(UUID brouillonId, UUID paireId) {
        DepotsImport.ouvert(brouillons.verrouille(brouillonId, enseignantCourant.id())
                .orElseThrow(Imports::introuvable));
        PaireResume paire = paires.resumeDuBrouillon(brouillonId, paireId).orElseThrow(Imports::introuvable);
        if (paire.imageId() != null) {
            throw paireValidee();
        }
        brouillons.toucher(brouillonId);
        return paire;
    }

    private ImportPaireVue relire(UUID brouillonId, UUID paireId) {
        return vues(List.of(paires.resumeDuBrouillon(brouillonId, paireId).orElseThrow(Imports::introuvable))).get(0);
    }
}
