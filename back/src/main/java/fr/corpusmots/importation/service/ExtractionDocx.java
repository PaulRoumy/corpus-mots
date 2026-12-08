package fr.corpusmots.importation.service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.apache.poi.xwpf.usermodel.IBodyElement;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFPicture;
import org.apache.poi.xwpf.usermodel.XWPFPictureData;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;

/**
 * Extraction des paires image + texte d'un .docx (Apache POI), en parcourant le corps du document dans l'ordre. En-têtes
 * et pieds de page sont ignorés.
 *
 * <ul>
 *   <li>Image dans une cellule de tableau : texte de la même cellule s'il existe, sinon celui de la cellule du dessous
 *       (même colonne) si elle n'a pas d'image, sinon vide.</li>
 *   <li>Image dans un paragraphe : texte de ce paragraphe, sinon celui du paragraphe suivant sans image, sinon celui du
 *       précédent sans image. Les paragraphes vides sont sautés ; une autre image ou un tableau arrête la
 *       recherche.</li>
 * </ul>
 */
final class ExtractionDocx {

    private ExtractionDocx() {
    }

    /**
     * Paires du document, dans l'ordre du corps.
     *
     * @throws IOException ou toute exception de POI si le fichier n'est pas un .docx lisible
     */
    static List<PaireBrute> extraire(byte[] fichier) throws IOException {
        try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(fichier))) {
            List<PaireBrute> paires = new ArrayList<>();
            parcourir(document.getBodyElements(), paires);
            return paires;
        }
    }

    private static void parcourir(List<IBodyElement> elements, List<PaireBrute> paires) {
        for (int rang = 0; rang < elements.size(); rang++) {
            IBodyElement element = elements.get(rang);
            if (element instanceof XWPFParagraph paragraphe) {
                List<XWPFPicture> images = images(paragraphe);
                if (images.isEmpty()) {
                    continue;
                }
                String texte = texte(paragraphe);
                if (texte.isEmpty()) {
                    texte = voisin(elements, rang, 1);
                }
                if (texte.isEmpty()) {
                    texte = voisin(elements, rang, -1);
                }
                for (XWPFPicture image : images) {
                    paires.add(new PaireBrute(octets(image), texte));
                }
            } else if (element instanceof XWPFTable tableau) {
                parcourir(tableau, paires);
            }
        }
    }

    private static void parcourir(XWPFTable tableau, List<PaireBrute> paires) {
        List<XWPFTableRow> lignes = tableau.getRows();
        for (int ligne = 0; ligne < lignes.size(); ligne++) {
            List<XWPFTableCell> cellules = lignes.get(ligne).getTableCells();
            for (int colonne = 0; colonne < cellules.size(); colonne++) {
                XWPFTableCell cellule = cellules.get(colonne);
                List<XWPFPicture> images = new ArrayList<>();
                imagesDe(cellule.getBodyElements(), images);
                if (images.isEmpty()) {
                    continue;
                }
                String texte = texte(cellule);
                if (texte.isEmpty() && ligne + 1 < lignes.size()) {
                    XWPFTableCell dessous = lignes.get(ligne + 1).getCell(colonne);
                    texte = dessous == null || contientImage(dessous) ? "" : texte(dessous);
                }
                for (XWPFPicture image : images) {
                    paires.add(new PaireBrute(octets(image), texte));
                }
            }
        }
    }

    /**
     * Texte du premier paragraphe non vide et sans image dans le sens {@code pas} (1 : suivant, -1 : précédent) ; vide
     * si un paragraphe à image ou un tableau vient avant.
     */
    private static String voisin(List<IBodyElement> elements, int rang, int pas) {
        for (int autre = rang + pas; autre >= 0 && autre < elements.size(); autre += pas) {
            if (!(elements.get(autre) instanceof XWPFParagraph paragraphe) || !images(paragraphe).isEmpty()) {
                return "";
            }
            String texte = texte(paragraphe);
            if (!texte.isEmpty()) {
                return texte;
            }
        }
        return "";
    }

    private static List<XWPFPicture> images(XWPFParagraph paragraphe) {
        List<XWPFPicture> images = new ArrayList<>();
        for (XWPFRun morceau : paragraphe.getRuns()) {
            images.addAll(morceau.getEmbeddedPictures());
        }
        return images;
    }

    private static boolean contientImage(XWPFTableCell cellule) {
        List<XWPFPicture> images = new ArrayList<>();
        imagesDe(cellule.getBodyElements(), images);
        return !images.isEmpty();
    }

    private static void imagesDe(List<IBodyElement> elements, List<XWPFPicture> images) {
        for (IBodyElement element : elements) {
            if (element instanceof XWPFParagraph paragraphe) {
                images.addAll(images(paragraphe));
            } else if (element instanceof XWPFTable tableau) {
                for (XWPFTableRow ligne : tableau.getRows()) {
                    for (XWPFTableCell cellule : ligne.getTableCells()) {
                        imagesDe(cellule.getBodyElements(), images);
                    }
                }
            }
        }
    }

    /** Texte des morceaux du paragraphe, sans la description des images. */
    private static String texte(XWPFParagraph paragraphe) {
        StringBuilder texte = new StringBuilder();
        for (XWPFRun morceau : paragraphe.getRuns()) {
            texte.append(morceau.text());
        }
        return TextePropose.nettoyer(texte.toString());
    }

    private static String texte(XWPFTableCell cellule) {
        StringBuilder texte = new StringBuilder();
        texteDe(cellule.getBodyElements(), texte);
        return TextePropose.nettoyer(texte.toString());
    }

    private static void texteDe(List<IBodyElement> elements, StringBuilder texte) {
        for (IBodyElement element : elements) {
            if (element instanceof XWPFParagraph paragraphe) {
                texte.append(' ').append(texte(paragraphe));
            } else if (element instanceof XWPFTable tableau) {
                for (XWPFTableRow ligne : tableau.getRows()) {
                    for (XWPFTableCell cellule : ligne.getTableCells()) {
                        texteDe(cellule.getBodyElements(), texte);
                    }
                }
            }
        }
    }

    private static byte[] octets(XWPFPicture image) {
        XWPFPictureData donnees = image.getPictureData();
        byte[] octets = donnees == null ? null : donnees.getData();
        return octets == null ? new byte[0] : octets;
    }
}
