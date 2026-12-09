package fr.corpusmots.importation.service;

import fr.corpusmots.commun.api.ErreurMetier;
import fr.corpusmots.commun.service.EnseignantCourant;
import fr.corpusmots.importation.persistance.ImportBrouillon;
import fr.corpusmots.importation.persistance.ImportBrouillonRepository;
import fr.corpusmots.importation.persistance.ImportFichier;
import fr.corpusmots.importation.persistance.ImportFichierRepository;
import fr.corpusmots.importation.persistance.ImportPaireRepository;
import fr.corpusmots.importation.persistance.PaireResume;
import fr.corpusmots.vocabulaire.service.ImageReduiteVue;
import fr.corpusmots.vocabulaire.service.ReductionImages;
import fr.corpusmots.vocabulaire.service.TypeImage;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.apache.poi.poifs.filesystem.FileMagic;
import org.jboss.logging.Logger;

/**
 * Brouillons d'Import de l'enseignant connecté (FR-23, FR-25, AD-11, stories 5.1 et 5.5) : ouverture du brouillon en
 * cours (un seul par enseignant), dépôt d'un fichier .docx ou .pptx, lecture, octets d'une paire, résumé du brouillon en
 * cours et abandon. Rien n'est créé dans {@code vocabulaire} : ni Image, ni Mot, ni Sens (AD-11, AD-19).
 *
 * <p>Un dépôt lit et extrait le fichier (Apache POI), puis réduit chaque image par {@link ReductionImages} en type
 * {@code inconnu}, hors de toute transaction ; seule l'écriture du fichier et de ses paires en ouvre une, courte
 * ({@link DepotsImport}). Une image d'un format refusé par la réduction (EMF, WMF, TIFF, SVG…) est comptée dans
 * {@code imagesIgnorees} ; une image aux octets d'origine identiques à une image déjà gardée dans le brouillon
 * (empreinte SHA-256) ne donne pas de paire.
 */
@ApplicationScoped
public class Imports {

    public static final String CODE_INTROUVABLE = "ressource.introuvable";
    public static final String CODE_BROUILLON_CLOS = "importation.brouillon_clos";
    public static final String CODE_FORMAT_ANCIEN = "importation.format_ancien";
    public static final String CODE_FICHIER_ILLISIBLE = "importation.fichier_illisible";

    static final int LONGUEUR_NOM_MAX = 255;
    static final String NOM_PAR_DEFAUT = "fichier";

    private static final Logger LOG = Logger.getLogger(Imports.class);

    @Inject
    EnseignantCourant enseignantCourant;

    @Inject
    ReductionImages reduction;

    @Inject
    DepotsImport depots;

    @Inject
    ImportBrouillonRepository brouillons;

    @Inject
    ImportFichierRepository fichiers;

    @Inject
    ImportPaireRepository paires;

    @Inject
    VerificationImport verification;

    /**
     * Brouillon en cours de l'enseignant connecté : celui qui est déjà ouvert, relu comme par {@link #lire}, ou un
     * nouveau, vide, s'il n'en a pas (un seul brouillon en cours par enseignant, story 5.5). Deux appels simultanés ne
     * créent qu'un brouillon : l'insertion perdante relit celui de l'autre.
     */
    @Transactional
    public OuvertureImportVue ouvrir() {
        UUID enseignantId = enseignantCourant.id();
        Optional<ImportBrouillon> ouvert = brouillons.ouvertDe(enseignantId);
        if (ouvert.isPresent()) {
            return new OuvertureImportVue(lire(ouvert.get().id()), false);
        }
        boolean cree = brouillons.creerSiAucunOuvert(enseignantId);
        Optional<ImportBrouillon> relu = brouillons.ouvertDe(enseignantId);
        if (relu.isEmpty()) {
            // Insertion perdue contre un brouillon déjà abandonné avant la relecture : un second essai.
            cree = brouillons.creerSiAucunOuvert(enseignantId);
            relu = brouillons.ouvertDe(enseignantId);
        }
        ImportBrouillon brouillon = relu
                .orElseThrow(() -> new IllegalStateException("Brouillon en cours introuvable après sa création"));
        return new OuvertureImportVue(cree ? new ImportBrouillonVue(brouillon.id(), brouillon.etat(), List.of())
                : lire(brouillon.id()), cree);
    }

    /** Brouillon en cours de l'enseignant connecté, résumé pour l'accueil ; vide s'il n'en a pas. */
    @Transactional
    public Optional<ImportEnCoursVue> lireEnCours() {
        return brouillons.ouvertDe(enseignantCourant.id())
                .map(brouillon -> new ImportEnCoursVue(brouillon.id(),
                        fichiers.duBrouillon(brouillon.id()).stream().map(ImportFichier::nom).toList(),
                        paires.nombreAValider(brouillon.id())));
    }

    /**
     * Abandonne le brouillon {@code brouillonId} de l'enseignant connecté : il passe à {@code abandonne}, clos
     * maintenant, et sera purgé dans 30 jours. Aucune Image n'est créée ni supprimée ; les Images déjà validées restent
     * dans Mes mots. Rejoué sur un brouillon déjà abandonné, sans effet.
     *
     * @throws ErreurMetier {@code 404 ressource.introuvable} pour le brouillon d'un collègue ou inconnu ;
     *         {@code 409 importation.brouillon_clos} s'il est déjà {@code valide}
     */
    @Transactional
    public void abandonner(UUID brouillonId) {
        // Sous le verrou du brouillon : une validation de paire simultanée passe avant ou après, jamais entre les deux.
        ImportBrouillon brouillon = brouillons.verrouille(brouillonId, enseignantCourant.id())
                .orElseThrow(Imports::introuvable);
        if (brouillon.abandonne()) {
            return;
        }
        DepotsImport.ouvert(brouillon);
        brouillons.abandonner(brouillonId);
    }

    /**
     * Brouillon {@code brouillonId} de l'enseignant connecté : ses fichiers dans l'ordre de dépôt, et les paires de
     * chacun dans l'ordre du document, avec leur vérification ({@link VerificationImport}).
     *
     * @throws ErreurMetier {@code 404 ressource.introuvable} pour le brouillon d'un collègue ou inconnu
     */
    @Transactional
    public ImportBrouillonVue lire(UUID brouillonId) {
        ImportBrouillon brouillon = brouillons.duProprietaire(brouillonId, enseignantCourant.id())
                .orElseThrow(Imports::introuvable);
        List<ImportFichier> deposes = fichiers.duBrouillon(brouillonId);
        Map<UUID, List<ImportPaireVue>> parFichier = new LinkedHashMap<>();
        deposes.forEach(fichier -> parFichier.put(fichier.id(), new ArrayList<>()));
        List<PaireResume> resumes = paires.resumes(parFichier.keySet());
        List<ImportPaireVue> vues = verification.vues(resumes);
        for (int rang = 0; rang < resumes.size(); rang++) {
            parFichier.get(resumes.get(rang).fichierId()).add(vues.get(rang));
        }
        return new ImportBrouillonVue(brouillon.id(), brouillon.etat(), deposes.stream()
                .map(fichier -> new ImportFichierVue(fichier.id(), fichier.nom(), fichier.ordre(), fichier.statut(),
                        fichier.codeProbleme(), fichier.imagesIgnorees(), List.copyOf(parFichier.get(fichier.id()))))
                .toList());
    }

    /**
     * Octets de la paire {@code paireId} du brouillon {@code brouillonId} de l'enseignant connecté.
     *
     * @param miniature vrai pour la miniature (256 px au plus), faux pour l'image réduite
     * @throws ErreurMetier {@code 404 ressource.introuvable} si la paire n'est pas dans ce brouillon de l'enseignant
     */
    @Transactional
    public FichierPaireImportVue fichierPaire(UUID brouillonId, UUID paireId, boolean miniature) {
        return paires.fichier(brouillonId, paireId, enseignantCourant.id(), miniature)
                .map(fichier -> new FichierPaireImportVue(fichier.octets(), fichier.typeMime()))
                .orElseThrow(Imports::introuvable);
    }

    /**
     * Dépose un fichier dans le brouillon {@code brouillonId} de l'enseignant connecté et en extrait les paires. Un
     * fichier .doc ou .ppt, ou un .docx ou .pptx illisible, ou d'une autre extension, est gardé en problème, sans paire.
     *
     * @param nomFichier nom du fichier sur le poste de l'enseignant ; son extension décide de la lecture
     * @param chemin fichier reçu, déjà écrit sur disque par le serveur
     * @param taille taille de ce fichier, en octets
     * @throws ErreurMetier {@code 404 ressource.introuvable} pour le brouillon d'un collègue ou inconnu ;
     *         {@code 409 importation.brouillon_clos} s'il n'est plus {@code en_cours} ;
     *         {@code 413 requete.trop_volumineuse} si le fichier dépasse la taille maximale
     */
    public ImportFichierVue deposer(UUID brouillonId, String nomFichier, Path chemin, long taille) {
        UUID enseignantId = enseignantCourant.id();
        Set<String> empreintes = new HashSet<>(depots.empreintesSiOuvert(brouillonId, enseignantId));
        reduction.verifierTaille(taille);
        String nom = nom(nomFichier);
        // Extension lue avant la troncature du nom : un nom très long garde sa lecture.
        Lecture lecture = lireFichier(extension(nettoyerNom(nomFichier)), chemin);
        if (lecture.codeProbleme() != null) {
            return depots.enregistrer(brouillonId, enseignantId, nom, ImportFichierVue.PROBLEME,
                    lecture.codeProbleme(), 0, List.of());
        }
        List<PaireReduite> reduites = new ArrayList<>();
        int ignorees = 0;
        for (PaireBrute brute : lecture.paires()) {
            if (brute.octets().length == 0) {
                ignorees++;
                continue;
            }
            String empreinte = empreinte(brute.octets());
            if (empreintes.contains(empreinte)) {
                continue;
            }
            ImageReduiteVue image;
            try {
                image = reduction.reduire(brute.octets(), TypeImage.INCONNU);
            } catch (ErreurMetier refus) {
                // Chaque occurrence d'une image refusée est comptée : son empreinte n'est pas retenue.
                ignorees++;
                continue;
            }
            empreintes.add(empreinte);
            reduites.add(new PaireReduite(brute.texte(), image, empreinte));
        }
        return depots.enregistrer(brouillonId, enseignantId, nom, ImportFichierVue.EXTRAIT, null, ignorees,
                List.copyOf(reduites));
    }

    static ErreurMetier introuvable() {
        return new ErreurMetier(404, CODE_INTROUVABLE, "Aucun brouillon d'import ne porte cet identifiant");
    }

    /** Paires extraites, ou code du problème qui empêche de lire le fichier. */
    private record Lecture(List<PaireBrute> paires, String codeProbleme) {

        static Lecture probleme(String code) {
            return new Lecture(List.of(), code);
        }
    }

    private static Lecture lireFichier(String extension, Path chemin) {
        if (extension.equals("doc") || extension.equals("ppt")) {
            return Lecture.probleme(CODE_FORMAT_ANCIEN);
        }
        if (!extension.equals("docx") && !extension.equals("pptx")) {
            return Lecture.probleme(CODE_FICHIER_ILLISIBLE);
        }
        byte[] octets;
        try {
            octets = Files.readAllBytes(chemin);
        } catch (IOException erreur) {
            throw new UncheckedIOException(erreur);
        }
        if (FileMagic.valueOf(octets) == FileMagic.OLE2) {
            // Un .doc ou un .ppt renommé.
            return Lecture.probleme(CODE_FORMAT_ANCIEN);
        }
        try {
            return new Lecture(extension.equals("docx") ? ExtractionDocx.extraire(octets)
                    : ExtractionPptx.extraire(octets), null);
        } catch (Exception illisible) {
            LOG.infof("Fichier d'import illisible (%s) : %s", extension, illisible);
            return Lecture.probleme(CODE_FICHIER_ILLISIBLE);
        }
    }

    /** Extension du nom, en minuscules ; vide s'il n'en a pas. */
    static String extension(String nom) {
        int point = nom.lastIndexOf('.');
        return point < 0 ? "" : nom.substring(point + 1).toLowerCase(Locale.ROOT);
    }

    /**
     * Nom affichable du fichier : {@link #nettoyerNom nettoyé}, {@value #LONGUEUR_NOM_MAX} caractères au plus ;
     * {@value #NOM_PAR_DEFAUT} s'il est vide.
     */
    static String nom(String nomFichier) {
        String nom = TextePropose.tronquer(nettoyerNom(nomFichier), LONGUEUR_NOM_MAX).strip();
        return nom.isEmpty() ? NOM_PAR_DEFAUT : nom;
    }

    /**
     * Nom du fichier sans chemin, sans caractère de contrôle ni de format (U+202E…, qui feraient afficher un nom
     * trompeur), rogné, non tronqué ; vide pour {@code null}.
     */
    static String nettoyerNom(String nomFichier) {
        if (nomFichier == null) {
            return "";
        }
        return nomFichier.substring(Math.max(nomFichier.lastIndexOf('/'), nomFichier.lastIndexOf('\\')) + 1)
                .replaceAll("[\\p{Cntrl}\\p{Cf}]", "").strip();
    }

    private static String empreinte(byte[] octets) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(octets));
        } catch (NoSuchAlgorithmException absent) {
            throw new IllegalStateException("SHA-256 indisponible", absent);
        }
    }
}
