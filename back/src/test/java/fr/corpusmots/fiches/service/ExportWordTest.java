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
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.junit.jupiter.api.Test;
import org.openxmlformats.schemas.drawingml.x2006.main.CTPositiveSize2D;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTPageSz;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTSectPr;

/** Export Word sans base (story 4.3) : cadre vide légendé, mise en page A4, masquage des polices. */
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
            assertEquals("loup", docx.getTables().get(0).getRow(1).getCell(0).getText());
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
        byte[] octets = ExportWord.generer(new ExportWord.Contenu(titre, pages, cartesParPage, ecritures, false,
                fichiers, credits));
        return new XWPFDocument(new ByteArrayInputStream(octets));
    }
}
