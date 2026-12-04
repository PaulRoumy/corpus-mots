package fr.corpusmots.fiches.service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/**
 * Mise en forme commune aux exports d'une Fiche ({@link ExportWord}, {@link ExportPowerPoint}) : polices des Écritures
 * (décision 2a de Paul), polices OFL à intégrer, légende du cadre vide, nettoyage des textes et taille native des
 * Images. Logique pure, sans ressource réseau.
 */
final class MiseEnFormeFiche {

    static final String POLICE_SCRIPT = "Andika";
    static final String POLICE_CURSIVE = "Playwrite FR Moderne";
    static final String POLICE_ARIAL = "Arial";

    /** Légende du cadre vide d'une Image supprimée, comme dans l'Aperçu. */
    static final String LEGENDE_IMAGE_SUPPRIMEE = "image supprimée";

    /** Estimation prudente de la largeur moyenne d'un caractère, en fraction de la taille de police. */
    static final double CHASSE = 0.6;
    /** Estimation plus large pour les capitales (Andika en majuscules) et la cursive (Playwrite FR Moderne). */
    static final double CHASSE_LARGE = 0.75;

    /** Caractères de contrôle interdits en XML 1.0. */
    private static final String CONTROLES_INTERDITS = "[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F]";

    /** Police OFL intégrée aux exports : nom de famille, fichier TTF du classpath, famille OOXML (Word). */
    record PoliceIntegree(String nom, String ressource, String famille) {

        /** Octets du fichier TTF, lus une fois dans le classpath. */
        byte[] octets() {
            return PolicesFiche.OCTETS.get(ressource);
        }
    }

    static final PoliceIntegree ANDIKA = new PoliceIntegree(POLICE_SCRIPT, "polices/andika/Andika-Regular.ttf",
            "swiss");
    static final PoliceIntegree PLAYWRITE = new PoliceIntegree(POLICE_CURSIVE,
            "polices/playwrite-fr-moderne/PlaywriteFRModerne-wght.ttf", "script");

    private MiseEnFormeFiche() {
    }

    /**
     * Polices à intégrer : Andika toujours (titre, crédits, légende, script, capitales), Playwrite FR Moderne seulement
     * s'il y a des lignes cursives. Arial, police du système, n'est jamais intégrée.
     */
    static List<PoliceIntegree> policesIntegrees(List<EcritureFiche> ecritures) {
        return ecritures.contains(EcritureFiche.CURSIVE) ? List.of(ANDIKA, PLAYWRITE) : List.of(ANDIKA);
    }

    static String police(EcritureFiche ecriture) {
        return switch (ecriture) {
            case CAPITALES, SCRIPT -> POLICE_SCRIPT;
            case CURSIVE -> POLICE_CURSIVE;
            case ARIAL -> POLICE_ARIAL;
        };
    }

    /**
     * Largeur estimée de la ligne d'Écriture la plus large de la Fiche, en multiples de la taille de police
     * ({@value #CHASSE} em par caractère, {@value #CHASSE_LARGE} em en capitales et en cursive) ; 0 sans ligne.
     */
    static double plusLongueLigne(List<CarteFicheVue> cartes, List<EcritureFiche> ecritures, boolean afficherArticle) {
        return cartes.stream()
                .flatMap(carte -> ecritures.stream().map(ecriture -> largeurEstimee(EcrituresFiche.texte(
                        carte.forme(), carte.article(), ecriture, afficherArticle), ecriture)))
                .mapToDouble(Double::doubleValue).max().orElse(0);
    }

    /** Largeur estimée d'une ligne, en multiples de la taille de police. */
    private static double largeurEstimee(String texte, EcritureFiche ecriture) {
        double chasse = ecriture == EcritureFiche.CAPITALES || ecriture == EcritureFiche.CURSIVE ? CHASSE_LARGE
                : CHASSE;
        return texte.codePointCount(0, texte.length()) * chasse;
    }

    /** Texte sans caractère de contrôle interdit en XML, qu'un fichier Office ne peut pas contenir. */
    static String nettoyer(String texte) {
        return texte.replaceAll(CONTROLES_INTERDITS, "");
    }

    /** Largeur et hauteur en pixels d'un JPEG ou d'un PNG, sans le décoder ; vide s'il est illisible. */
    static Optional<int[]> dimensions(byte[] octets) {
        try (ImageInputStream entree = ImageIO.createImageInputStream(new ByteArrayInputStream(octets))) {
            if (entree == null) {
                return Optional.empty();
            }
            Iterator<ImageReader> lecteurs = ImageIO.getImageReaders(entree);
            if (!lecteurs.hasNext()) {
                return Optional.empty();
            }
            ImageReader lecteur = lecteurs.next();
            try {
                lecteur.setInput(entree);
                int largeur = lecteur.getWidth(0);
                int hauteur = lecteur.getHeight(0);
                return largeur > 0 && hauteur > 0 ? Optional.of(new int[] { largeur, hauteur }) : Optional.empty();
            } finally {
                lecteur.dispose();
            }
        } catch (IOException | RuntimeException illisible) {
            return Optional.empty();
        }
    }

    /** Fichiers TTF des polices OFL, lus une fois dans le classpath. */
    private static final class PolicesFiche {

        private static final Map<String, byte[]> OCTETS = Map.of(
                ANDIKA.ressource(), lire(ANDIKA.ressource()),
                PLAYWRITE.ressource(), lire(PLAYWRITE.ressource()));

        private static byte[] lire(String ressource) {
            try (InputStream entree = MiseEnFormeFiche.class.getClassLoader().getResourceAsStream(ressource)) {
                if (entree == null) {
                    throw new IllegalStateException("Police absente du classpath : " + ressource);
                }
                return entree.readAllBytes();
            } catch (IOException erreur) {
                throw new UncheckedIOException(erreur);
            }
        }
    }
}
