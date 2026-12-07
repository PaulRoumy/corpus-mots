package fr.corpusmots.fiches.service;

import fr.corpusmots.commun.api.ErreurMetier;
import fr.corpusmots.commun.service.EnseignantCourant;
import fr.corpusmots.commun.service.Pagination;
import fr.corpusmots.preparations.service.MotPreparationVue;
import fr.corpusmots.preparations.service.PreparationVue;
import fr.corpusmots.preparations.service.PreparationsService;
import fr.corpusmots.referentiels.service.ReferentielsService;
import fr.corpusmots.referentiels.service.ThemeVue;
import fr.corpusmots.vocabulaire.service.CarteIdentiteImageVue;
import fr.corpusmots.vocabulaire.service.CategorieGrammaticale;
import fr.corpusmots.vocabulaire.service.DetectionMots;
import fr.corpusmots.vocabulaire.service.FichierImageVue;
import fr.corpusmots.vocabulaire.service.FichiersImages;
import fr.corpusmots.vocabulaire.service.FiltresBanqueCommande;
import fr.corpusmots.vocabulaire.service.ImageBanqueVue;
import fr.corpusmots.vocabulaire.service.ImageVue;
import fr.corpusmots.vocabulaire.service.Images;
import fr.corpusmots.vocabulaire.service.PageImagesBanqueVue;
import fr.corpusmots.vocabulaire.service.UsageFichierImage;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jboss.logging.Logger;

/**
 * Fiches de cartes (story 4.1), listes illustrées, fiches d'activité et planches de catégorisation (story 4.5),
 * depuis une Préparation, des filtres de Banque (Fiche thématique) ou une sélection d'Images (story 4.6) : le calcul
 * unique de la composition d'une Fiche, que reprennent l'Aperçu et les exports (AD-12, UX-DR-34). Seuls la source
 * et les réglages d'un export réussi sont enregistrés, par {@link HistoriqueFiches} (story 4.7) ; jamais le fichier.
 * La Préparation et ses Mots sont lus par {@link PreparationsService} (AD-1), qui répond
 * {@code 404 ressource.introuvable} pour la Préparation d'un collègue ; les Images arrivent telles que {@code vocabulaire} les montre à l'enseignant courant,
 * sans autre filtre ici (AD-2). Pour une planche de catégorisation, les autres Images de chaque rangée sont les Images
 * {@code proposable} du Sens retenu que {@link DetectionMots#imagesProposablesParSens} lit et classe (FR-9), en une
 * seule lecture pour tous les Sens de la Fiche. Une Fiche thématique (filtres) ou une sélection de la Banque (story 4.6)
 * part des Images que {@link Images} garde {@code proposable} (AD-2), une carte par Image ; sa planche regroupe les
 * Images d'un même Sens, sans autre lecture.
 */
@ApplicationScoped
public class Fiches {

    static final String CODE_REQUETE_INVALIDE = "requete.invalide";

    /** Nombres de cartes par page possibles (grilles A4 portrait 1×1, 1×2, 2×2, 2×3, 2×4). */
    static final Set<Integer> CARTES_PAR_PAGE = Set.of(1, 2, 4, 6, 8);

    /** Nombre fixe de lignes (de Mots) par page d'une liste illustrée (décision 2a de Paul, story 4.5). */
    static final int LIGNES_PAR_PAGE_LISTE = 8;

    /** Nombre fixe de rangées (de Mots) par page d'une planche de catégorisation (décision de Paul, story 4.5). */
    static final int LIGNES_PAR_PAGE_PLANCHE = 4;

    /** Nombre maximal d'Images d'une rangée de planche, Image liée comprise (décision de Paul, story 4.5). */
    static final int IMAGES_PAR_RANGEE_PLANCHE = 4;

    /** Nombre maximal d'Images d'une Fiche thématique ou d'une sélection (décision de Paul, story 4.6). */
    static final int IMAGES_MAX_SOURCE = Pagination.TAILLE_MAX;

    /** Valeur de {@code ImageVue.aRemplacer} pour une Image supprimée (renvoyée à partir de l'Epic 6). */
    static final String SUPPRIMEE = "supprimee";

    /** Longueur maximale du titre d'une Fiche exportée. */
    static final int LONGUEUR_MAX_TITRE = 200;

    /** Longueur maximale de la consigne d'une fiche d'activité. */
    static final int LONGUEUR_MAX_CONSIGNE = 200;

    /** Nom du fichier exporté quand le titre est vide ou n'a aucun caractère permis. */
    static final String NOM_PAR_DEFAUT = "fiche";

    /** Longueur maximale du nom du fichier exporté, sans extension. */
    static final int LONGUEUR_MAX_NOM = 150;

    /** Noms réservés de Windows, seuls ou suivis d'un suffixe d'extension (« con.txt »), sans casse. */
    private static final Pattern NOM_RESERVE = Pattern.compile("(?i)(con|prn|aux|nul|com[1-9]|lpt[1-9])(\\..*)?");

    @Inject
    PreparationsService preparations;

    @Inject
    Images images;

    @Inject
    FichiersImages fichiersImages;

    @Inject
    DetectionMots detection;

    @Inject
    ReferentielsService referentiels;

    @Inject
    EnseignantCourant enseignantCourant;

    @Inject
    HistoriqueFiches historique;

    private static final Logger LOG = Logger.getLogger(Fiches.class);

    /**
     * Aperçu de la Fiche (cartes, liste illustrée, fiche d'activité ou planche de catégorisation) depuis l'une des trois
     * sources de {@link ApercuFicheCommande} :
     * <ul>
     * <li>une Préparation de l'enseignant courant : titre de l'Album, une carte par Mot ; pour la planche seulement,
     * les Images proposables des Sens retenus des Mots gardés sont lues en une fois par {@link DetectionMots} ;</li>
     * <li>des filtres (Fiche thématique, story 4.6) : les Images que {@link Images#banque} donne pour la provenance et
     * les filtres, {@code proposable} seulement (AD-2), tous Albums confondus : les {@value #IMAGES_MAX_SOURCE}
     * premières dans l'ordre de la Banque (forme du Mot, puis Sens, puis la plus récente), quel que soit le tri, de sorte
     * qu'une liste tronquée ({@code tronquee}) perd la fin de l'alphabet ; titre : le nom du Thème filtré, sinon vide ;
     * </li>
     * <li>une sélection d'Images de la Banque : celles que {@link Images#proposablesParIds} garde, dans l'ordre reçu ;
     * titre vide. Une sélection vide ou faite de seuls identifiants nuls ne compte pas comme source.</li>
     * </ul>
     * Pour ces deux sources, une carte par Image ; la planche regroupe en une rangée jusqu'à
     * {@value #IMAGES_PAR_RANGEE_PLANCHE} Images d'un même Sens, sans autre lecture. Un Modèle {@code null} vaut
     * {@link ModeleFiche#CARTES} ; une valeur inconnue est refusée en amont par la ressource
     * ({@code 400 requete.invalide}). Les crédits couvrent toutes les Images de la Fiche. Lecture seule.
     *
     * @throws ErreurMetier {@code 400 requete.invalide} s'il n'y a pas exactement une source, si la provenance ou le
     *         tri manquent, si la sélection dépasse {@value #IMAGES_MAX_SOURCE} Images, si le Thème filtré n'existe
     *         pas, ou si le nombre de cartes par page n'est pas 1, 2, 4, 6 ou 8 ; {@code 404 ressource.introuvable}
     *         si la Préparation n'existe pas ou appartient à un collègue
     */
    @Transactional
    public ApercuFicheVue apercu(ApercuFicheCommande commande) {
        return composition(commande).fiche();
    }

    /**
     * L'Aperçu ({@link #apercu}) et, pour l'historique (story 4.7), le libellé de sa source, sans autre lecture : le
     * nom de la Préparation (le titre de son Album si elle n'a pas de nom), le nom du Thème filtré, sinon {@code null} ;
     * et la sélection normalisée ({@link #selection}), {@code null} pour une autre source.
     */
    record Composition(ApercuFicheVue fiche, String libelleSource, List<UUID> selection) {
    }

    /** Calcul de {@link #apercu}, avec le libellé de la source. Lecture seule. */
    @Transactional
    Composition composition(ApercuFicheCommande commande) {
        valider(commande);
        List<UUID> exclus = commande.motsExclus() == null ? List.of() : commande.motsExclus();
        ApercuFicheVue fiche;
        String libelle;
        List<UUID> selection = null;
        if (commande.preparationId() != null) {
            PreparationVue preparation = preparations.lire(commande.preparationId());
            libelle = preparation.nom() != null ? preparation.nom() : preparation.titreAlbum();
            fiche = apercuPreparation(preparation, commande, exclus);
        } else {
            if (commande.filtres() == null) {
                selection = selection(commande.imageIds());
            }
            SourceImages source = commande.filtres() != null ? sourceFiltres(commande.filtres())
                    : sourceSelection(selection);
            libelle = commande.filtres() != null && commande.filtres().themeId() != null ? source.titre() : null;
            fiche = composerImages(source.titre(), source.elements(), commande.tri(), commande.modele(),
                    commande.cartesParPage(), exclus).avecTronquee(source.tronquee());
        }
        return new Composition(fiche.avecCredits(CreditsFiche.mentions(cartesIdentite(fiche).values())), libelle,
                selection);
    }

    /** Fiche de la Préparation déjà lue, sans crédits. */
    private ApercuFicheVue apercuPreparation(PreparationVue preparation, ApercuFicheCommande commande,
            List<UUID> exclus) {
        List<MotPreparationVue> mots = preparations.motsDe(commande.preparationId());
        Map<UUID, List<ImageVue>> autresParSens = Map.of();
        if (commande.modele() == ModeleFiche.PLANCHE) {
            Set<UUID> exclusion = exclus.stream().filter(Objects::nonNull).collect(Collectors.toSet());
            Set<UUID> sensIds = mots.stream().filter(mot -> !exclusion.contains(mot.id()))
                    .map(MotPreparationVue::sensId).filter(Objects::nonNull)
                    .collect(Collectors.toCollection(LinkedHashSet::new));
            autresParSens = detection.imagesProposablesParSens(sensIds, preparation.albumId(), preparation.section(),
                    IMAGES_PAR_RANGEE_PLANCHE);
        }
        return composer(preparation.titreAlbum(), mots, commande.tri(), commande.modele(), commande.cartesParPage(),
                exclus, autresParSens);
    }

    /** Éléments d'une source d'Images, dans l'ordre de la source, son titre prérempli, et si elle est tronquée. */
    private record SourceImages(String titre, List<ElementFiche> elements, boolean tronquee) {
    }

    /**
     * Fiche thématique : le nom du Thème filtré, puis les {@value #IMAGES_MAX_SOURCE} premières Images de la Banque
     * pour ces filtres, que {@code vocabulaire} restreint aux Images {@code proposable} (AD-2).
     */
    private SourceImages sourceFiltres(FiltresFiche filtres) {
        String titre = "";
        if (filtres.themeId() != null) {
            titre = referentiels.theme(filtres.themeId()).map(ThemeVue::nom)
                    .orElseThrow(() -> new ErreurMetier(400, CODE_REQUETE_INVALIDE, "Thème inconnu"));
        }
        PageImagesBanqueVue page = images.banque(filtres.provenance(),
                new FiltresBanqueCommande(null, null, filtres.section(), null, null, filtres.themeId(),
                        filtres.categorie(), null, null),
                Pagination.de(0, IMAGES_MAX_SOURCE));
        // Tronquée seulement si la page lue est pleine : des Images changées entre le compte et la lecture ne font pas
        // annoncer une troncature qui n'a pas eu lieu.
        return new SourceImages(titre, elements(page.elements()),
                page.total() > IMAGES_MAX_SOURCE && page.elements().size() == IMAGES_MAX_SOURCE);
    }

    /** Sélection de la Banque : les Images que {@code vocabulaire} garde proposables, dans l'ordre reçu (AD-2). */
    private SourceImages sourceSelection(List<UUID> imageIds) {
        return new SourceImages("", elements(images.proposablesParIds(imageIds)), false);
    }

    /** Éléments des Images, {@code ordre} étant le rang dans la source. */
    private static List<ElementFiche> elements(List<ImageBanqueVue> vues) {
        List<ElementFiche> elements = new ArrayList<>(vues.size());
        for (ImageBanqueVue vue : vues) {
            elements.add(element(vue, elements.size() + 1));
        }
        return List.copyOf(elements);
    }

    /**
     * Export Word de la Fiche, cartes (story 4.3), liste illustrée, fiche d'activité ou planche de catégorisation
     * (story 4.5) : la composition de l'Aperçu ({@link #apercu}, mêmes cartes, même ordre, mêmes pages et mêmes
     * crédits), écrite en .docx par {@link ExportWord}, une grille de cartes, un tableau de liste, le bandeau de la
     * consigne puis une grille de cartes, ou un tableau de planche par page, en une requête et sans stocker le
     * fichier (AD-12). Sans transaction propre : l'Aperçu et chaque lecture de fichier ont la leur, et la génération du .docx ne tient aucune connexion. Les fichiers des Images ne
     * sont lus que par {@link FichiersImages#lire} en taille {@code GRANDE} ; un fichier illisible donne un cadre vide
     * sans légende. Une fois le fichier généré, et seulement alors, l'export est enregistré dans l'historique
     * ({@link HistoriqueFiches#enregistrer}, story 4.7), au mieux : un échec de l'enregistrement ne retient pas le
     * fichier.
     *
     * @throws ErreurMetier les refus de {@link #apercu} ; {@code 400 requete.invalide} si les Écritures ou
     *         l'affichage de l'article manquent, si le titre dépasse {@value #LONGUEUR_MAX_TITRE} caractères, ou si la
     *         consigne dépasse {@value #LONGUEUR_MAX_CONSIGNE} caractères (quel que soit le Modèle)
     */
    public FichierFicheVue exporterWord(ExportFicheCommande commande) {
        Export export = preparerExport(commande);
        byte[] octets = ExportWord.generer(new ExportWord.Contenu(export.titre(), commande.reglages().modele(),
                export.fiche().pages(), commande.reglages().cartesParPage(), export.ecritures(),
                commande.afficherArticle(), export.fichiers(), export.fiche().credits(), export.consigne()));
        enregistrer(commande, export);
        return new FichierFicheVue(nomFichier(export.titre()) + ".docx", FichierFicheVue.TYPE_DOCX, octets);
    }

    /**
     * Export PowerPoint de la Fiche (story 4.4, liste illustrée, fiche d'activité et planche en 4.5) : la composition
     * de l'Aperçu (mêmes cartes, même ordre, mêmes crédits), écrite en .pptx par {@link ExportPowerPoint}, une carte
     * par diapositive pour le Modèle « cartes », une page par diapositive pour les autres Modèles ;
     * mêmes validations, mêmes refus et même lecture des fichiers que {@link #exporterWord}. Le nombre de cartes par
     * page est validé, mais ne compte que pour la fiche d'activité (grille de chaque diapositive). Comme l'export Word,
     * enregistré dans l'historique une fois le fichier généré.
     *
     * @throws ErreurMetier les refus de {@link #exporterWord}
     */
    public FichierFicheVue exporterPowerPoint(ExportFicheCommande commande) {
        Export export = preparerExport(commande);
        byte[] octets = ExportPowerPoint.generer(new ExportPowerPoint.Contenu(export.titre(),
                commande.reglages().modele(), export.fiche().pages(), export.ecritures(), commande.afficherArticle(),
                export.fichiers(), export.fiche().credits(), commande.reglages().cartesParPage(), export.consigne()));
        enregistrer(commande, export);
        return new FichierFicheVue(nomFichier(export.titre()) + ".pptx", FichierFicheVue.TYPE_PPTX, octets);
    }

    /**
     * Ce que les deux exports écrivent : le titre nettoyé, l'Aperçu, les Écritures ordonnées, les fichiers lus et la
     * consigne nettoyée ({@link #nettoyerConsigne}, vide si absente), le libellé de la source et la sélection normalisée
     * pour l'historique.
     */
    private record Export(String titre, ApercuFicheVue fiche, List<EcritureFiche> ecritures,
            Map<UUID, FichierImageVue> fichiers, String consigne, String libelleSource, List<UUID> selection) {
    }

    /**
     * Enregistre l'export réussi dans l'historique, au mieux : un échec de l'enregistrement est journalisé (sans donnée
     * personnelle) et n'empêche pas de rendre le fichier déjà généré.
     */
    private void enregistrer(ExportFicheCommande commande, Export export) {
        try {
            historique.enregistrer(commande, export.titre(), export.consigne(), export.libelleSource(),
                    export.selection());
        } catch (RuntimeException echec) {
            LOG.warnf("Export de Fiche non enregistré dans l'historique : %s", echec.getClass().getName());
        }
    }

    /**
     * Validations communes aux exports, puis l'Aperçu et la lecture des fichiers {@code GRANDE} de ses cartes (autres
     * Images d'une planche comprises).
     */
    private Export preparerExport(ExportFicheCommande commande) {
        if (commande == null) {
            throw new ErreurMetier(400, CODE_REQUETE_INVALIDE, "Les réglages de la fiche sont obligatoires");
        }
        valider(commande.reglages());
        if (commande.ecritures() == null) {
            throw new ErreurMetier(400, CODE_REQUETE_INVALIDE, "Les écritures sont obligatoires");
        }
        if (commande.afficherArticle() == null) {
            throw new ErreurMetier(400, CODE_REQUETE_INVALIDE, "L'affichage de l'article est obligatoire");
        }
        String titre = commande.titre() == null ? "" : commande.titre().strip();
        if (titre.codePointCount(0, titre.length()) > LONGUEUR_MAX_TITRE) {
            throw new ErreurMetier(400, CODE_REQUETE_INVALIDE,
                    "Le titre dépasse " + LONGUEUR_MAX_TITRE + " caractères");
        }
        String consigne = commande.consigne() == null ? "" : commande.consigne().strip();
        if (consigne.codePointCount(0, consigne.length()) > LONGUEUR_MAX_CONSIGNE) {
            throw new ErreurMetier(400, CODE_REQUETE_INVALIDE,
                    "La consigne dépasse " + LONGUEUR_MAX_CONSIGNE + " caractères");
        }
        Composition composition = composition(commande.reglages());
        ApercuFicheVue fiche = composition.fiche();
        Map<UUID, FichierImageVue> fichiers = new HashMap<>();
        UUID enseignantId = enseignantCourant.id();
        imagesDesCartes(fiche).forEach(imageId -> fichiersImages.lire(imageId, enseignantId, UsageFichierImage.GRANDE)
                .ifPresent(fichier -> fichiers.put(imageId, fichier)));
        return new Export(titre, fiche, EcrituresFiche.ordonnees(commande.ecritures()), fichiers,
                nettoyerConsigne(consigne), composition.libelleSource(),
                composition.selection());
    }

    /**
     * Consigne sur une ligne : caractères de contrôle C0 et C1 (sauts de ligne, tabulations, U+0085…), de format
     * (U+200B, U+202E…) et
     * séparateurs de ligne ou de paragraphe Unicode remplacés par une espace, espaces consécutives réduites à une
     * seule, ni espace en tête ni en fin.
     */
    static String nettoyerConsigne(String consigne) {
        return consigne.replaceAll("[\\p{Cc}\\p{Cf}\\u2028\\u2029]", " ").replaceAll("\\s+", " ").strip();
    }

    /**
     * Nom du fichier tiré du titre, sans extension : caractères interdits dans un nom de fichier (Windows et macOS),
     * caractères de contrôle et de format (U+202E…) retirés, espaces réduites, ni point ni espace en tête ou en fin,
     * {@value #LONGUEUR_MAX_NOM} caractères au plus ; {@value #NOM_PAR_DEFAUT} s'il ne reste rien, et préfixé de
     * « fiche » pour un nom réservé de Windows (CON, PRN, AUX, NUL, COM1 à COM9, LPT1 à LPT9).
     */
    static String nomFichier(String titre) {
        String nettoye = titre == null ? "" : titre.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}\\p{Cf}]", " ")
                .replaceAll("\\s+", " ");
        nettoye = sansPointsNiEspacesAuxBords(nettoye);
        if (nettoye.codePointCount(0, nettoye.length()) > LONGUEUR_MAX_NOM) {
            int fin = nettoye.offsetByCodePoints(0, LONGUEUR_MAX_NOM);
            nettoye = sansPointsNiEspacesAuxBords(nettoye.substring(0, fin));
        }
        if (nettoye.isEmpty()) {
            return NOM_PAR_DEFAUT;
        }
        return NOM_RESERVE.matcher(nettoye).matches() ? NOM_PAR_DEFAUT + " " + nettoye : nettoye;
    }

    /** Windows retire les points et espaces de fin, et un nom qui commence par un point est caché sous macOS. */
    private static String sansPointsNiEspacesAuxBords(String nom) {
        return nom.replaceAll("^[. ]+", "").replaceAll("[. ]+$", "");
    }

    /**
     * Images des cartes retenues, l'Image liée puis les autres Images d'une planche, dans l'ordre des pages, sans
     * doublon.
     */
    private static Collection<UUID> imagesDesCartes(ApercuFicheVue fiche) {
        Set<UUID> ids = new LinkedHashSet<>();
        fiche.pages().forEach(page -> page.cartes().forEach(carte -> {
            if (carte.image() != null) {
                ids.add(carte.image().id());
            }
            carte.autresImages().forEach(autre -> ids.add(autre.id()));
        }));
        return ids;
    }

    /**
     * Cartes d'identité de toutes les Images des cartes retenues, lues par lot et telles que vocabulaire les montre
     * (AD-2).
     */
    private Map<UUID, CarteIdentiteImageVue> cartesIdentite(ApercuFicheVue fiche) {
        Collection<UUID> ids = imagesDesCartes(fiche);
        return ids.isEmpty() ? Map.of() : images.cartesIdentite(ids);
    }

    /**
     * Identifiants distincts et non nuls de la sélection, dans l'ordre reçu ; {@code null} si la liste est absente,
     * vide ou ne contient que des nuls : la sélection ne compte alors pas comme source.
     */
    private static List<UUID> selection(List<UUID> imageIds) {
        if (imageIds == null) {
            return null;
        }
        List<UUID> ids = imageIds.stream().filter(Objects::nonNull).distinct().toList();
        return ids.isEmpty() ? null : ids;
    }

    private static void valider(ApercuFicheCommande commande) {
        if (commande == null) {
            throw new ErreurMetier(400, CODE_REQUETE_INVALIDE, "La source de la fiche est obligatoire");
        }
        List<UUID> selection = selection(commande.imageIds());
        long sources = Stream.of(commande.preparationId(), commande.filtres(), selection)
                .filter(Objects::nonNull).count();
        if (sources != 1) {
            throw new ErreurMetier(400, CODE_REQUETE_INVALIDE,
                    "La fiche demande une seule source : une préparation, des filtres ou une sélection d'images");
        }
        if (commande.filtres() != null && commande.filtres().provenance() == null) {
            throw new ErreurMetier(400, CODE_REQUETE_INVALIDE, "La provenance doit valoir mes-mots, banque ou tout");
        }
        if (selection != null && selection.size() > IMAGES_MAX_SOURCE) {
            throw new ErreurMetier(400, CODE_REQUETE_INVALIDE,
                    "La sélection compte au plus " + IMAGES_MAX_SOURCE + " images");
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
     * Élément de la source d'une Fiche, commun aux trois sources : un Mot de Préparation ou une Image de la Banque.
     * {@code id} est l'identifiant du Mot dans la Préparation, ou celui de l'Image ; {@code ordre} sert au tri
     * {@code saisie} (ordre de saisie, ou rang dans la source) ; {@code sensId} et {@code categorie} sont ceux du Sens
     * retenu, ou du Sens de l'Image ; {@code image} est l'Image liée ({@code null} : à illustrer), ou l'Image même.
     */
    record ElementFiche(UUID id, String forme, String article, int ordre, UUID sensId, String categorie,
            ImageVue image) {
    }

    /** Élément d'un Mot de Préparation. */
    static ElementFiche element(MotPreparationVue mot) {
        return new ElementFiche(mot.id(), mot.forme(), mot.article(), mot.ordre(), mot.sensId(), mot.categorieSens(),
                mot.image());
    }

    /** Élément d'une Image de la Banque, au rang {@code ordre} de sa source. */
    static ElementFiche element(ImageBanqueVue vue, int ordre) {
        return new ElementFiche(vue.image().id(), vue.mot().forme(), vue.mot().article(), ordre,
                vue.sens() == null ? null : vue.sens().id(), vue.sens() == null ? null : vue.sens().categorie(),
                vue.image());
    }

    /**
     * Composition de la Fiche sans autres Images ({@link #composer(String, List, TriFiche, ModeleFiche, int,
     * Collection, Map)} avec une Map vide).
     */
    static ApercuFicheVue composer(String titre, List<MotPreparationVue> mots, TriFiche tri, ModeleFiche modele,
            int cartesParPage, Collection<UUID> exclus) {
        return composer(titre, mots, tri, modele, cartesParPage, exclus, Map.of());
    }

    /**
     * Composition de la Fiche d'une Préparation ({@link #composerElements}) : chaque Mot donne une carte. Pour la
     * planche seulement, chaque carte reçoit les Images de {@code autresParSens} pour son Sens retenu ({@link #carte}) ;
     * un Mot sans Sens retenu n'en reçoit aucune.
     *
     * @param mots Mots de la Préparation dans l'ordre de saisie
     * @param autresParSens Images proposables classées de chaque Sens, ignorées hors planche
     */
    static ApercuFicheVue composer(String titre, List<MotPreparationVue> mots, TriFiche tri, ModeleFiche modele,
            int cartesParPage, Collection<UUID> exclus, Map<UUID, List<ImageVue>> autresParSens) {
        boolean planche = modele == ModeleFiche.PLANCHE;
        return composerElements(titre, mots.stream().map(Fiches::element).toList(), tri, modele, cartesParPage, exclus,
                retenus -> retenus.stream()
                        .map(element -> carte(element, planche && element.sensId() != null
                                ? autresParSens.getOrDefault(element.sensId(), List.of()) : List.of()))
                        .toList());
    }

    /**
     * Composition de la Fiche d'une source d'Images (Fiche thématique ou sélection, story 4.6,
     * {@link #composerElements}) : une carte par Image. Pour la planche, les Images retenues sont regroupées par Sens
     * après exclusion et tri, dans l'ordre de la première Image de chaque Sens ; chaque rangée prend
     * {@value #IMAGES_PAR_RANGEE_PLANCHE} Images au plus, la première en {@code image} et les suivantes en
     * {@code autresImages}, et une Image de plus ouvre une rangée suivante. L'identifiant d'une rangée est celui de sa
     * première Image.
     *
     * @param elements Images de la source, dans l'ordre de la source
     */
    static ApercuFicheVue composerImages(String titre, List<ElementFiche> elements, TriFiche tri, ModeleFiche modele,
            int cartesParPage, Collection<UUID> exclus) {
        return composerElements(titre, elements, tri, modele, cartesParPage, exclus,
                retenus -> modele == ModeleFiche.PLANCHE ? rangeesParSens(retenus)
                        : retenus.stream().map(element -> carte(element, List.of())).toList());
    }

    /** Rangées de planche d'Images regroupées par Sens ; une Image sans Sens forme sa propre rangée. */
    private static List<CarteFicheVue> rangeesParSens(List<ElementFiche> retenus) {
        Map<Object, List<ElementFiche>> parSens = new LinkedHashMap<>();
        retenus.forEach(element -> parSens.computeIfAbsent(element.sensId() != null ? element.sensId() : element,
                cle -> new ArrayList<>()).add(element));
        List<CarteFicheVue> rangees = new ArrayList<>();
        parSens.values().forEach(groupe -> {
            for (int debut = 0; debut < groupe.size(); debut += IMAGES_PAR_RANGEE_PLANCHE) {
                List<ElementFiche> rangee = groupe.subList(debut,
                        Math.min(debut + IMAGES_PAR_RANGEE_PLANCHE, groupe.size()));
                rangees.add(carte(rangee.get(0), rangee.subList(1, rangee.size()).stream()
                        .map(ElementFiche::image).toList()));
            }
        });
        return List.copyOf(rangees);
    }

    /**
     * Composition commune : exclut les éléments {@code exclus} (identifiants inconnus ou nuls ignorés), trie les autres,
     * les transforme en cartes par {@code cartesDe} et découpe en pages de {@code cartesParPage} cartes pour les Modèles
     * « cartes » et « fiche d'activité », de {@value #LIGNES_PAR_PAGE_LISTE} cartes (une par ligne) pour la liste
     * illustrée, de {@value #LIGNES_PAR_PAGE_PLANCHE} cartes (une par rangée) pour la planche. Seules les cartes retenues
     * comptent dans {@code nombreImagesSupprimees}. La Fiche n'est pas tronquée et n'a pas encore de crédits.
     */
    private static ApercuFicheVue composerElements(String titre, List<ElementFiche> elements, TriFiche tri,
            ModeleFiche modele, int cartesParPage, Collection<UUID> exclus,
            Function<List<ElementFiche>, List<CarteFicheVue>> cartesDe) {
        int parPage = switch (modele) {
            case LISTE -> LIGNES_PAR_PAGE_LISTE;
            case PLANCHE -> LIGNES_PAR_PAGE_PLANCHE;
            case CARTES, ACTIVITE -> cartesParPage;
        };
        Set<UUID> exclusion = exclus.stream().filter(Objects::nonNull).collect(Collectors.toUnmodifiableSet());
        List<MotFicheVue> motsFiche = elements.stream()
                .map(element -> new MotFicheVue(element.id(), element.forme(), !exclusion.contains(element.id())))
                .toList();
        List<CarteFicheVue> cartes = cartesDe.apply(elements.stream()
                .filter(element -> !exclusion.contains(element.id()))
                .sorted(comparateur(tri))
                .toList());
        List<PageFicheVue> pages = new ArrayList<>();
        for (int debut = 0; debut < cartes.size(); debut += parPage) {
            pages.add(new PageFicheVue(pages.size() + 1,
                    cartes.subList(debut, Math.min(debut + parPage, cartes.size()))));
        }
        int supprimees = (int) cartes.stream().filter(carte -> carte.cadreVide() == CadreVideFiche.IMAGE_SUPPRIMEE)
                .count();
        return new ApercuFicheVue(titre, motsFiche, List.copyOf(pages), supprimees, List.of(), false);
    }

    /**
     * Carte de l'élément : son Image ou un cadre vide, et les autres Images de {@code proposables} (déjà classées), sans
     * l'Image de l'élément et sans doublon, de sorte que la carte porte {@value #IMAGES_PAR_RANGEE_PLANCHE} Images au
     * plus.
     */
    private static CarteFicheVue carte(ElementFiche element, List<ImageVue> proposables) {
        ImageVue liee = element.image();
        ImageVue image = liee == null || SUPPRIMEE.equals(liee.aRemplacer()) ? null : liee;
        CadreVideFiche cadre = image != null ? null
                : liee == null ? CadreVideFiche.A_ILLUSTRER : CadreVideFiche.IMAGE_SUPPRIMEE;
        int place = IMAGES_PAR_RANGEE_PLANCHE - (image == null ? 0 : 1);
        Set<UUID> vues = new LinkedHashSet<>();
        if (liee != null) {
            vues.add(liee.id());
        }
        List<ImageVue> autres = proposables.stream()
                .filter(Objects::nonNull)
                .filter(autre -> vues.add(autre.id()))
                .limit(place)
                .toList();
        return new CarteFicheVue(element.id(), element.forme(), element.article(), image, cadre, autres);
    }

    private static Comparator<ElementFiche> comparateur(TriFiche tri) {
        Comparator<ElementFiche> saisie = Comparator.comparingInt(ElementFiche::ordre);
        Collator collator = Collator.getInstance(Locale.FRENCH);
        Comparator<ElementFiche> alphabetique = Comparator.comparing(ElementFiche::forme, collator);
        return switch (tri) {
            case SAISIE -> saisie;
            case ALPHABETIQUE -> alphabetique.thenComparing(saisie);
            case CATEGORIE -> Comparator.comparingInt(Fiches::rangCategorie).thenComparing(alphabetique)
                    .thenComparing(saisie);
        };
    }

    /** Rang de la catégorie du Sens : nom, verbe, adjectif, adverbe, autre, puis sans catégorie. */
    private static int rangCategorie(ElementFiche element) {
        return CategorieGrammaticale.deValeur(element.categorie()).map(Enum::ordinal)
                .orElse(CategorieGrammaticale.values().length);
    }
}
