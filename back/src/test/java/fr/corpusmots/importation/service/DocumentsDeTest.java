package fr.corpusmots.importation.service;

import java.awt.geom.Rectangle2D;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.function.Consumer;
import org.apache.poi.common.usermodel.PictureType;
import org.apache.poi.util.Units;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFPictureShape;
import org.apache.poi.xslf.usermodel.XSLFShapeContainer;
import org.apache.poi.xslf.usermodel.XSLFTextBox;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;

/** Documents .docx et .pptx fabriqués par Apache POI pour les tests de l'Import. */
public final class DocumentsDeTest {

    /** Octets d'une image EMF, que {@code ReductionImages} refuse. */
    public static final byte[] EMF = { 1, 0, 0, 0, 108, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 32, 69, 77, 70 };

    private DocumentsDeTest() {
    }

    public static byte[] docx(Consumer<XWPFDocument> contenu) {
        try (XWPFDocument document = new XWPFDocument(); ByteArrayOutputStream sortie = new ByteArrayOutputStream()) {
            contenu.accept(document);
            document.write(sortie);
            return sortie.toByteArray();
        } catch (IOException erreur) {
            throw new UncheckedIOException(erreur);
        }
    }

    /** Ajoute au paragraphe un morceau portant l'image PNG {@code png}. */
    public static void image(XWPFParagraph paragraphe, byte[] png) {
        image(paragraphe, png, PictureType.PNG);
    }

    public static void image(XWPFParagraph paragraphe, byte[] octets, PictureType type) {
        XWPFRun morceau = paragraphe.createRun();
        try {
            morceau.addPicture(new ByteArrayInputStream(octets), type, "image", Units.toEMU(40), Units.toEMU(40));
        } catch (Exception erreur) {
            throw new IllegalStateException(erreur);
        }
    }

    /** Ajoute au paragraphe un morceau de texte. */
    public static void texte(XWPFParagraph paragraphe, String texte) {
        paragraphe.createRun().setText(texte);
    }

    public static byte[] pptx(Consumer<XMLSlideShow> contenu) {
        try (XMLSlideShow presentation = new XMLSlideShow(); ByteArrayOutputStream sortie = new ByteArrayOutputStream()) {
            contenu.accept(presentation);
            presentation.write(sortie);
            return sortie.toByteArray();
        } catch (IOException erreur) {
            throw new UncheckedIOException(erreur);
        }
    }

    /** Place l'image PNG {@code png} dans {@code conteneur} (diapositive ou groupe), au cadre donné en points. */
    public static XSLFPictureShape image(XMLSlideShow presentation, XSLFShapeContainer conteneur, byte[] png, double x,
            double y, double largeur, double hauteur) {
        XSLFPictureShape image = conteneur.createPicture(presentation.addPicture(png, org.apache.poi.sl.usermodel.PictureData.PictureType.PNG));
        image.setAnchor(new Rectangle2D.Double(x, y, largeur, hauteur));
        return image;
    }

    /** Place une zone de texte dans {@code conteneur}, au cadre donné en points. */
    public static XSLFTextBox zone(XSLFShapeContainer conteneur, String texte, double x, double y, double largeur,
            double hauteur) {
        XSLFTextBox zone = conteneur.createTextBox();
        zone.setText(texte);
        zone.setAnchor(new Rectangle2D.Double(x, y, largeur, hauteur));
        return zone;
    }
}
