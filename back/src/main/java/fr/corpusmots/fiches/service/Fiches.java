package fr.corpusmots.fiches.service;

import fr.corpusmots.commun.api.ErreurMetier;
import fr.corpusmots.commun.service.EnseignantCourant;
import fr.corpusmots.preparations.service.MotPreparationVue;
import fr.corpusmots.preparations.service.PreparationVue;
import fr.corpusmots.preparations.service.PreparationsService;
import fr.corpusmots.vocabulaire.service.CarteIdentiteImageVue;
import fr.corpusmots.vocabulaire.service.CategorieGrammaticale;
import fr.corpusmots.vocabulaire.service.DetectionMots;
import fr.corpusmots.vocabulaire.service.FichierImageVue;
import fr.corpusmots.vocabulaire.service.FichiersImages;
import fr.corpusmots.vocabulaire.service.ImageVue;
import fr.corpusmots.vocabulaire.service.Images;
import fr.corpusmots.vocabulaire.service.UsageFichierImage;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Fiches de cartes (story 4.1), listes illustrées, fiches d'activité et planches de catégorisation (story 4.5) : le
 * calcul unique de la composition d'une Fiche, que reprennent l'Aperçu et les exports (AD-12, UX-DR-34). Rien n'est
 * stocké. La Préparation et ses Mots sont lus par {@link PreparationsService} (AD-1), qui répond {@code 404 ressource.introuvable} pour la
 * Préparation d'un collègue ; les Images arrivent telles que {@code vocabulaire} les montre à l'enseignant courant,
 * sans autre filtre ici (AD-2). Pour une planche de catégorisation, les autres Images de chaque rangée sont les Images
 * {@code proposable} du Sens retenu que {@link DetectionMots#imagesProposablesParSens} lit et classe (FR-9), en une
 * seule lecture pour tous les Sens de la Fiche.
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
    EnseignantCourant enseignantCourant;

    /**
     * Aperçu de la Fiche (cartes, liste illustrée, fiche d'activité ou planche de catégorisation) de la Préparation
     * {@code commande.preparationId()} de l'enseignant courant. Un Modèle {@code null} vaut
     * {@link ModeleFiche#CARTES} ; une valeur inconnue est refusée en amont par la ressource
     * ({@code 400 requete.invalide}). Dans une liste illustrée et une planche, chaque ligne est une carte de l'Aperçu ;
     * une fiche d'activité a les pages des cartes. Pour la planche seulement, les Images proposables des Sens retenus
     * des Mots gardés sont lues en une fois ; les crédits couvrent toutes les Images de la Fiche.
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
        List<UUID> exclus = commande.motsExclus() == null ? List.of() : commande.motsExclus();
        Map<UUID, List<ImageVue>> autresParSens = Map.of();
        if (commande.modele() == ModeleFiche.PLANCHE) {
            Set<UUID> exclusion = exclus.stream().filter(Objects::nonNull).collect(Collectors.toSet());
            Set<UUID> sensIds = mots.stream().filter(mot -> !exclusion.contains(mot.id()))
                    .map(MotPreparationVue::sensId).filter(Objects::nonNull)
                    .collect(Collectors.toCollection(LinkedHashSet::new));
            autresParSens = detection.imagesProposablesParSens(sensIds, preparation.albumId(), preparation.section(),
                    IMAGES_PAR_RANGEE_PLANCHE);
        }
        ApercuFicheVue fiche = composer(preparation.titreAlbum(), mots, commande.tri(), commande.modele(),
                commande.cartesParPage(), exclus, autresParSens);
        return fiche.avecCredits(CreditsFiche.mentions(cartesIdentite(fiche).values()));
    }

    /**
     * Export Word de la Fiche, cartes (story 4.3), liste illustrée, fiche d'activité ou planche de catégorisation
     * (story 4.5) : la composition de l'Aperçu ({@link #apercu}, mêmes cartes, même ordre, mêmes pages et mêmes
     * crédits), écrite en .docx par {@link ExportWord}, une grille de cartes, un tableau de liste, le bandeau de la
     * consigne puis une grille de cartes, ou un tableau de planche par page, en une requête et sans rien stocker
     * (AD-12). Sans transaction propre : l'Aperçu et chaque lecture de fichier ont la leur, et la génération du .docx ne tient aucune connexion. Les fichiers des Images ne
     * sont lus que par {@link FichiersImages#lire} en taille {@code GRANDE} ; un fichier illisible donne un cadre vide
     * sans légende.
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
        return new FichierFicheVue(nomFichier(export.titre()) + ".docx", FichierFicheVue.TYPE_DOCX, octets);
    }

    /**
     * Export PowerPoint de la Fiche (story 4.4, liste illustrée, fiche d'activité et planche en 4.5) : la composition
     * de l'Aperçu (mêmes cartes, même ordre, mêmes crédits), écrite en .pptx par {@link ExportPowerPoint}, une carte
     * par diapositive pour le Modèle « cartes », une page par diapositive pour les autres Modèles ;
     * mêmes validations, mêmes refus et même lecture des fichiers que {@link #exporterWord}. Le nombre de cartes par
     * page est validé, mais ne compte que pour la fiche d'activité (grille de chaque diapositive).
     *
     * @throws ErreurMetier les refus de {@link #exporterWord}
     */
    public FichierFicheVue exporterPowerPoint(ExportFicheCommande commande) {
        Export export = preparerExport(commande);
        byte[] octets = ExportPowerPoint.generer(new ExportPowerPoint.Contenu(export.titre(),
                commande.reglages().modele(), export.fiche().pages(), export.ecritures(), commande.afficherArticle(),
                export.fichiers(), export.fiche().credits(), commande.reglages().cartesParPage(), export.consigne()));
        return new FichierFicheVue(nomFichier(export.titre()) + ".pptx", FichierFicheVue.TYPE_PPTX, octets);
    }

    /**
     * Ce que les deux exports écrivent : le titre nettoyé, l'Aperçu, les Écritures ordonnées, les fichiers lus et la
     * consigne nettoyée ({@link #nettoyerConsigne}, vide si absente).
     */
    private record Export(String titre, ApercuFicheVue fiche, List<EcritureFiche> ecritures,
            Map<UUID, FichierImageVue> fichiers, String consigne) {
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
        ApercuFicheVue fiche = apercu(commande.reglages());
        Map<UUID, FichierImageVue> fichiers = new HashMap<>();
        UUID enseignantId = enseignantCourant.id();
        imagesDesCartes(fiche).forEach(imageId -> fichiersImages.lire(imageId, enseignantId, UsageFichierImage.GRANDE)
                .ifPresent(fichier -> fichiers.put(imageId, fichier)));
        return new Export(titre, fiche, EcrituresFiche.ordonnees(commande.ecritures()), fichiers,
                nettoyerConsigne(consigne));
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
     * Composition de la Fiche sans autres Images ({@link #composer(String, List, TriFiche, ModeleFiche, int,
     * Collection, Map)} avec une Map vide).
     */
    static ApercuFicheVue composer(String titre, List<MotPreparationVue> mots, TriFiche tri, ModeleFiche modele,
            int cartesParPage, Collection<UUID> exclus) {
        return composer(titre, mots, tri, modele, cartesParPage, exclus, Map.of());
    }

    /**
     * Composition de la Fiche : exclut les Mots {@code exclus} (identifiants inconnus ou nuls ignorés), trie les autres,
     * transforme chacun en carte et découpe en pages de {@code cartesParPage} cartes pour les Modèles « cartes » et
     * « fiche d'activité », de {@value #LIGNES_PAR_PAGE_LISTE} cartes (une par ligne) pour la liste illustrée, de
     * {@value #LIGNES_PAR_PAGE_PLANCHE} cartes (une par rangée) pour la planche. Seules les cartes retenues comptent
     * dans {@code nombreImagesSupprimees}. Pour la planche seulement, chaque carte reçoit les Images de
     * {@code autresParSens} pour son Sens retenu ({@link #carte}) ; un Mot sans Sens retenu n'en reçoit aucune.
     *
     * @param mots Mots de la Préparation dans l'ordre de saisie
     * @param autresParSens Images proposables classées de chaque Sens, ignorées hors planche
     */
    static ApercuFicheVue composer(String titre, List<MotPreparationVue> mots, TriFiche tri, ModeleFiche modele,
            int cartesParPage, Collection<UUID> exclus, Map<UUID, List<ImageVue>> autresParSens) {
        int parPage = switch (modele) {
            case LISTE -> LIGNES_PAR_PAGE_LISTE;
            case PLANCHE -> LIGNES_PAR_PAGE_PLANCHE;
            case CARTES, ACTIVITE -> cartesParPage;
        };
        boolean planche = modele == ModeleFiche.PLANCHE;
        Set<UUID> exclusion = exclus.stream().filter(Objects::nonNull).collect(Collectors.toUnmodifiableSet());
        List<MotFicheVue> motsFiche = mots.stream()
                .map(mot -> new MotFicheVue(mot.id(), mot.forme(), !exclusion.contains(mot.id())))
                .toList();
        List<CarteFicheVue> cartes = mots.stream()
                .filter(mot -> !exclusion.contains(mot.id()))
                .sorted(comparateur(tri))
                .map(mot -> carte(mot, planche && mot.sensId() != null
                        ? autresParSens.getOrDefault(mot.sensId(), List.of()) : List.of()))
                .toList();
        List<PageFicheVue> pages = new ArrayList<>();
        for (int debut = 0; debut < cartes.size(); debut += parPage) {
            pages.add(new PageFicheVue(pages.size() + 1,
                    cartes.subList(debut, Math.min(debut + parPage, cartes.size()))));
        }
        int supprimees = (int) cartes.stream().filter(carte -> carte.cadreVide() == CadreVideFiche.IMAGE_SUPPRIMEE)
                .count();
        return new ApercuFicheVue(titre, motsFiche, List.copyOf(pages), supprimees, List.of());
    }

    /**
     * Carte du Mot : son Image liée ou un cadre vide, et les autres Images de {@code proposables} (déjà classées), sans
     * l'Image liée et sans doublon, de sorte que la carte porte {@value #IMAGES_PAR_RANGEE_PLANCHE} Images au plus.
     */
    private static CarteFicheVue carte(MotPreparationVue mot, List<ImageVue> proposables) {
        ImageVue liee = mot.image();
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
        return new CarteFicheVue(mot.id(), mot.forme(), mot.article(), image, cadre, autres);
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
