package fr.corpusmots.fiches.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.corpusmots.vocabulaire.service.EtatImage;
import fr.corpusmots.vocabulaire.service.FichierImageVue;
import fr.corpusmots.vocabulaire.service.FichiersDeTest;
import fr.corpusmots.vocabulaire.service.ImageVue;
import fr.corpusmots.vocabulaire.service.TypeImage;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.poi.xwpf.usermodel.IBodyElement;
import org.apache.poi.xwpf.usermodel.ParagraphAlignment;
import org.apache.poi.xwpf.usermodel.TableRowHeightRule;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.junit.jupiter.api.Test;
import org.openxmlformats.schemas.drawingml.x2006.main.CTPositiveSize2D;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTPageSz;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTSectPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STVerticalJc;

/**
 * Export Word sans base (stories 4.3 et 4.5) : cadre vide légendé, mise en page A4, masquage des polices, liste
 * illustrée, fiche d'activité et planche de catégorisation.
 */
class ExportWordTest {

    @Test
    void uneImageSupprimeeDonneUneCelluleBordeeLegendee() throws IOException {
        CarteFicheVue supprimee = new CarteFicheVue(UUID.randomUUID(), "loup", "le", null,
                CadreVideFiche.IMAGE_SUPPRIMEE);
        CarteFicheVue aIllustrer = new CarteFicheVue(UUID.randomUUID(), "four", null, null,
                CadreVideFiche.A_ILLUSTRER);

        try (XWPFDocument docx = relire(List.of(new PageFicheVue(1, List.of(supprimee, aIllustrer))), 2,
                List.of(EcritureFiche.SCRIPT), "Titre", List.of())) {
            XWPFTableCell legendee = docx.getTables().get(0).getRow(0).getCell(0);
            assertEquals("image supprimée", legendee.getText());
            assertTrue(legendee.getCTTc().getTcPr().isSetTcBorders());
            XWPFTableCell vide = docx.getTables().get(0).getRow(2).getCell(0);
            assertEquals("", vide.getText());
            assertTrue(vide.getCTTc().getTcPr().isSetTcBorders());
            XWPFTableCell texte = docx.getTables().get(0).getRow(1).getCell(0);
            assertEquals("loup", texte.getText());
            assertTrue(texte.getParagraphs().stream()
                    .allMatch(paragraphe -> paragraphe.getAlignment() == ParagraphAlignment.CENTER));
            assertEquals(STVerticalJc.TOP, texte.getCTTc().getTcPr().getVAlign().getVal());
            assertEquals("four", docx.getTables().get(0).getRow(3).getCell(0).getText());
        }
    }

    @Test
    void laPageEstUnA4PortraitAuxMargesDeDouzeMillimetres() throws IOException {
        CarteFicheVue carte = new CarteFicheVue(UUID.randomUUID(), "loup", null, null, CadreVideFiche.A_ILLUSTRER);

        try (XWPFDocument docx = relire(List.of(new PageFicheVue(1, List.of(carte))), 1, List.of(), "",
                List.of("Photos : Claire M."))) {
            CTSectPr section = docx.getDocument().getBody().getSectPr();
            CTPageSz taille = section.getPgSz();
            assertEquals(BigInteger.valueOf(11906), taille.getW());
            assertEquals(BigInteger.valueOf(16838), taille.getH());
            assertEquals(BigInteger.valueOf(680), section.getPgMar().getTop());
            assertEquals(BigInteger.valueOf(680), section.getPgMar().getLeft());
            assertEquals("Photos : Claire M.", docx.getFooterList().get(0).getText().strip());
        }
    }

    @Test
    void laCleDeMasquageEstLeGuidLuDuDernierOctetAuPremier() {
        byte[] cle = ExportWord.cleDe("{00112233-4455-6677-8899-AABBCCDDEEFF}");

        assertEquals((byte) 0xFF, cle[0]);
        assertEquals((byte) 0xEE, cle[1]);
        assertEquals((byte) 0x00, cle[15]);
    }

    @Test
    void seulsLesTrenteDeuxPremiersOctetsSontMasques() {
        byte[] police = new byte[40];
        String cle = "{00112233-4455-6677-8899-AABBCCDDEEFF}";

        byte[] masquee = ExportWord.masquer(police, cle);

        assertEquals((byte) 0xFF, masquee[0]);
        assertEquals((byte) 0xFF, masquee[16]);
        assertEquals((byte) 0x00, masquee[15]);
        assertEquals(0, masquee[32]);
        assertArrayEquals(police, ExportWord.masquer(masquee, cle));
    }

    @Test
    void uneImageEstReduiteProportionsGardeesSansJamaisEtreAgrandie() throws IOException {
        CarteFicheVue petite = carteIllustree("loup");
        CarteFicheVue grande = carteIllustree("ours");
        Map<UUID, FichierImageVue> fichiers = Map.of(
                petite.image().id(), new FichierImageVue(FichiersDeTest.jpeg(30, 60), "image/jpeg", 1),
                grande.image().id(), new FichierImageVue(FichiersDeTest.jpeg(1600, 800), "image/jpeg", 1));

        try (XWPFDocument docx = relire(List.of(new PageFicheVue(1, List.of(petite, grande))), 2,
                List.of(EcritureFiche.SCRIPT), "t", List.of(), fichiers)) {
            CTPositiveSize2D taillePetite = etendue(docx.getTables().get(0).getRow(0).getCell(0));
            CTPositiveSize2D tailleGrande = etendue(docx.getTables().get(0).getRow(2).getCell(0));
            // Taille native à 96 ppp : un pixel vaut 9 525 EMU.
            assertEquals(30L * 9525, taillePetite.getCx());
            assertEquals(60L * 9525, taillePetite.getCy());
            assertEquals(2.0, (double) tailleGrande.getCx() / tailleGrande.getCy(), 0.01);
            // Une colonne : largeur utile moins espacements et marges de cellule, en EMU (1 twip = 635 EMU).
            long largeurCellule = (11906 - 2 * 680 - 4 * 57 - 2 * 40) * 635L;
            assertTrue(tailleGrande.getCx() <= largeurCellule, "largeur " + tailleGrande.getCx());
            long hauteurRangee = docx.getTables().get(0).getRow(2).getHeight() * 635L;
            assertTrue(tailleGrande.getCy() < hauteurRangee, "hauteur " + tailleGrande.getCy());
        }
    }

    @Test
    void uneImageQuePoiRefuseDevientUnCadreVideSansLegende() throws IOException {
        CarteFicheVue carte = carteIllustree("loup");
        Map<UUID, FichierImageVue> fichiers = Map.of(carte.image().id(),
                new FichierImageVue(FichiersDeTest.gif(20, 20), "image/gif", 1));

        try (XWPFDocument docx = relire(List.of(new PageFicheVue(1, List.of(carte))), 1,
                List.of(EcritureFiche.SCRIPT), "t", List.of(), fichiers)) {
            XWPFTableCell cadre = docx.getTables().get(0).getRow(0).getCell(0);
            assertTrue(cadre.getCTTc().getTcPr().isSetTcBorders());
            assertEquals("", cadre.getText());
            assertTrue(cadre.getParagraphs().get(0).getRuns().stream()
                    .allMatch(run -> run.getEmbeddedPictures().isEmpty()));
        }
    }

    @Test
    void lesCaracteresDeControleSontRetiresDesTextes() throws IOException {
        CarteFicheVue carte = new CarteFicheVue(UUID.randomUUID(), "lo" + (char) 0x01 + "up", null, null,
                CadreVideFiche.A_ILLUSTRER);

        try (XWPFDocument docx = relire(List.of(new PageFicheVue(1, List.of(carte))), 1,
                List.of(EcritureFiche.SCRIPT), "Ti\ntre" + (char) 0x0B, List.of("Cré" + (char) 0x1F + "dits"))) {
            assertEquals("Ti tre", docx.getParagraphs().get(0).getText());
            assertEquals("loup", docx.getTables().get(0).getRow(1).getCell(0).getText());
            assertEquals("Crédits", docx.getFooterList().get(0).getText().strip());
        }
    }

    // --- Story 4.5, partie 1 : liste illustrée ---

    @Test
    void laListeDonneParPageUnTableauDeDeuxColonnesImageEtEcrituresAlignees() throws IOException {
        List<CarteFicheVue> huit = new ArrayList<>();
        for (int numero = 1; numero <= 8; numero++) {
            huit.add(new CarteFicheVue(UUID.randomUUID(), "mot" + numero, null, null, CadreVideFiche.A_ILLUSTRER));
        }
        List<PageFicheVue> pages = List.of(new PageFicheVue(1, huit), new PageFicheVue(2, List.of(
                new CarteFicheVue(UUID.randomUUID(), "loup", null, null, CadreVideFiche.IMAGE_SUPPRIMEE),
                new CarteFicheVue(UUID.randomUUID(), "four", null, null, CadreVideFiche.A_ILLUSTRER))));

        try (XWPFDocument docx = relireListe(pages, List.of(EcritureFiche.SCRIPT, EcritureFiche.CURSIVE), "Titre",
                List.of("Photos : Claire M."), Map.of())) {
            assertEquals("Titre", docx.getParagraphs().get(0).getText());
            assertEquals(2, docx.getTables().size());
            XWPFTable premier = docx.getTables().get(0);
            assertEquals(8, premier.getRows().size());
            assertEquals(2, docx.getTables().get(1).getRows().size());
            assertTrue(premier.getRows().stream().allMatch(rangee -> rangee.getTableCells().size() == 2));
            assertTrue(premier.getRows().stream()
                    .allMatch(rangee -> rangee.getHeightRule() == TableRowHeightRule.AT_LEAST));
            // Colonne des Images : environ 30 % de la largeur des cellules.
            BigInteger image = new BigInteger(premier.getCTTbl().getTblGrid().getGridColArray(0).getW().toString());
            BigInteger texte = new BigInteger(premier.getCTTbl().getTblGrid().getGridColArray(1).getW().toString());
            assertEquals(0.30, image.doubleValue() / (image.doubleValue() + texte.doubleValue()), 0.01);
            XWPFTableCell ecritures = premier.getRow(2).getCell(1);
            assertEquals(List.of("mot3", "mot3"), ecritures.getParagraphs().stream().map(XWPFParagraph::getText)
                    .toList());
            assertEquals(List.of("Andika", "Playwrite FR Moderne"), ecritures.getParagraphs().stream()
                    .map(paragraphe -> paragraphe.getRuns().get(0).getFontFamily()).toList());
            assertTrue(ecritures.getParagraphs().stream()
                    .allMatch(paragraphe -> paragraphe.getAlignment() == ParagraphAlignment.LEFT));
            assertEquals(STVerticalJc.CENTER, ecritures.getCTTc().getTcPr().getVAlign().getVal());
            XWPFTableCell cadre = premier.getRow(2).getCell(0);
            assertTrue(cadre.getCTTc().getTcPr().isSetTcBorders());
            assertEquals("", cadre.getText());
            XWPFTableCell legendee = docx.getTables().get(1).getRow(0).getCell(0);
            assertEquals("image supprimée", legendee.getText());
            assertEquals(List.of("loup", "loup"), docx.getTables().get(1).getRow(0).getCell(1).getParagraphs()
                    .stream().map(XWPFParagraph::getText).toList());
            assertEquals("Photos : Claire M.", docx.getFooterList().get(0).getText().strip());
        }
    }

    @Test
    void dansLaListeLImageTientDansUnCarreDeLaHauteurDeLaRangee() throws IOException {
        CarteFicheVue petite = carteIllustree("loup");
        CarteFicheVue grande = carteIllustree("ours");
        Map<UUID, FichierImageVue> fichiers = Map.of(
                petite.image().id(), new FichierImageVue(FichiersDeTest.jpeg(30, 60), "image/jpeg", 1),
                grande.image().id(), new FichierImageVue(FichiersDeTest.jpeg(800, 1600), "image/jpeg", 1));

        try (XWPFDocument docx = relireListe(List.of(new PageFicheVue(1, List.of(petite, grande))),
                List.of(EcritureFiche.SCRIPT), "t", List.of(), fichiers)) {
            XWPFTable tableau = docx.getTables().get(0);
            CTPositiveSize2D taillePetite = etendue(tableau.getRow(0).getCell(0));
            CTPositiveSize2D tailleGrande = etendue(tableau.getRow(1).getCell(0));
            assertEquals(30L * 9525, taillePetite.getCx());
            assertEquals(60L * 9525, taillePetite.getCy());
            assertEquals(0.5, (double) tailleGrande.getCx() / tailleGrande.getCy(), 0.01);
            long hauteurRangee = tableau.getRow(1).getHeight() * 635L;
            assertTrue(tailleGrande.getCy() < hauteurRangee, "hauteur " + tailleGrande.getCy());
            // Huit rangées tiennent dans la hauteur utile de la page (1 twip = 635 EMU).
            assertTrue(tableau.getRow(1).getHeight() * 8 < 16838 - 2 * 680, "rangée " + tableau.getRow(1).getHeight());
        }
    }

    @Test
    void dansLaListeLaTailleDesLignesBaissePourQueToutesLesEcrituresTiennent() throws IOException {
        CarteFicheVue carte = new CarteFicheVue(UUID.randomUUID(), "arbre", null, null, CadreVideFiche.A_ILLUSTRER);
        List<PageFicheVue> pages = List.of(new PageFicheVue(1, List.of(carte)));

        try (XWPFDocument une = relireListe(pages, List.of(EcritureFiche.SCRIPT), "t", List.of(), Map.of());
                XWPFDocument quatre = relireListe(pages, List.of(EcritureFiche.CAPITALES, EcritureFiche.SCRIPT,
                        EcritureFiche.CURSIVE, EcritureFiche.ARIAL), "t", List.of(), Map.of())) {
            assertEquals(20, une.getTables().get(0).getRow(0).getCell(1).getParagraphs().get(0).getRuns().get(0)
                    .getFontSizeAsDouble());
            XWPFTableCell cellule = quatre.getTables().get(0).getRow(0).getCell(1);
            List<Double> tailles = cellule.getParagraphs().stream()
                    .map(paragraphe -> paragraphe.getRuns().get(0).getFontSizeAsDouble()).toList();
            assertEquals(1, tailles.stream().distinct().count());
            assertTrue(tailles.get(0) < 20 && tailles.get(0) >= 12, "taille " + tailles.get(0));
            double hauteurLignes = 4 * tailles.get(0) * 1.2 * 20;
            assertTrue(hauteurLignes < quatre.getTables().get(0).getRow(0).getHeight(), "lignes " + hauteurLignes);
        }
    }

    @Test
    void dansLaListeUneImageLargeEstLimiteeALaLargeurDuCarre() throws IOException {
        CarteFicheVue large = carteIllustree("train");
        Map<UUID, FichierImageVue> fichiers = Map.of(large.image().id(),
                new FichierImageVue(FichiersDeTest.jpeg(1600, 800), "image/jpeg", 1));

        try (XWPFDocument docx = relireListe(List.of(new PageFicheVue(1, List.of(large))),
                List.of(EcritureFiche.SCRIPT), "t", List.of(), fichiers)) {
            XWPFTable tableau = docx.getTables().get(0);
            CTPositiveSize2D taille = etendue(tableau.getRow(0).getCell(0));
            assertEquals(2.0, (double) taille.getCx() / taille.getCy(), 0.01);
            // Carré de la hauteur de la rangée, moins les marges de la cellule (1 twip = 635 EMU).
            long cote = (tableau.getRow(0).getHeight() - 2 * 40 - 40) * 635L;
            assertTrue(taille.getCx() <= cote, "largeur " + taille.getCx() + " > " + cote);
            long colonne = new BigInteger(tableau.getCTTbl().getTblGrid().getGridColArray(0).getW().toString())
                    .longValue() * 635L;
            assertTrue(taille.getCx() < colonne, "largeur " + taille.getCx());
        }
    }

    @Test
    void dansLaListeUneFormeLongueReduitLaTaillePourTenirSurLaColonneDeTexte() throws IOException {
        List<EcritureFiche> script = List.of(EcritureFiche.SCRIPT);
        CarteFicheVue courte = new CarteFicheVue(UUID.randomUUID(), "arbre", null, null, CadreVideFiche.A_ILLUSTRER);
        CarteFicheVue longue = new CarteFicheVue(UUID.randomUUID(), "a".repeat(40), null, null,
                CadreVideFiche.A_ILLUSTRER);

        try (XWPFDocument court = relireListe(List.of(new PageFicheVue(1, List.of(courte))), script, "t", List.of(),
                Map.of());
                XWPFDocument avecLongue = relireListe(List.of(new PageFicheVue(1, List.of(courte, longue))), script, "t",
                        List.of(), Map.of());
                XWPFDocument tresLong = relireListe(List.of(new PageFicheVue(1, List.of(new CarteFicheVue(
                        UUID.randomUUID(), "a".repeat(400), null, null, CadreVideFiche.A_ILLUSTRER)))), script, "t",
                        List.of(), Map.of())) {
            double tailleCourte = taille(court, 0);
            double tailleLongue = taille(avecLongue, 0);
            assertEquals(20, tailleCourte);
            assertTrue(tailleLongue < tailleCourte, "taille " + tailleLongue);
            // Une seule taille pour la Fiche : celle de la ligne la plus large.
            assertEquals(tailleLongue, taille(avecLongue, 1));
            // 40 caractères à 0,6 em tiennent sur la colonne de texte, marges de cellule déduites.
            double colonne = (new BigInteger(avecLongue.getTables().get(0).getCTTbl().getTblGrid().getGridColArray(1)
                    .getW().toString()).doubleValue() - 2 * 40) / 20;
            assertTrue(40 * 0.6 * tailleLongue <= colonne, "largeur " + 40 * 0.6 * tailleLongue + " > " + colonne);
            assertEquals(12, taille(tresLong, 0));
        }
    }

    private static double taille(XWPFDocument docx, int rangee) {
        return docx.getTables().get(0).getRow(rangee).getCell(1).getParagraphs().get(0).getRuns().get(0)
                .getFontSizeAsDouble();
    }

    @Test
    void sansTexteLaListeGardeSesDeuxColonnesEtLaColonneDeDroiteResteVide() throws IOException {
        CarteFicheVue carte = new CarteFicheVue(UUID.randomUUID(), "arbre", null, null, CadreVideFiche.A_ILLUSTRER);

        try (XWPFDocument docx = relireListe(List.of(new PageFicheVue(1, List.of(carte))), List.of(), "", List.of(),
                Map.of())) {
            XWPFTableRow rangee = docx.getTables().get(0).getRow(0);
            assertEquals(2, rangee.getTableCells().size());
            assertEquals("", rangee.getCell(1).getText());
            assertTrue(rangee.getCell(0).getCTTc().getTcPr().isSetTcBorders());
        }
    }

    // --- Story 4.5, partie 3 : fiche d'activité ---

    @Test
    void lActiviteDonneParPageUnBandeauEncadreQuiPorteLaConsignePuisLaGrille() throws IOException {
        List<CarteFicheVue> quatre = List.of(aIllustrer("loup"), aIllustrer("four"), aIllustrer("ours"),
                aIllustrer("lapin"));
        List<PageFicheVue> pages = List.of(new PageFicheVue(1, quatre),
                new PageFicheVue(2, List.of(aIllustrer("chat"), aIllustrer("vache"))));

        try (XWPFDocument docx = relireActivite(pages, 4, List.of(EcritureFiche.SCRIPT), "Titre",
                List.of("Photos : Claire M."), "Colorie les fruits.")) {
            assertEquals("Titre", docx.getParagraphs().get(0).getText());
            assertEquals(4, docx.getTables().size());
            for (int page = 0; page < 2; page++) {
                XWPFTable bandeau = docx.getTables().get(2 * page);
                assertEquals(1, bandeau.getRows().size());
                assertEquals(1, bandeau.getRow(0).getTableCells().size());
                XWPFTableRow rangee = bandeau.getRow(0);
                assertEquals(TableRowHeightRule.AT_LEAST, rangee.getHeightRule());
                assertEquals(ExportWord.HAUTEUR_BANDEAU, rangee.getHeight());
                assertEquals(BigInteger.valueOf(ExportWord.LARGEUR_UTILE),
                        new BigInteger(bandeau.getCTTbl().getTblPr().getTblW().getW().toString()));
                XWPFTableCell cellule = rangee.getCell(0);
                assertTrue(borde(cellule));
                assertEquals("Colorie les fruits.", cellule.getText());
                assertEquals(STVerticalJc.TOP, cellule.getCTTc().getTcPr().getVAlign().getVal());
                XWPFParagraph consigne = cellule.getParagraphs().get(0);
                assertEquals(ParagraphAlignment.LEFT, consigne.getAlignment());
                assertEquals("Andika", consigne.getRuns().get(0).getFontFamily());
                assertEquals(16.0, consigne.getRuns().get(0).getFontSizeAsDouble());
            }
            assertEquals(4, docx.getTables().get(1).getRows().size());
            assertEquals("loup", docx.getTables().get(1).getRow(1).getCell(0).getText());
            assertEquals(2, docx.getTables().get(3).getRows().size());
            assertEquals("vache", docx.getTables().get(3).getRow(1).getCell(1).getText());
            assertEquals(1, docx.getParagraphs().stream().filter(XWPFParagraph::isPageBreak).count());
            // Le bandeau et sa grille sont séparés par un paragraphe : collés, Word fusionnerait les deux tableaux.
            List<IBodyElement> corps = docx.getBodyElements();
            for (int index = 1; index < corps.size(); index++) {
                assertFalse(corps.get(index) instanceof XWPFTable && corps.get(index - 1) instanceof XWPFTable,
                        "tableaux collés en " + index);
            }
            assertEquals("Photos : Claire M.", docx.getFooterList().get(0).getText().strip());
        }
    }

    @Test
    void sansConsigneLeBandeauResteEncadreEtVide() throws IOException {
        List<PageFicheVue> pages = List.of(new PageFicheVue(1, List.of(aIllustrer("loup"))));

        try (XWPFDocument docx = relireActivite(pages, 4, List.of(EcritureFiche.SCRIPT), "", List.of(), "")) {
            XWPFTableCell cellule = docx.getTables().get(0).getRow(0).getCell(0);
            assertTrue(borde(cellule));
            assertEquals("", cellule.getText());
            assertEquals(ExportWord.HAUTEUR_BANDEAU, docx.getTables().get(0).getRow(0).getHeight());
            assertEquals(2, docx.getTables().size());
        }
    }

    @Test
    void avecUneConsigneDeDeuxCentsCaracteresHuitCartesEtUnTitreLongChaquePageResteUnePage() throws IOException {
        String titre = "Un titre très long ".repeat(11).substring(0, 200);
        List<String> consignes = List.of(
                "Découpe les images et colle-les sous le bon mot. ".repeat(5).substring(0, 200),
                "DÉCOUPE LES IMAGES ET COLLE-LES SOUS LE BON MOT. ".repeat(5).substring(0, 200),
                "W".repeat(200));
        List<CarteFicheVue> huit = new ArrayList<>();
        for (int numero = 1; numero <= 8; numero++) {
            huit.add(aIllustrer("mot" + numero));
        }
        List<PageFicheVue> pages = List.of(new PageFicheVue(1, huit), new PageFicheVue(2, huit));
        List<String> credits = List.of("Photos : Claire M.", "Pictogrammes : Sergio Palao.");
        double largeurCellule = (ExportWord.LARGEUR_UTILE - 4 * ExportWord.ESPACEMENT_CELLULES
                - 2 * ExportWord.MARGE_CELLULE) / 20.0;

        for (String consigne : consignes) {
            for (List<EcritureFiche> ecritures : List.of(List.of(EcritureFiche.SCRIPT), List.of(
                    EcritureFiche.CAPITALES, EcritureFiche.SCRIPT, EcritureFiche.CURSIVE, EcritureFiche.ARIAL))) {
                try (XWPFDocument docx = relireActivite(pages, 8, ecritures, titre, credits, consigne)) {
                    assertEquals(4, docx.getTables().size());
                    XWPFTable bandeau = docx.getTables().get(0);
                    XWPFTable grille = docx.getTables().get(1);
                    // La consigne tient dans la rangée du bandeau, même en glyphes larges (0,9 em par caractère) :
                    // Word n'a pas à l'agrandir.
                    int lignesConsigne = (int) Math.ceil(200 * 0.9 * ExportWord.TAILLE_CONSIGNE / largeurCellule);
                    double texteConsigne = lignesConsigne * ExportWord.TAILLE_CONSIGNE * ExportWord.INTERLIGNE * 20
                            + 2 * ExportWord.MARGE_CELLULE;
                    assertTrue(texteConsigne <= bandeau.getRow(0).getHeight(),
                            "consigne sur " + lignesConsigne + " lignes, rangée " + bandeau.getRow(0).getHeight());
                    // Titre et pied tels que l'export les réserve ; bandeau, séparateur et grille tels qu'écrits.
                    int hauteurBandeau = bandeau.getRow(0).getHeight() + 2 * 2 * ExportWord.ESPACEMENT_CELLULES
                            + ExportWord.HAUTEUR_SEPARATEUR + ExportWord.ESPACE_SOUS_BANDEAU;
                    int hauteurGrille = grille.getRows().stream().mapToInt(XWPFTableRow::getHeight).sum()
                            + (grille.getRows().size() + 1) * 2 * ExportWord.ESPACEMENT_CELLULES;
                    int total = ExportWord.reserveTitre(titre) + hauteurBandeau + hauteurGrille;
                    assertTrue(total <= ExportWord.HAUTEUR_UTILE - ExportWord.reservePied(credits),
                            "page de " + total + " twips, " + ecritures + ", " + consigne);
                    // Les lignes d'Écriture tiennent dans leur rangée, et les Images gardent une taille utile.
                    double taille = grille.getRow(1).getCell(0).getParagraphs().get(0).getRuns().get(0)
                            .getFontSizeAsDouble();
                    assertTrue(taille >= ExportWord.TAILLE_LIGNE_MIN && taille <= ExportWord.TAILLE_LIGNE,
                            "taille " + taille);
                    assertTrue(ecritures.size() * taille * ExportWord.INTERLIGNE * 20 < grille.getRow(1).getHeight());
                    assertTrue(grille.getRow(0).getHeight() >= 400, "image " + grille.getRow(0).getHeight());
                }
            }
        }
    }

    @Test
    void lesCartesGardentDesLignesDeVingtPointsMemeSurUnePageChargee() throws IOException {
        String titre = "Un titre très long ".repeat(11).substring(0, 200);
        List<CarteFicheVue> huit = new ArrayList<>();
        for (int numero = 1; numero <= 8; numero++) {
            huit.add(aIllustrer("mot" + numero));
        }
        List<EcritureFiche> quatre = List.of(EcritureFiche.CAPITALES, EcritureFiche.SCRIPT, EcritureFiche.CURSIVE,
                EcritureFiche.ARIAL);

        try (XWPFDocument docx = relire(List.of(new PageFicheVue(1, huit)), 8, quatre, titre,
                List.of("Photos : Claire M.", "Pictogrammes : Sergio Palao."))) {
            XWPFTable grille = docx.getTables().get(0);
            for (int rangee = 1; rangee < grille.getRows().size(); rangee += 2) {
                for (XWPFTableCell cellule : grille.getRow(rangee).getTableCells()) {
                    for (XWPFParagraph paragraphe : cellule.getParagraphs()) {
                        assertEquals(ExportWord.TAILLE_LIGNE, paragraphe.getRuns().get(0).getFontSizeAsDouble(),
                                "rangée " + rangee);
                    }
                }
            }
        }
    }

    @Test
    void lActiviteReduitLaGrilleDesCartesDeLaHauteurDuBandeau() throws IOException {
        List<CarteFicheVue> huit = new ArrayList<>();
        for (int numero = 1; numero <= 8; numero++) {
            huit.add(aIllustrer("mot" + numero));
        }
        List<PageFicheVue> pages = List.of(new PageFicheVue(1, huit));

        try (XWPFDocument cartes = relire(pages, 8, List.of(EcritureFiche.SCRIPT), "t", List.of());
                XWPFDocument activite = relireActivite(pages, 8, List.of(EcritureFiche.SCRIPT), "t", List.of(),
                        "Colorie.")) {
            int imageCartes = cartes.getTables().get(0).getRow(0).getHeight();
            int imageActivite = activite.getTables().get(1).getRow(0).getHeight();
            assertTrue(imageActivite < imageCartes, imageActivite + " < " + imageCartes);
            assertEquals(cartes.getTables().get(0).getRows().size(), activite.getTables().get(1).getRows().size());
        }
    }

    @Test
    void laConsigneEstIgnoreeParLesCartesEtLaListe() throws IOException {
        List<PageFicheVue> pages = List.of(new PageFicheVue(1, List.of(aIllustrer("loup"), aIllustrer("four"))));

        for (ModeleFiche modele : List.of(ModeleFiche.CARTES, ModeleFiche.LISTE)) {
            try (XWPFDocument sans = new XWPFDocument(new ByteArrayInputStream(ExportWord.generer(
                    new ExportWord.Contenu("t", modele, pages, 2, List.of(EcritureFiche.SCRIPT), false, Map.of(),
                            List.of(), ""))));
                    XWPFDocument avec = new XWPFDocument(new ByteArrayInputStream(ExportWord.generer(
                            new ExportWord.Contenu("t", modele, pages, 2, List.of(EcritureFiche.SCRIPT), false,
                                    Map.of(), List.of(), "Colorie."))))) {
                assertEquals(sans.getDocument().getBody().xmlText(), avec.getDocument().getBody().xmlText());
                assertFalse(avec.getDocument().getBody().xmlText().contains("Colorie"));
            }
        }
    }

    // --- Story 4.5, partie 5 : planche de catégorisation ---

    @Test
    void laPlancheDonneParPageUnTableauDeRangeesMotPuisQuatreImagesSansTexte() throws IOException {
        CarteFicheVue loup = carteDePlanche("loup", 4);
        CarteFicheVue four = carteDePlanche("four", 2);
        CarteFicheVue ours = carteDePlanche("ours", 1);
        CarteFicheVue lapin = new CarteFicheVue(UUID.randomUUID(), "lapin", null, null, CadreVideFiche.A_ILLUSTRER);
        CarteFicheVue chat = new CarteFicheVue(UUID.randomUUID(), "chat", null, null, CadreVideFiche.IMAGE_SUPPRIMEE);
        CarteFicheVue vache = carteDePlanche("vache", 3);
        Map<UUID, FichierImageVue> fichiers = fichiersDe(List.of(loup, four, ours, vache));
        List<PageFicheVue> pages = List.of(new PageFicheVue(1, List.of(loup, four, ours, lapin)),
                new PageFicheVue(2, List.of(chat, vache)));

        try (XWPFDocument docx = relirePlanche(pages, List.of(EcritureFiche.SCRIPT, EcritureFiche.CURSIVE), "Titre",
                List.of("Photos : Claire M.", "Pictogrammes : Sergio Palao."), fichiers)) {
            assertEquals("Titre", docx.getParagraphs().get(0).getText());
            assertEquals(2, docx.getTables().size());
            XWPFTable premier = docx.getTables().get(0);
            assertEquals(4, premier.getRows().size());
            assertEquals(2, docx.getTables().get(1).getRows().size());
            assertTrue(premier.getRows().stream().allMatch(rangee -> rangee.getTableCells().size() == 5));
            // Colonne du Mot : 25 % de la largeur des cellules ; 4 colonnes d'Image de même largeur.
            var grille = premier.getCTTbl().getTblGrid();
            double mot = new BigInteger(grille.getGridColArray(0).getW().toString()).doubleValue();
            double total = mot;
            for (int colonne = 1; colonne < 5; colonne++) {
                assertEquals(grille.getGridColArray(1).getW().toString(), grille.getGridColArray(colonne).getW()
                        .toString());
                total += new BigInteger(grille.getGridColArray(colonne).getW().toString()).doubleValue();
            }
            assertEquals(0.25, mot / total, 0.01);
            XWPFTableCell ecritures = premier.getRow(0).getCell(0);
            assertEquals(List.of("loup", "loup"), ecritures.getParagraphs().stream().map(XWPFParagraph::getText)
                    .toList());
            assertTrue(ecritures.getParagraphs().stream()
                    .allMatch(paragraphe -> paragraphe.getAlignment() == ParagraphAlignment.LEFT));
            // Rangée complète : 4 Images, aucun texte sous elles.
            for (int colonne = 1; colonne < 5; colonne++) {
                XWPFTableCell cellule = premier.getRow(0).getCell(colonne);
                assertEquals("", cellule.getText());
                assertEquals(1, dessins(cellule), "colonne " + colonne);
                assertEquals(1, cellule.getParagraphs().size());
            }
            // Rangée de 2 Images : les cellules suivantes restent vides, sans cadre.
            assertEquals(1, dessins(premier.getRow(1).getCell(2)));
            assertEquals(0, dessins(premier.getRow(1).getCell(3)));
            assertFalse(borde(premier.getRow(1).getCell(3)));
            // Rangée sans Image : le cadre vide habituel dans la première cellule d'Image.
            XWPFTableCell aIllustrer = premier.getRow(3).getCell(1);
            assertTrue(borde(aIllustrer));
            assertEquals("", aIllustrer.getText());
            assertFalse(borde(premier.getRow(3).getCell(2)));
            XWPFTableCell supprimee = docx.getTables().get(1).getRow(0).getCell(1);
            assertTrue(borde(supprimee));
            assertEquals("image supprimée", supprimee.getText());
            assertEquals("Photos : Claire M.\nPictogrammes : Sergio Palao.",
                    docx.getFooterList().get(0).getText().strip());
        }
    }

    @Test
    void chaquePageDePlancheResteUnePageAvecQuatreRangeesDeQuatreImages() throws IOException {
        String titre = "Un titre très long ".repeat(11).substring(0, 200);
        List<CarteFicheVue> quatre = new ArrayList<>();
        for (int numero = 1; numero <= 4; numero++) {
            quatre.add(carteDePlanche("mot" + numero, 4));
        }
        Map<UUID, FichierImageVue> fichiers = fichiersDe(quatre);
        List<PageFicheVue> pages = List.of(new PageFicheVue(1, quatre), new PageFicheVue(2, quatre));
        List<String> credits = List.of("Photos : Claire M.", "Pictogrammes : Sergio Palao.");
        List<EcritureFiche> ecritures = List.of(EcritureFiche.CAPITALES, EcritureFiche.SCRIPT, EcritureFiche.CURSIVE,
                EcritureFiche.ARIAL);

        try (XWPFDocument docx = relirePlanche(pages, ecritures, titre, credits, fichiers)) {
            assertEquals(2, docx.getTables().size());
            XWPFTable tableau = docx.getTables().get(0);
            int hauteurTableau = tableau.getRows().stream().mapToInt(XWPFTableRow::getHeight).sum()
                    + (tableau.getRows().size() + 1) * 2 * ExportWord.ESPACEMENT_CELLULES;
            int total = ExportWord.reserveTitre(titre) + hauteurTableau;
            assertTrue(total <= ExportWord.HAUTEUR_UTILE - ExportWord.reservePied(credits), "page de " + total);
            for (XWPFTableRow rangee : tableau.getRows()) {
                // Les lignes d'Écriture tiennent dans la rangée, à une seule taille.
                List<Double> tailles = rangee.getCell(0).getParagraphs().stream()
                        .map(paragraphe -> paragraphe.getRuns().get(0).getFontSizeAsDouble()).toList();
                assertEquals(1, tailles.stream().distinct().count());
                double taille = tailles.get(0);
                assertTrue(taille >= ExportWord.TAILLE_LIGNE_MIN && taille <= ExportWord.TAILLE_LIGNE);
                assertTrue(4 * taille * ExportWord.INTERLIGNE * 20 < rangee.getHeight(), "lignes " + taille);
                // Chaque Image tient dans sa rangée et dans sa colonne (1 twip = 635 EMU).
                long colonne = new BigInteger(tableau.getCTTbl().getTblGrid().getGridColArray(1).getW().toString())
                        .longValue() * 635L;
                for (int index = 1; index < 5; index++) {
                    CTPositiveSize2D etendue = etendue(rangee.getCell(index));
                    assertTrue(etendue.getCy() < rangee.getHeight() * 635L, "hauteur " + etendue.getCy());
                    assertTrue(etendue.getCx() < colonne, "largeur " + etendue.getCx());
                    assertEquals(etendue.getCx(), etendue.getCy());
                }
            }
        }
    }

    @Test
    void sansImageLieeLaRangeeDePlancheMontreSesAutresImagesSansCadreVide() throws IOException {
        CarteFicheVue four = new CarteFicheVue(UUID.randomUUID(), "four", null, null, CadreVideFiche.A_ILLUSTRER,
                List.of(imageDeTest(), imageDeTest()));

        try (XWPFDocument docx = relirePlanche(List.of(new PageFicheVue(1, List.of(four))),
                List.of(EcritureFiche.SCRIPT), "t", List.of(), fichiersDe(List.of(four)))) {
            XWPFTableRow rangee = docx.getTables().get(0).getRow(0);
            assertEquals(1, dessins(rangee.getCell(1)));
            assertEquals(1, dessins(rangee.getCell(2)));
            assertEquals(0, dessins(rangee.getCell(3)));
            for (int colonne = 1; colonne < 5; colonne++) {
                assertFalse(borde(rangee.getCell(colonne)), "colonne " + colonne);
                assertEquals("", rangee.getCell(colonne).getText());
            }
        }
    }

    @Test
    void sansTexteLaPlancheGardeSesCinqColonnesEtLaColonneDuMotResteVide() throws IOException {
        CarteFicheVue loup = carteDePlanche("loup", 3);

        try (XWPFDocument docx = relirePlanche(List.of(new PageFicheVue(1, List.of(loup))), List.of(), "",
                List.of(), fichiersDe(List.of(loup)))) {
            XWPFTableRow rangee = docx.getTables().get(0).getRow(0);
            assertEquals(5, rangee.getTableCells().size());
            assertEquals("", rangee.getCell(0).getText());
            assertEquals(STVerticalJc.CENTER, rangee.getCell(0).getCTTc().getTcPr().getVAlign().getVal());
            assertEquals(3, dessins(rangee.getCell(1)) + dessins(rangee.getCell(2)) + dessins(rangee.getCell(3)));
            assertEquals("", docx.getTables().get(0).getText().strip());
        }
    }

    private static XWPFDocument relirePlanche(List<PageFicheVue> pages, List<EcritureFiche> ecritures, String titre,
            List<String> credits, Map<UUID, FichierImageVue> fichiers) throws IOException {
        byte[] octets = ExportWord.generer(new ExportWord.Contenu(titre, ModeleFiche.PLANCHE, pages, 8, ecritures,
                false, fichiers, credits, ""));
        return new XWPFDocument(new ByteArrayInputStream(octets));
    }

    /** Carte de planche de {@code nombre} Images (1 à 4) : la liée puis les autres. */
    static CarteFicheVue carteDePlanche(String forme, int nombre) {
        List<ImageVue> autres = new ArrayList<>();
        for (int index = 1; index < nombre; index++) {
            autres.add(imageDeTest());
        }
        return new CarteFicheVue(UUID.randomUUID(), forme, null, imageDeTest(), null, autres);
    }

    static Map<UUID, FichierImageVue> fichiersDe(List<CarteFicheVue> cartes) {
        Map<UUID, FichierImageVue> fichiers = new HashMap<>();
        cartes.forEach(carte -> carte.imagesRangee().forEach(image -> fichiers.put(image.id(),
                new FichierImageVue(FichiersDeTest.jpeg(800, 800), "image/jpeg", 1))));
        return fichiers;
    }

    private static ImageVue imageDeTest() {
        return new ImageVue(UUID.randomUUID(), UUID.randomUUID(), EtatImage.VERSEE, null, true,
                TypeImage.IMAGE_LIBRE, false, null);
    }

    private static long dessins(XWPFTableCell cellule) {
        return cellule.getParagraphs().stream().flatMap(paragraphe -> paragraphe.getRuns().stream())
                .filter(run -> run.getCTR().sizeOfDrawingArray() > 0).count();
    }

    private static XWPFDocument relireActivite(List<PageFicheVue> pages, int cartesParPage,
            List<EcritureFiche> ecritures, String titre, List<String> credits, String consigne) throws IOException {
        byte[] octets = ExportWord.generer(new ExportWord.Contenu(titre, ModeleFiche.ACTIVITE, pages, cartesParPage,
                ecritures, false, Map.of(), credits, consigne));
        return new XWPFDocument(new ByteArrayInputStream(octets));
    }

    private static CarteFicheVue aIllustrer(String forme) {
        return new CarteFicheVue(UUID.randomUUID(), forme, null, null, CadreVideFiche.A_ILLUSTRER);
    }

    private static boolean borde(XWPFTableCell cellule) {
        var proprietes = cellule.getCTTc().getTcPr();
        return proprietes != null && proprietes.isSetTcBorders() && proprietes.getTcBorders().isSetTop()
                && proprietes.getTcBorders().isSetBottom() && proprietes.getTcBorders().isSetLeft()
                && proprietes.getTcBorders().isSetRight();
    }

    private static XWPFDocument relireListe(List<PageFicheVue> pages, List<EcritureFiche> ecritures, String titre,
            List<String> credits, Map<UUID, FichierImageVue> fichiers) throws IOException {
        byte[] octets = ExportWord.generer(new ExportWord.Contenu(titre, ModeleFiche.LISTE, pages, 4, ecritures, false,
                fichiers, credits, ""));
        return new XWPFDocument(new ByteArrayInputStream(octets));
    }

    private static CarteFicheVue carteIllustree(String forme) {
        ImageVue image = new ImageVue(UUID.randomUUID(), UUID.randomUUID(), EtatImage.PRIVEE, null, true,
                TypeImage.IMAGE_LIBRE, false, null);
        return new CarteFicheVue(UUID.randomUUID(), forme, null, image, null);
    }

    private static CTPositiveSize2D etendue(XWPFTableCell cellule) {
        return cellule.getParagraphs().get(0).getRuns().stream()
                .filter(run -> run.getCTR().sizeOfDrawingArray() > 0)
                .findFirst().orElseThrow()
                .getCTR().getDrawingArray(0).getInlineArray(0).getExtent();
    }

    private static XWPFDocument relire(List<PageFicheVue> pages, int cartesParPage, List<EcritureFiche> ecritures,
            String titre, List<String> credits) throws IOException {
        return relire(pages, cartesParPage, ecritures, titre, credits, Map.of());
    }

    private static XWPFDocument relire(List<PageFicheVue> pages, int cartesParPage, List<EcritureFiche> ecritures,
            String titre, List<String> credits, Map<UUID, FichierImageVue> fichiers) throws IOException {
        byte[] octets = ExportWord.generer(new ExportWord.Contenu(titre, ModeleFiche.CARTES, pages, cartesParPage,
                ecritures, false, fichiers, credits, ""));
        return new XWPFDocument(new ByteArrayInputStream(octets));
    }
}
