package fr.corpusmots.importation.service;

import static fr.corpusmots.importation.service.DocumentsDeTest.image;
import static fr.corpusmots.importation.service.DocumentsDeTest.pptx;
import static fr.corpusmots.importation.service.DocumentsDeTest.zone;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import fr.corpusmots.vocabulaire.service.FichiersDeTest;
import java.awt.geom.Rectangle2D;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.apache.poi.sl.usermodel.Placeholder;
import org.apache.poi.xslf.usermodel.XSLFGroupShape;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.junit.jupiter.api.Test;

/** Règles d'association de l'extraction d'un .pptx (Design Notes de la story 5.1, partie 1). */
class ExtractionPptxTest {

    private static final byte[][] IMAGES = { FichiersDeTest.png(10, 10), FichiersDeTest.png(11, 10),
            FichiersDeTest.png(12, 10), FichiersDeTest.png(13, 10) };

    @Test
    void chaqueImageVaAvecLaZoneDeTexteLaPlusProche() throws Exception {
        String[] mots = { "loup", "chèvre", "chou", "passeur" };
        byte[] fichier = pptx(presentation -> {
            XSLFSlide diapositive = presentation.createSlide();
            // Zones créées dans l'ordre inverse : seule la distance compte.
            for (int rang = 3; rang >= 0; rang--) {
                zone(diapositive, mots[rang], 20 + rang * 170, 200, 150, 40);
            }
            for (int rang = 0; rang < 4; rang++) {
                image(presentation, diapositive, IMAGES[rang], 20 + rang * 170, 40, 150, 150);
            }
        });

        List<PaireBrute> paires = ExtractionPptx.extraire(fichier);

        assertEquals(List.of("loup", "chèvre", "chou", "passeur"), textes(paires));
        assertArrayEquals(IMAGES[2], paires.get(2).octets());
    }

    @Test
    void uneZoneNeVaQuAUneImageEtLAutreResteSansTexte() throws Exception {
        byte[] fichier = pptx(presentation -> {
            XSLFSlide diapositive = presentation.createSlide();
            image(presentation, diapositive, IMAGES[0], 20, 40, 150, 150);
            image(presentation, diapositive, IMAGES[1], 400, 40, 150, 150);
            zone(diapositive, "chèvre", 400, 200, 150, 40);
            zone(diapositive, "   ", 20, 200, 150, 40);
        });

        assertEquals(List.of("", "chèvre"), textes(ExtractionPptx.extraire(fichier)));
    }

    @Test
    void lesCouplesLesPlusProchesSontAssociesEnPremier() throws Exception {
        // L'image A est plus proche de « loup » que de « chèvre », mais B est encore plus proche de « loup ».
        byte[] fichier = pptx(presentation -> {
            XSLFSlide diapositive = presentation.createSlide();
            image(presentation, diapositive, IMAGES[0], 0, 0, 100, 100);
            image(presentation, diapositive, IMAGES[1], 150, 0, 100, 100);
            zone(diapositive, "loup", 140, 110, 100, 40);
            zone(diapositive, "chèvre", -200, 110, 100, 40);
        });

        assertEquals(List.of("chèvre", "loup"), textes(ExtractionPptx.extraire(fichier)));
    }

    @Test
    void lesFormesGroupeesSontRameneesAuxCoordonneesDeLaDiapositive() throws Exception {
        byte[] fichier = pptx(presentation -> {
            XSLFSlide diapositive = presentation.createSlide();
            // Groupe placé à droite, dont le cadre intérieur commence à 0 : son image est en x = 500..600.
            XSLFGroupShape groupe = diapositive.createGroup();
            groupe.setAnchor(new Rectangle2D.Double(500, 0, 100, 100));
            groupe.setInteriorAnchor(new Rectangle2D.Double(0, 0, 100, 100));
            image(presentation, groupe, IMAGES[0], 0, 0, 100, 100);
            zone(diapositive, "à gauche", 0, 110, 100, 40);
            zone(diapositive, "à droite", 500, 110, 100, 40);
        });

        assertEquals(List.of("à droite"), textes(ExtractionPptx.extraire(fichier)));
    }

    @Test
    void lEchelleDuCadreInterieurDUnGroupeEstAppliquee() throws Exception {
        byte[] fichier = pptx(presentation -> {
            XSLFSlide diapositive = presentation.createSlide();
            // Cadre intérieur de 1000 × 1000 ramené à 100 × 100 : l'image est en x = 500..600, pas en 500..1500.
            XSLFGroupShape groupe = diapositive.createGroup();
            groupe.setAnchor(new Rectangle2D.Double(500, 0, 100, 100));
            groupe.setInteriorAnchor(new Rectangle2D.Double(0, 0, 1000, 1000));
            image(presentation, groupe, IMAGES[0], 0, 0, 1000, 1000);
            zone(diapositive, "à droite", 500, 110, 100, 40);
            zone(diapositive, "loin", 950, 450, 100, 100);
        });

        assertEquals(List.of("à droite"), textes(ExtractionPptx.extraire(fichier)));
    }

    @Test
    void piedDePageDateEtNumeroDeDiapositiveNeSontPasDesMots() throws Exception {
        byte[] fichier = pptx(presentation -> {
            XSLFSlide diapositive = presentation.createSlide();
            image(presentation, diapositive, IMAGES[0], 0, 0, 100, 100);
            zone(diapositive, "3", 0, 105, 100, 20).setPlaceholder(Placeholder.SLIDE_NUMBER);
            zone(diapositive, "École des Lilas", 0, 105, 100, 20).setPlaceholder(Placeholder.FOOTER);
            zone(diapositive, "08/12/2026", 0, 105, 100, 20).setPlaceholder(Placeholder.DATETIME);
            zone(diapositive, "loup", 0, 300, 100, 40);
        });

        assertEquals(List.of("loup"), textes(ExtractionPptx.extraire(fichier)));
    }

    @Test
    void lesDiapositivesSontLuesDansLOrdreEtSansMelangerLeursTextes() throws Exception {
        byte[] fichier = pptx(presentation -> {
            XSLFSlide premiere = presentation.createSlide();
            image(presentation, premiere, IMAGES[0], 0, 0, 100, 100);
            XSLFSlide seconde = presentation.createSlide();
            image(presentation, seconde, IMAGES[1], 0, 0, 100, 100);
            zone(seconde, "loup", 0, 110, 100, 40);
        });

        assertEquals(List.of("", "loup"), textes(ExtractionPptx.extraire(fichier)));
    }

    @Test
    void unFichierQuiNEstPasUnPptxEstRefuse() {
        assertThrows(Exception.class,
                () -> ExtractionPptx.extraire("pas un pptx".getBytes(StandardCharsets.UTF_8)));
    }

    private static List<String> textes(List<PaireBrute> paires) {
        return paires.stream().map(PaireBrute::texte).toList();
    }
}
