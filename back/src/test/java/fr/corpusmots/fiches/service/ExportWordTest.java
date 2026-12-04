package fr.corpusmots.fiches.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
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
import java.util.List;
import java.util.Map;
import java.util.UUID;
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

/** Export Word sans base (stories 4.3 et 4.5) : cadre vide légendé, mise en page A4, masquage des polices, liste. */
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

    private static XWPFDocument relireListe(List<PageFicheVue> pages, List<EcritureFiche> ecritures, String titre,
            List<String> credits, Map<UUID, FichierImageVue> fichiers) throws IOException {
        byte[] octets = ExportWord.generer(new ExportWord.Contenu(titre, ModeleFiche.LISTE, pages, 4, ecritures, false,
                fichiers, credits));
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
                ecritures, false, fichiers, credits));
        return new XWPFDocument(new ByteArrayInputStream(octets));
    }
}
