package fr.corpusmots.importation.service;

import static fr.corpusmots.importation.service.DocumentsDeTest.docx;
import static fr.corpusmots.importation.service.DocumentsDeTest.image;
import static fr.corpusmots.importation.service.DocumentsDeTest.texte;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import fr.corpusmots.vocabulaire.service.FichiersDeTest;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.apache.poi.common.usermodel.PictureType;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.junit.jupiter.api.Test;

/** Règles d'association de l'extraction d'un .docx (Design Notes de la story 5.1, partie 1). */
class ExtractionDocxTest {

    private static final byte[] A = FichiersDeTest.png(10, 10);
    private static final byte[] B = FichiersDeTest.png(11, 10);
    private static final byte[] C = FichiersDeTest.png(12, 10);

    @Test
    void unTableauDImagesAuDessusDesMotsDonneUnePaireParColonne() throws Exception {
        byte[] fichier = docx(document -> {
            XWPFTable tableau = document.createTable(2, 3);
            byte[][] images = { A, B, C };
            String[] mots = { "le loup", "la chèvre", "le chou" };
            for (int colonne = 0; colonne < 3; colonne++) {
                image(tableau.getRow(0).getCell(colonne).getParagraphs().get(0), images[colonne]);
                tableau.getRow(1).getCell(colonne).setText(mots[colonne]);
            }
        });

        List<PaireBrute> paires = ExtractionDocx.extraire(fichier);

        assertEquals(List.of("le loup", "la chèvre", "le chou"), textes(paires));
        assertArrayEquals(A, paires.get(0).octets());
        assertArrayEquals(C, paires.get(2).octets());
    }

    @Test
    void uneImageEtSonTexteDansLaMemeCelluleVontEnsemble() throws Exception {
        byte[] fichier = docx(document -> {
            XWPFTable tableau = document.createTable(2, 1);
            XWPFParagraph paragraphe = tableau.getRow(0).getCell(0).getParagraphs().get(0);
            image(paragraphe, A);
            texte(paragraphe, " chat");
            tableau.getRow(1).getCell(0).setText("pas celui-ci");
        });

        assertEquals(List.of("chat"), textes(ExtractionDocx.extraire(fichier)));
    }

    @Test
    void uneCelluleSansTexteNiCelluleDessousDonneUnMotVide() throws Exception {
        byte[] fichier = docx(document -> image(document.createTable(1, 1).getRow(0).getCell(0).getParagraphs()
                .get(0), A));

        assertEquals(List.of(""), textes(ExtractionDocx.extraire(fichier)));
    }

    @Test
    void uneCelluleDessousQuiPorteUneImageNeDonnePasSonTexte() throws Exception {
        byte[] fichier = docx(document -> {
            XWPFTable tableau = document.createTable(2, 1);
            image(tableau.getRow(0).getCell(0).getParagraphs().get(0), A);
            XWPFParagraph dessous = tableau.getRow(1).getCell(0).getParagraphs().get(0);
            image(dessous, B);
            texte(dessous, "chèvre");
        });

        assertEquals(List.of("", "chèvre"), textes(ExtractionDocx.extraire(fichier)));
    }

    @Test
    void lesCaracteresDeFormatSontRetiresDuMotPropose() throws Exception {
        byte[] fichier = docx(document -> {
            XWPFParagraph paragraphe = document.createParagraph();
            image(paragraphe, A);
            texte(paragraphe, "\uFEFFpa\u00ADpil\u200Elon\u200F");
        });

        assertEquals(List.of("papillon"), textes(ExtractionDocx.extraire(fichier)));
    }

    @Test
    void uneImageSeuleEstAssocieeAuParagrapheSuivantNettoye() throws Exception {
        byte[] fichier = docx(document -> {
            image(document.createParagraph(), A);
            document.createParagraph();
            texte(document.createParagraph(), "  le  \tloup  ");
        });

        assertEquals(List.of("le loup"), textes(ExtractionDocx.extraire(fichier)));
    }

    @Test
    void sansParagrapheSuivantLImagePrendLeParagraphePrecedent() throws Exception {
        byte[] fichier = docx(document -> {
            texte(document.createParagraph(), "le loup");
            image(document.createParagraph(), A);
            texte(document.createParagraph(), "la chèvre");
            image(document.createParagraph(), B);
            image(document.createParagraph(), C);
        });

        // A : le suivant ; B : le suivant est une image, donc le précédent sans image ; C : pas de suivant, et le
        // précédent est une image.
        assertEquals(List.of("la chèvre", "la chèvre", ""), textes(ExtractionDocx.extraire(fichier)));
    }

    @Test
    void leTexteDuParagrapheDeLImagePasseAvantSesVoisins() throws Exception {
        byte[] fichier = docx(document -> {
            XWPFParagraph paragraphe = document.createParagraph();
            texte(paragraphe, "le ");
            image(paragraphe, A);
            texte(paragraphe, "loup");
            texte(document.createParagraph(), "la chèvre");
        });

        assertEquals(List.of("le loup"), textes(ExtractionDocx.extraire(fichier)));
    }

    @Test
    void leMotProposeEstLimiteA200Caracteres() throws Exception {
        byte[] fichier = docx(document -> {
            XWPFParagraph paragraphe = document.createParagraph();
            image(paragraphe, A);
            texte(paragraphe, "a".repeat(250));
        });

        assertEquals("a".repeat(200), ExtractionDocx.extraire(fichier).getFirst().texte());
    }

    @Test
    void uneImageEmfEstExtraiteTelleQuelle() throws Exception {
        byte[] fichier = docx(document -> image(document.createParagraph(), DocumentsDeTest.EMF, PictureType.EMF));

        assertArrayEquals(DocumentsDeTest.EMF, ExtractionDocx.extraire(fichier).getFirst().octets());
    }

    @Test
    void unFichierQuiNEstPasUnDocxEstRefuse() {
        assertThrows(Exception.class,
                () -> ExtractionDocx.extraire("pas un docx".getBytes(StandardCharsets.UTF_8)));
    }

    private static List<String> textes(List<PaireBrute> paires) {
        return paires.stream().map(PaireBrute::texte).toList();
    }
}
