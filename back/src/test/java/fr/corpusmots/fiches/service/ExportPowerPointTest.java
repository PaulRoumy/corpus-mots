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
import java.awt.Dimension;
import java.awt.geom.Rectangle2D;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import org.apache.poi.common.usermodel.fonts.FontHeader;
import org.apache.poi.sl.usermodel.TextShape.TextAutofit;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFAutoShape;
import org.apache.poi.xslf.usermodel.XSLFFontData;
import org.apache.poi.xslf.usermodel.XSLFFontInfo;
import org.apache.poi.xslf.usermodel.XSLFPictureShape;
import org.apache.poi.xslf.usermodel.XSLFShape;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.apache.poi.xslf.usermodel.XSLFTextBox;
import org.apache.poi.xslf.usermodel.XSLFTextParagraph;
import org.apache.poi.xslf.usermodel.XSLFTextRun;
import org.apache.poi.xslf.usermodel.XSLFTextShape;
import org.junit.jupiter.api.Test;

/** Export PowerPoint sans base (stories 4.4 et 4.5) : diapositives 16:9, cadre vide légendé, Images, polices EOT intégrées. */
class ExportPowerPointTest {

    @Test
    void lesDiapositivesSont16Sur9AvecTitreCartesEtCredits() throws IOException {
        List<PageFicheVue> pages = List.of(new PageFicheVue(1, List.of(aIllustrer("loup"), aIllustrer("four"))),
                new PageFicheVue(2, List.of(aIllustrer("ours"))));

        try (XMLSlideShow pptx = relire(pages, List.of(EcritureFiche.SCRIPT), "Le loup", List.of("Photos : Claire M."),
                Map.of())) {
            assertEquals(new Dimension(960, 540), pptx.getPageSize());
            assertEquals(5, pptx.getSlides().size());
            assertEquals(List.of("Le loup"), textes(pptx.getSlides().get(0)));
            assertEquals(TextAutofit.NORMAL, ((XSLFTextBox) pptx.getSlides().get(0).getShapes().get(0))
                    .getTextAutofit());
            assertEquals(List.of("loup"), textes(pptx.getSlides().get(1)));
            assertEquals(List.of("ours"), textes(pptx.getSlides().get(3)));
            assertEquals(List.of("Crédits", "Photos : Claire M."), textes(pptx.getSlides().get(4)));
            assertEquals(List.of("Andika"), polices(pptx.getSlides().get(0)));
        }
    }

    @Test
    void sansTitreNiCreditsLaDiapositiveDeCreditsResteAvecAucuneMention() throws IOException {
        try (XMLSlideShow pptx = relire(List.of(), List.of(EcritureFiche.SCRIPT), "", List.of(), Map.of())) {
            assertEquals(1, pptx.getSlides().size());
            assertEquals(List.of("Crédits", "Aucune mention."), textes(pptx.getSlides().get(0)));
        }
    }

    @Test
    void uneZoneDeTexteParEcritureDansSaPoliceEtAuTexteDeLApercu() throws IOException {
        CarteFicheVue arbre = new CarteFicheVue(UUID.randomUUID(), "arbre", "l'", null, CadreVideFiche.A_ILLUSTRER);
        List<EcritureFiche> ecritures = List.of(EcritureFiche.CAPITALES, EcritureFiche.SCRIPT, EcritureFiche.CURSIVE,
                EcritureFiche.ARIAL);

        try (XMLSlideShow pptx = relire(List.of(new PageFicheVue(1, List.of(arbre))), ecritures, "", List.of(),
                Map.of(), true)) {
            XSLFSlide carte = pptx.getSlides().get(0);
            assertEquals(4, zonesDeTexte(carte));
            assertEquals(List.of("L'ARBRE", "l'arbre", "l'arbre", "l'arbre"), textes(carte));
            assertEquals(List.of("Andika", "Andika", "Playwrite FR Moderne", "Arial"), polices(carte));
            // Quatre lignes tiennent dans 30 % de la hauteur, à la même taille.
            assertEquals(List.of(33.0, 33.0, 33.0, 33.0), tailles(carte));
        }
    }

    @Test
    void sansTexteLaCarteNAQueSonImage() throws IOException {
        try (XMLSlideShow pptx = relire(List.of(new PageFicheVue(1, List.of(aIllustrer("loup")))), List.of(), "",
                List.of(), Map.of())) {
            XSLFSlide carte = pptx.getSlides().get(0);
            assertEquals(0, zonesDeTexte(carte));
            assertEquals(1, cadres(carte).size());
        }
    }

    @Test
    void uneImageSupprimeeDonneUnCadreBordeLegendeEtUnMotAIllustrerUnCadreVide() throws IOException {
        CarteFicheVue supprimee = new CarteFicheVue(UUID.randomUUID(), "loup", "le", null,
                CadreVideFiche.IMAGE_SUPPRIMEE);

        try (XMLSlideShow pptx = relire(List.of(new PageFicheVue(1, List.of(supprimee, aIllustrer("four")))),
                List.of(EcritureFiche.SCRIPT), "", List.of(), Map.of())) {
            XSLFAutoShape legende = cadres(pptx.getSlides().get(0)).get(0);
            assertEquals("image supprimée", legende.getText());
            assertEquals(24.0, legende.getTextParagraphs().get(0).getTextRuns().get(0).getFontSize());
            assertTrue(legende.getLineColor() != null);
            XSLFAutoShape vide = cadres(pptx.getSlides().get(1)).get(0);
            assertEquals("", vide.getText());
            assertTrue(vide.getLineColor() != null);
            assertEquals(List.of("loup"), textes(pptx.getSlides().get(0)));
        }
    }

    @Test
    void uneImageEstReduiteProportionsGardeesSansJamaisEtreAgrandie() throws IOException {
        CarteFicheVue petite = illustree("loup");
        CarteFicheVue grande = illustree("ours");
        Map<UUID, FichierImageVue> fichiers = Map.of(
                petite.image().id(), new FichierImageVue(FichiersDeTest.png(30, 60), "image/png", 1),
                grande.image().id(), new FichierImageVue(FichiersDeTest.jpeg(3200, 1600), "image/jpeg", 1));

        try (XMLSlideShow pptx = relire(List.of(new PageFicheVue(1, List.of(petite, grande))),
                List.of(EcritureFiche.SCRIPT), "", List.of(), fichiers)) {
            Rectangle2D taillePetite = image(pptx.getSlides().get(0)).getAnchor();
            Rectangle2D tailleGrande = image(pptx.getSlides().get(1)).getAnchor();
            // Taille native à 96 ppp : un pixel vaut 0,75 point.
            assertEquals(22.5, taillePetite.getWidth(), 0.01);
            assertEquals(45, taillePetite.getHeight(), 0.01);
            assertEquals(480, taillePetite.getCenterX(), 0.01);
            assertEquals(2.0, tailleGrande.getWidth() / tailleGrande.getHeight(), 0.01);
            assertTrue(tailleGrande.getMinX() >= 17 && tailleGrande.getMaxX() <= 943, "largeur " + tailleGrande);
            Rectangle2D texte = pptx.getSlides().get(1).getShapes().stream().filter(XSLFTextBox.class::isInstance)
                    .findFirst().orElseThrow().getAnchor();
            assertTrue(tailleGrande.getMaxY() < texte.getMinY(), "hauteur " + tailleGrande);
            assertTrue(texte.getHeight() <= 540 * 0.3);
            assertEquals(2, pptx.getPictureData().size());
        }
    }

    @Test
    void uneImageNiPngNiJpegDevientUnCadreVideSansLegende() throws IOException {
        CarteFicheVue carte = illustree("loup");
        Map<UUID, FichierImageVue> fichiers = Map.of(carte.image().id(),
                new FichierImageVue(FichiersDeTest.gif(20, 20), "image/gif", 1));

        try (XMLSlideShow pptx = relire(List.of(new PageFicheVue(1, List.of(carte))), List.of(EcritureFiche.SCRIPT),
                "", List.of(), fichiers)) {
            XSLFSlide diapositive = pptx.getSlides().get(0);
            assertEquals("", cadres(diapositive).get(0).getText());
            assertTrue(diapositive.getShapes().stream().noneMatch(XSLFPictureShape.class::isInstance));
        }
    }

    @Test
    void andikaEtPlaywriteSontIntegreesEnEotEtArialJamais() throws IOException {
        CarteFicheVue carte = aIllustrer("loup");

        try (XMLSlideShow pptx = relire(List.of(new PageFicheVue(1, List.of(carte))),
                List.of(EcritureFiche.CURSIVE, EcritureFiche.ARIAL), "", List.of(), Map.of())) {
            List<XSLFFontInfo> polices = XSLFFontInfo.getFonts(pptx);
            assertEquals(List.of("Andika", "Playwrite FR Moderne"),
                    polices.stream().map(XSLFFontInfo::getTypeface).toList());
            assertTrue(pptx.getCTPresentation().getEmbedTrueTypeFonts());
            assertFalse(pptx.getCTPresentation().isSetSaveSubsetFonts()
                    && pptx.getCTPresentation().getSaveSubsetFonts());
            byte[] donnees;
            try (InputStream entree = ((XSLFFontData) polices.get(0).getFacets().get(0).getFontData())
                    .getInputStream()) {
                donnees = entree.readAllBytes();
            }
            byte[] ttf = MiseEnFormeFiche.ANDIKA.octets();
            assertArrayEquals(ttf, Arrays.copyOfRange(donnees, donnees.length - ttf.length, donnees.length));
        }
        try (XMLSlideShow pptx = relire(List.of(new PageFicheVue(1, List.of(carte))),
                List.of(EcritureFiche.SCRIPT, EcritureFiche.ARIAL), "", List.of(), Map.of())) {
            assertEquals(List.of("Andika"), XSLFFontInfo.getFonts(pptx).stream().map(XSLFFontInfo::getTypeface)
                    .toList());
        }
    }

    @Test
    void lEnTeteEotDecritLaPoliceEtSaTailleTotale() {
        byte[] ttf = MiseEnFormeFiche.PLAYWRITE.octets();

        byte[] eot = ExportPowerPoint.eot(ttf);

        FontHeader entete = new FontHeader();
        entete.init(eot, 0, eot.length);
        assertEquals("Playwrite FR Moderne", entete.getFamilyName());
        assertEquals("Regular", entete.getStyleName());
        assertEquals(400, entete.getWeight());
        assertFalse(entete.isItalic());
        assertEquals(0, entete.getFlags());
        assertEquals(eot.length, entier(eot, 0));
        assertEquals(ttf.length, entier(eot, 4));
        assertEquals(0x00020002, entier(eot, 8));
        assertEquals(0, eot[26]);

        byte[] andika = ExportPowerPoint.eot(MiseEnFormeFiche.ANDIKA.octets());
        FontHeader enteteAndika = new FontHeader();
        enteteAndika.init(andika, 0, andika.length);
        assertEquals("Andika", enteteAndika.getFamilyName());
        assertEquals("Regular", enteteAndika.getStyleName());
        assertEquals("Andika", enteteAndika.getFullName());
        assertEquals(400, enteteAndika.getWeight());
        assertEquals(andika.length, entier(andika, 0));
        assertEquals(MiseEnFormeFiche.ANDIKA.octets().length, entier(andika, 4));
        assertEquals(0, andika[26]);
    }

    @Test
    void uneLigneLongueReduitLaTailleSousLaLimiteDeHauteur() {
        // Une Écriture : la hauteur permettrait 60 pt ; 30 caractères en script à 0,6 em tiennent sur 926 pt à 51 pt.
        double taille = ExportPowerPoint.tailleLigne(List.of(aIllustrer("a".repeat(30))),
                contenu(List.of(EcritureFiche.SCRIPT)));
        assertEquals(51, taille);
    }

    @Test
    void uneLigneTresLongueNeDescendPasSousDouzePoints() {
        double taille = ExportPowerPoint.tailleLigne(List.of(aIllustrer("a".repeat(400))),
                contenu(List.of(EcritureFiche.SCRIPT)));
        assertEquals(12, taille);
    }

    @Test
    void lesCapitalesEtLaCursiveSontEstimeesPlusLarges() {
        List<CarteFicheVue> cartes = List.of(aIllustrer("a".repeat(30)));
        double script = ExportPowerPoint.tailleLigne(cartes, contenu(List.of(EcritureFiche.SCRIPT)));
        double capitales = ExportPowerPoint.tailleLigne(cartes, contenu(List.of(EcritureFiche.CAPITALES)));
        double cursive = ExportPowerPoint.tailleLigne(cartes, contenu(List.of(EcritureFiche.CURSIVE)));
        double ensemble = ExportPowerPoint.tailleLigne(cartes,
                contenu(List.of(EcritureFiche.SCRIPT, EcritureFiche.CURSIVE)));
        assertTrue(capitales < script, capitales + " < " + script);
        assertTrue(cursive < script, cursive + " < " + script);
        // Une seule taille pour la Fiche : celle de la ligne estimée la plus large.
        assertEquals(cursive, ensemble);
    }

    private static ExportPowerPoint.Contenu contenu(List<EcritureFiche> ecritures) {
        return new ExportPowerPoint.Contenu("", ModeleFiche.CARTES, List.of(), ecritures, false, Map.of(), List.of());
    }

    @Test
    void lesCaracteresDeControleSontRetiresDesTextes() throws IOException {
        CarteFicheVue carte = new CarteFicheVue(UUID.randomUUID(), "lo" + (char) 0x01 + "up", null, null,
                CadreVideFiche.A_ILLUSTRER);

        try (XMLSlideShow pptx = relire(List.of(new PageFicheVue(1, List.of(carte))), List.of(EcritureFiche.SCRIPT),
                "Ti\ntre" + (char) 0x0B, List.of("Cré" + (char) 0x1F + "dits"), Map.of())) {
            assertEquals(List.of("Ti tre"), textes(pptx.getSlides().get(0)));
            assertEquals(List.of("loup"), textes(pptx.getSlides().get(1)));
            assertEquals(List.of("Crédits", "Crédits"), textes(pptx.getSlides().get(2)));
        }
    }

    @Test
    void lesMentionsSontReduitesSiEllesDebordent() {
        assertEquals(18, ExportPowerPoint.tailleCredits(List.of("Photos : Claire M."), 450));
        double reduite = ExportPowerPoint.tailleCredits(Collections.nCopies(40, "x".repeat(150)), 450);
        assertTrue(reduite < 18, "taille " + reduite);
    }

    // --- Story 4.5, partie 1 : liste illustrée ---

    @Test
    void laListeDonneUneDiapositiveParPageEntreLeTitreEtLesCredits() throws IOException {
        List<CarteFicheVue> huit = IntStream.rangeClosed(1, 8).mapToObj(numero -> aIllustrer("mot" + numero)).toList();
        List<PageFicheVue> pages = List.of(new PageFicheVue(1, huit),
                new PageFicheVue(2, List.of(aIllustrer("loup"), aIllustrer("four"))));

        try (XMLSlideShow pptx = relireListe(pages, List.of(EcritureFiche.SCRIPT, EcritureFiche.CURSIVE), "Le loup",
                List.of("Photos : Claire M."), Map.of())) {
            assertEquals(new Dimension(960, 540), pptx.getPageSize());
            assertEquals(4, pptx.getSlides().size());
            assertEquals(List.of("Le loup"), textes(pptx.getSlides().get(0)));
            XSLFSlide premiere = pptx.getSlides().get(1);
            assertEquals(16, zonesDeTexte(premiere));
            assertEquals(8, cadres(premiere).size());
            assertEquals("mot1", textes(premiere).get(0));
            assertEquals("mot8", textes(premiere).get(15));
            XSLFSlide seconde = pptx.getSlides().get(2);
            assertEquals(List.of("loup", "loup", "four", "four"), textes(seconde));
            assertEquals(List.of("Andika", "Playwrite FR Moderne", "Andika", "Playwrite FR Moderne"),
                    polices(seconde));
            assertEquals(List.of("Crédits", "Photos : Claire M."), textes(pptx.getSlides().get(3)));
        }
    }

    @Test
    void laListeRangeHuitLignesEnDeuxColonnesDeQuatreImageAGaucheEcrituresADroite() throws IOException {
        List<CarteFicheVue> cartes = IntStream.rangeClosed(1, 8).mapToObj(numero -> illustree("mot" + numero))
                .toList();
        Map<UUID, FichierImageVue> fichiers = new HashMap<>();
        cartes.forEach(carte -> fichiers.put(carte.image().id(),
                new FichierImageVue(FichiersDeTest.png(1600, 800), "image/png", 1)));

        try (XMLSlideShow pptx = relireListe(List.of(new PageFicheVue(1, cartes)), List.of(EcritureFiche.SCRIPT),
                "", List.of(), fichiers)) {
            XSLFSlide page = pptx.getSlides().get(0);
            List<Rectangle2D> images = page.getShapes().stream().filter(XSLFPictureShape.class::isInstance)
                    .map(XSLFShape::getAnchor).toList();
            List<Rectangle2D> zones = page.getShapes().stream().filter(XSLFTextBox.class::isInstance)
                    .map(XSLFShape::getAnchor).toList();
            assertEquals(8, images.size());
            assertEquals(8, zones.size());
            double hauteurLigne = ExportPowerPoint.HAUTEUR_LIGNE_LISTE;
            for (int index = 0; index < 8; index++) {
                Rectangle2D image = images.get(index);
                Rectangle2D zone = zones.get(index);
                assertTrue(index < 4 ? image.getMaxX() < 480 : image.getMinX() > 480, "colonne " + index);
                assertTrue(image.getWidth() <= hauteurLigne + 0.01 && image.getHeight() <= hauteurLigne + 0.01);
                assertEquals(2.0, image.getWidth() / image.getHeight(), 0.01);
                assertTrue(zone.getMinX() > image.getMaxX(), "texte à droite " + index);
                assertTrue(zone.getMaxX() <= (index < 4 ? 480 : 943.1), "texte dans sa colonne " + index);
                assertTrue(zone.getCenterY() > image.getMinY() && zone.getCenterY() < image.getMaxY(),
                        "même ligne " + index);
                assertTrue(image.getMinY() >= 17 && image.getMaxY() <= 523.1, "dans la diapositive " + index);
            }
            assertTrue(images.get(1).getMinY() > images.get(0).getMaxY());
            assertEquals(images.get(0).getCenterY(), images.get(4).getCenterY(), 0.01);
            assertEquals(1, tailles(page).stream().distinct().count());
        }
    }

    @Test
    void dansLaListeLaTailleDuTexteSuitLaHauteurDUneLigne() throws IOException {
        CarteFicheVue arbre = new CarteFicheVue(UUID.randomUUID(), "arbre", "l'", null, CadreVideFiche.A_ILLUSTRER);
        List<EcritureFiche> quatre = List.of(EcritureFiche.CAPITALES, EcritureFiche.SCRIPT, EcritureFiche.CURSIVE,
                EcritureFiche.ARIAL);

        try (XMLSlideShow pptx = relireListe(List.of(new PageFicheVue(1, List.of(arbre))), quatre, "", List.of(),
                Map.of())) {
            List<Double> tailles = tailles(pptx.getSlides().get(0));
            assertEquals(4, tailles.size());
            assertEquals(1, tailles.stream().distinct().count());
            assertTrue(4 * tailles.get(0) * 1.2 <= ExportPowerPoint.HAUTEUR_LIGNE_LISTE, "taille " + tailles.get(0));
            assertTrue(tailles.get(0) >= 12);
        }
    }

    @Test
    void dansLaListeUneFormeLongueReduitLaTaillePourTenirSurLaLargeurDeTexte() {
        List<CarteFicheVue> cartes = List.of(aIllustrer("a".repeat(30)));
        ExportPowerPoint.Contenu contenu = contenu(List.of(EcritureFiche.SCRIPT));

        double carte = ExportPowerPoint.tailleLigne(cartes, contenu);
        double liste = ExportPowerPoint.tailleLigne(cartes, contenu, ExportPowerPoint.HAUTEUR_LIGNE_LISTE,
                ExportPowerPoint.LARGEUR_TEXTE_LISTE);

        assertTrue(liste < carte, liste + " < " + carte);
        assertTrue(30 * 0.6 * liste <= ExportPowerPoint.LARGEUR_TEXTE_LISTE, "largeur " + 30 * 0.6 * liste);
        // La hauteur d'une ligne seule permettrait plus : c'est bien la largeur qui limite.
        assertTrue(liste < ExportPowerPoint.HAUTEUR_LIGNE_LISTE / 1.2, "taille " + liste);
    }

    @Test
    void dansLaListeUneImageSupprimeeDonneUnCadreLegendeEtSansTexteIlNeResteQueLesImages() throws IOException {
        CarteFicheVue supprimee = new CarteFicheVue(UUID.randomUUID(), "loup", "le", null,
                CadreVideFiche.IMAGE_SUPPRIMEE);
        List<PageFicheVue> pages = List.of(new PageFicheVue(1, List.of(supprimee, aIllustrer("four"))));

        try (XMLSlideShow pptx = relireListe(pages, List.of(EcritureFiche.SCRIPT), "", List.of(), Map.of())) {
            List<XSLFAutoShape> cadres = cadres(pptx.getSlides().get(0));
            assertEquals(2, cadres.size());
            assertEquals("image supprimée", cadres.get(0).getText());
            assertEquals(12.0, cadres.get(0).getTextParagraphs().get(0).getTextRuns().get(0).getFontSize());
            assertEquals("", cadres.get(1).getText());
        }
        try (XMLSlideShow pptx = relireListe(pages, List.of(), "", List.of(), Map.of())) {
            assertEquals(0, zonesDeTexte(pptx.getSlides().get(0)));
            assertEquals(2, cadres(pptx.getSlides().get(0)).size());
        }
    }

    private static XMLSlideShow relireListe(List<PageFicheVue> pages, List<EcritureFiche> ecritures, String titre,
            List<String> credits, Map<UUID, FichierImageVue> fichiers) throws IOException {
        byte[] octets = ExportPowerPoint.generer(new ExportPowerPoint.Contenu(titre, ModeleFiche.LISTE, pages,
                ecritures, false, fichiers, credits));
        return new XMLSlideShow(new ByteArrayInputStream(octets));
    }

    private static int entier(byte[] octets, int decalage) {
        return (octets[decalage] & 0xFF) | (octets[decalage + 1] & 0xFF) << 8 | (octets[decalage + 2] & 0xFF) << 16
                | (octets[decalage + 3] & 0xFF) << 24;
    }

    private static CarteFicheVue aIllustrer(String forme) {
        return new CarteFicheVue(UUID.randomUUID(), forme, null, null, CadreVideFiche.A_ILLUSTRER);
    }

    private static CarteFicheVue illustree(String forme) {
        ImageVue image = new ImageVue(UUID.randomUUID(), UUID.randomUUID(), EtatImage.PRIVEE, null, true,
                TypeImage.IMAGE_LIBRE, false, null);
        return new CarteFicheVue(UUID.randomUUID(), forme, null, image, null);
    }

    /** Textes des paragraphes non vides des zones de texte, dans l'ordre des formes (légendes des cadres exclues). */
    static List<String> textes(XSLFSlide diapositive) {
        return diapositive.getShapes().stream().filter(XSLFTextBox.class::isInstance)
                .flatMap(forme -> ((XSLFTextShape) forme).getTextParagraphs().stream())
                .map(XSLFTextParagraph::getText).filter(texte -> !texte.isEmpty()).toList();
    }

    static List<String> polices(XSLFSlide diapositive) {
        return runs(diapositive).stream().map(XSLFTextRun::getFontFamily).toList();
    }

    private static List<Double> tailles(XSLFSlide diapositive) {
        return runs(diapositive).stream().map(XSLFTextRun::getFontSize).toList();
    }

    private static List<XSLFTextRun> runs(XSLFSlide diapositive) {
        return diapositive.getShapes().stream().filter(XSLFTextBox.class::isInstance)
                .flatMap(forme -> ((XSLFTextShape) forme).getTextParagraphs().stream())
                .flatMap(paragraphe -> paragraphe.getTextRuns().stream()).toList();
    }

    static long zonesDeTexte(XSLFSlide diapositive) {
        return diapositive.getShapes().stream().filter(XSLFTextBox.class::isInstance).count();
    }

    /** Cadres vides : formes automatiques qui ne sont pas des zones de texte. */
    static List<XSLFAutoShape> cadres(XSLFSlide diapositive) {
        return diapositive.getShapes().stream()
                .filter(forme -> forme instanceof XSLFAutoShape && !(forme instanceof XSLFTextBox))
                .map(XSLFAutoShape.class::cast).toList();
    }

    private static XSLFShape image(XSLFSlide diapositive) {
        return diapositive.getShapes().stream().filter(XSLFPictureShape.class::isInstance).findFirst().orElseThrow();
    }

    private static XMLSlideShow relire(List<PageFicheVue> pages, List<EcritureFiche> ecritures, String titre,
            List<String> credits, Map<UUID, FichierImageVue> fichiers) throws IOException {
        return relire(pages, ecritures, titre, credits, fichiers, false);
    }

    private static XMLSlideShow relire(List<PageFicheVue> pages, List<EcritureFiche> ecritures, String titre,
            List<String> credits, Map<UUID, FichierImageVue> fichiers, boolean afficherArticle) throws IOException {
        byte[] octets = ExportPowerPoint.generer(new ExportPowerPoint.Contenu(titre, ModeleFiche.CARTES, pages,
                ecritures, afficherArticle, fichiers, credits));
        return new XMLSlideShow(new ByteArrayInputStream(octets));
    }
}
