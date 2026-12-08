package fr.corpusmots.importation.service;

import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.apache.poi.sl.usermodel.Placeholder;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFGroupShape;
import org.apache.poi.xslf.usermodel.XSLFPictureData;
import org.apache.poi.xslf.usermodel.XSLFPictureShape;
import org.apache.poi.xslf.usermodel.XSLFShape;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.apache.poi.xslf.usermodel.XSLFTextShape;

/**
 * Extraction des paires image + texte d'un .pptx (Apache POI), diapositive par diapositive, formes groupées comprises
 * (les images du masque et des dispositions sont ignorées). On calcule la distance entre le centre de chaque image et le
 * centre de chaque zone de texte non vide de la diapositive (pieds de page, dates et numéros de
 * diapositive exclus) ; les couples les plus proches sont associés en premier, une
 * zone de texte au plus par image et une image au plus par zone. Une image restée seule a un texte vide. Les paires
 * suivent l'ordre des formes de chaque diapositive.
 */
final class ExtractionPptx {

    private ExtractionPptx() {
    }

    /**
     * Paires du document, diapositive par diapositive.
     *
     * @throws IOException ou toute exception de POI si le fichier n'est pas un .pptx lisible
     */
    static List<PaireBrute> extraire(byte[] fichier) throws IOException {
        try (XMLSlideShow presentation = new XMLSlideShow(new ByteArrayInputStream(fichier))) {
            List<PaireBrute> paires = new ArrayList<>();
            for (XSLFSlide diapositive : presentation.getSlides()) {
                Formes formes = new Formes();
                parcourir(diapositive.getShapes(), new AffineTransform(), formes);
                paires.addAll(associer(formes));
            }
            return paires;
        }
    }

    private record Image(byte[] octets, Point2D centre) {
    }

    private record Zone(String texte, Point2D centre) {
    }

    private record Couple(int image, int zone, double distance) {
    }

    private static final class Formes {
        final List<Image> images = new ArrayList<>();
        final List<Zone> zones = new ArrayList<>();
    }

    /** Relève images et zones de texte, centres ramenés aux coordonnées de la diapositive par {@code repere}. */
    private static void parcourir(List<XSLFShape> formes, AffineTransform repere, Formes releve) {
        for (XSLFShape forme : formes) {
            if (forme instanceof XSLFGroupShape groupe) {
                parcourir(groupe.getShapes(), repereDuGroupe(groupe, repere), releve);
            } else if (forme instanceof XSLFPictureShape image) {
                releve.images.add(new Image(octets(image), centre(image.getAnchor(), repere)));
            } else if (forme instanceof XSLFTextShape zone && !informationDeDiapositive(zone)) {
                String texte = TextePropose.nettoyer(zone.getText());
                if (!texte.isEmpty()) {
                    releve.zones.add(new Zone(texte, centre(zone.getAnchor(), repere)));
                }
            }
        }
    }

    /** Pied de page, date ou numéro de diapositive : jamais le Mot d'une image. */
    private static boolean informationDeDiapositive(XSLFTextShape zone) {
        if (!zone.isPlaceholder()) {
            return false;
        }
        Placeholder type = zone.getPlaceholder();
        return type == Placeholder.FOOTER || type == Placeholder.DATETIME || type == Placeholder.SLIDE_NUMBER;
    }

    /**
     * Repère des formes d'un groupe : leurs coordonnées sont exprimées dans le cadre intérieur du groupe
     * ({@code chOff}, {@code chExt}), que le groupe place sur son propre cadre ({@code off}, {@code ext}).
     */
    private static AffineTransform repereDuGroupe(XSLFGroupShape groupe, AffineTransform parent) {
        Rectangle2D exterieur = groupe.getAnchor();
        Rectangle2D interieur = groupe.getInteriorAnchor();
        AffineTransform repere = new AffineTransform(parent);
        if (exterieur == null || interieur == null) {
            return repere;
        }
        double echelleX = interieur.getWidth() > 0 ? exterieur.getWidth() / interieur.getWidth() : 1;
        double echelleY = interieur.getHeight() > 0 ? exterieur.getHeight() / interieur.getHeight() : 1;
        repere.translate(exterieur.getX(), exterieur.getY());
        repere.scale(echelleX, echelleY);
        repere.translate(-interieur.getX(), -interieur.getY());
        return repere;
    }

    private static Point2D centre(Rectangle2D cadre, AffineTransform repere) {
        Point2D centre = cadre == null ? new Point2D.Double() : new Point2D.Double(cadre.getCenterX(), cadre.getCenterY());
        return repere.transform(centre, null);
    }

    private static List<PaireBrute> associer(Formes formes) {
        List<Couple> couples = new ArrayList<>();
        for (int image = 0; image < formes.images.size(); image++) {
            for (int zone = 0; zone < formes.zones.size(); zone++) {
                couples.add(new Couple(image, zone,
                        formes.images.get(image).centre().distance(formes.zones.get(zone).centre())));
            }
        }
        couples.sort(Comparator.comparingDouble(Couple::distance).thenComparingInt(Couple::image)
                .thenComparingInt(Couple::zone));
        String[] textes = new String[formes.images.size()];
        boolean[] zonePrise = new boolean[formes.zones.size()];
        for (Couple couple : couples) {
            if (textes[couple.image()] == null && !zonePrise[couple.zone()]) {
                textes[couple.image()] = formes.zones.get(couple.zone()).texte();
                zonePrise[couple.zone()] = true;
            }
        }
        List<PaireBrute> paires = new ArrayList<>();
        for (int image = 0; image < textes.length; image++) {
            paires.add(new PaireBrute(formes.images.get(image).octets(), textes[image] == null ? "" : textes[image]));
        }
        return paires;
    }

    private static byte[] octets(XSLFPictureShape image) {
        XSLFPictureData donnees = image.getPictureData();
        byte[] octets = donnees == null ? null : donnees.getData();
        return octets == null ? new byte[0] : octets;
    }
}
