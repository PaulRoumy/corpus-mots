package fr.corpusmots.fiches.api;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.corpusmots.commun.api.EnseignantsDeTest;
import fr.corpusmots.commun.api.ProblemeDto;
import fr.corpusmots.fiches.service.FichierFicheVue;
import fr.corpusmots.referentiels.api.ReferentielsDeTest;
import fr.corpusmots.vocabulaire.api.ImagesDeTest;
import fr.corpusmots.vocabulaire.service.FichiersDeTest;
import fr.corpusmots.vocabulaire.service.Lexique;
import fr.corpusmots.vocabulaire.service.MotVue;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.response.ValidatableResponse;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.awt.Dimension;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFAutoShape;
import org.apache.poi.xslf.usermodel.XSLFFontInfo;
import org.apache.poi.xslf.usermodel.XSLFPictureShape;
import org.apache.poi.xslf.usermodel.XSLFShape;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.apache.poi.xslf.usermodel.XSLFTextBox;
import org.apache.poi.xslf.usermodel.XSLFTextParagraph;
import org.apache.poi.xslf.usermodel.XSLFTextRun;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@code POST /fiches/apercu} (story 4.1, partie 1) : composition d'une Fiche de cartes depuis une Préparation, sans
 * rien écrire. Une ligne de test par ligne de la matrice de la spec ; tri par catégorie, grilles et Image supprimée
 * sont couverts sans base par {@code FichesTest}. {@code POST /fiches/export-word} (story 4.3, partie 1) : une ligne de
 * test par ligne de la matrice, avec relecture du .docx par POI ; la légende « image supprimée » (que {@code vocabulaire}
 * ne renvoie qu'à partir de l'Epic 6) et le dimensionnement des Images sont couverts sans base par
 * {@code ExportWordTest}. {@code POST /fiches/export-powerpoint} (story 4.4, partie 1) : une ligne de test par ligne de
 * la matrice, avec relecture du .pptx par POI ; la légende « image supprimée », le dimensionnement des Images et l'en-tête
 * EOT des polices sont couverts sans base par {@code ExportPowerPointTest}. Liste illustrée (story 4.5, partie 1) et
 * fiche d'activité (story 4.5, partie 3) : une ligne de test par ligne de la matrice, avec relecture du .docx et du
 * .pptx par POI ; la mise en page fine est couverte sans base par {@code ExportWordTest} et
 * {@code ExportPowerPointTest}. Planche de catégorisation (story 4.5, partie 5) : une ligne de test par ligne de la
 * matrice, y compris la lecture des Images proposables par Sens ({@code DetectionMots}) : visibilité, classement FR-9,
 * nombre maximal et Sens multiples. Fiche thématique par filtres et sélection de la Banque (story 4.6, partie 1) : une
 * ligne de test par ligne de la matrice, dont l'Image non versée d'un collègue, jamais montrée.
 */
@QuarkusTest
@TestSecurity(user = FichesResourceTest.CLAIRE)
@OidcSecurity(claims = @Claim(key = "sub", value = FichesResourceTest.CLAIRE))
class FichesResourceTest {

    static final String CLAIRE = "0190f0a0-0000-7000-8000-000000000941";
    static final String ZOE = "0190f0a0-0000-7000-8000-000000000942";

    /** Tables lues par l'Aperçu, dont le nombre de lignes ne doit pas changer. */
    private static final List<String> TABLES = List.of("preparation", "preparation_mot", "sens_retenu", "lien_image",
            "image", "mot", "sens", "image_theme", "image_section", "theme");

    @Inject
    EnseignantsDeTest enseignants;

    @Inject
    ReferentielsDeTest referentiels;

    @Inject
    ImagesDeTest images;

    @Inject
    Lexique lexique;

    @Inject
    EntityManager entityManager;

    UUID rouleGalette;
    UUID preparation;

    @BeforeEach
    void donnees() {
        enseignants.seulsActifs(CLAIRE, ZOE);
        images.effacer();
        QuarkusTransaction.requiringNew().run(() -> {
            entityManager.createNativeQuery("delete from sens_retenu").executeUpdate();
            entityManager.createNativeQuery("delete from preparation").executeUpdate();
            entityManager.createNativeQuery("delete from sens").executeUpdate();
            entityManager.createNativeQuery("delete from mot").executeUpdate();
        });
        referentiels.effacer();
        rouleGalette = referentiels.album("Roule galette", "Natha Caputo");
        preparation = preparation(CLAIRE);
    }

    @Test
    void lOuvertureDonneLeTitreDeLAlbumEtDesPagesDansLOrdreDeSaisie() {
        List<String> formes = List.of("galette", "four", "loup", "renard", "lapin", "ours");
        List<Illustration> illustrations = formes.stream()
                .map(forme -> illustrer(forme, CLAIRE, "privee")).toList();

        apercu(preparation, "saisie", 4, List.of())
                .statusCode(200)
                .body("titre", equalTo("Roule galette"))
                .body("mots.forme", equalTo(formes))
                .body("mots.selectionne", equalTo(List.of(true, true, true, true, true, true)))
                .body("pages", hasSize(2))
                .body("pages.numero", contains(1, 2))
                .body("pages[0].cartes.forme", contains("galette", "four", "loup", "renard"))
                .body("pages[1].cartes.forme", contains("lapin", "ours"))
                .body("pages[0].cartes[0].motPreparationId", equalTo(illustrations.get(0).motPreparationId()))
                .body("pages[0].cartes[0].image.id", equalTo(illustrations.get(0).imageId().toString()))
                .body("pages[1].cartes[1].image.id", equalTo(illustrations.get(5).imageId().toString()))
                .body("pages[0].cartes[0].image.proprietaireId", equalTo(CLAIRE))
                .body("pages[0].cartes[0].image.etat", equalTo("privee"))
                .body("pages[0].cartes[0].image.aRemplacer", nullValue())
                .body("pages[0].cartes[0].image.reutilisable", equalTo(true))
                .body("pages[0].cartes[0].cadreVide", nullValue())
                .body("nombreImagesSupprimees", equalTo(0));
    }

    @Test
    void chaqueCarteDonneLArticleDuMotNulSIlNEnAPas() {
        ajouter("le loup");
        ajouter("four");
        ajouter("L’arbre");
        UUID renard = illustrer("le renard", CLAIRE, "privee").imageId();

        apercu(preparation, "saisie", 4, List.of())
                .statusCode(200)
                .body("pages[0].cartes.forme", contains("loup", "four", "arbre", "renard"))
                .body("pages[0].cartes[0].article", equalTo("le"))
                .body("pages[0].cartes[0].cadreVide", equalTo("a_illustrer"))
                .body("pages[0].cartes[1].article", nullValue())
                .body("pages[0].cartes[2].article", equalTo("l'"))
                .body("pages[0].cartes[3].image.id", equalTo(renard.toString()))
                .body("pages[0].cartes[3].article", equalTo("le"));
    }

    @Test
    void leTriAlphabetiqueSuitLOrdreFrancais() {
        ajouter("loup");
        ajouter("âne");
        ajouter("four");

        apercu(preparation, "alphabetique", 8, List.of())
                .statusCode(200)
                .body("pages", hasSize(1))
                .body("pages[0].cartes.forme", contains("âne", "four", "loup"))
                .body("mots.forme", contains("loup", "âne", "four"));
    }

    @Test
    void unMotExcluQuitteLesPagesMaisResteDansLaListe() {
        ajouter("loup");
        String four = ajouter("four");
        ajouter("âne");

        apercu(preparation, "saisie", 4, List.of(four, UUID.randomUUID().toString()))
                .statusCode(200)
                .body("pages[0].cartes.forme", contains("loup", "âne"))
                .body("mots.forme", contains("loup", "four", "âne"))
                .body("mots.selectionne", contains(true, false, true))
                .body("mots[1].motPreparationId", equalTo(four));
    }

    @Test
    void unIdentifiantExcluNulEstIgnore() {
        ajouter("loup");

        apercu(preparation, "saisie", 4, Arrays.asList((String) null))
                .statusCode(200)
                .body("pages[0].cartes.forme", contains("loup"))
                .body("mots.selectionne", contains(true));
    }

    @Test
    void unMotAIllustrerEstRetenuAvecUnCadreVide() {
        String four = ajouter("four");

        apercu(preparation, "saisie", 4, null)
                .statusCode(200)
                .body("pages[0].cartes", hasSize(1))
                .body("pages[0].cartes[0].motPreparationId", equalTo(four))
                .body("pages[0].cartes[0].forme", equalTo("four"))
                .body("pages[0].cartes[0].image", nullValue())
                .body("pages[0].cartes[0].cadreVide", equalTo("a_illustrer"))
                .body("nombreImagesSupprimees", equalTo(0));
    }

    @Test
    void lImageRetireeDUnCollegueFigureNormalement() {
        UUID image = illustrer("renard", ZOE, "versee").imageId();
        // Zoé ne verse plus son Image : Claire la garde par son lien, retirée de la Banque.
        QuarkusTransaction.requiringNew().run(() -> entityManager
                .createNativeQuery("update image set etat = 'privee' where id = :id")
                .setParameter("id", image).executeUpdate());

        apercu(preparation, "saisie", 4, List.of())
                .statusCode(200)
                .body("pages[0].cartes[0].forme", equalTo("renard"))
                .body("pages[0].cartes[0].cadreVide", nullValue())
                .body("pages[0].cartes[0].image.id", equalTo(image.toString()))
                .body("pages[0].cartes[0].image.proprietaireId", equalTo(ZOE))
                .body("pages[0].cartes[0].image.etat", equalTo("privee"))
                .body("pages[0].cartes[0].image.aRemplacer", equalTo("retiree"))
                .body("pages[0].cartes[0].image.reutilisable", equalTo(false))
                .body("nombreImagesSupprimees", equalTo(0));
    }

    @Test
    void uneSelectionVideDonneDesPagesVides() {
        apercu(preparation, "saisie", 4, List.of())
                .statusCode(200)
                .body("pages", empty())
                .body("mots", empty());

        String loup = ajouter("loup");
        String four = ajouter("four");
        apercu(preparation, "categorie", 4, List.of(loup, four))
                .statusCode(200)
                .body("pages", empty())
                .body("mots.forme", contains("loup", "four"))
                .body("mots.selectionne", contains(false, false));
    }

    @Test
    void laPreparationDUnCollegueOuInconnueEstIntrouvable() {
        UUID deZoe = preparation(ZOE);

        refus(apercu(deZoe, "saisie", 4, List.of()), 404, "ressource.introuvable");
        refus(apercu(UUID.randomUUID(), "saisie", 4, List.of()), 404, "ressource.introuvable");
    }

    @Test
    void uneRequeteInvalideEstRefusee() {
        refus(apercu(preparation, "saisie", 3, List.of()), 400, "requete.invalide");
        refus(apercu(preparation, "saisie", null, List.of()), 400, "requete.invalide");
        refus(apercu(preparation, "x", 4, List.of()), 400, "requete.invalide");
        refus(apercu(preparation, null, 4, List.of()), 400, "requete.invalide");
        refus(apercu(null, "saisie", 4, List.of()), 400, "requete.invalide");
        refus(given().contentType(ContentType.JSON).when().post("/api/fiches/apercu").then(),
                400, "requete.invalide");
    }

    @Test
    void lApercuNEcritRien() {
        illustrer("galette", CLAIRE, "privee");
        String loup = ajouter("loup");
        UUID deZoe = preparation(ZOE);
        Map<String, Long> avant = comptes();

        apercu(preparation, "alphabetique", 2, List.of(loup)).statusCode(200);
        apercu(deZoe, "saisie", 4, List.of()).statusCode(404);

        assertEquals(avant, comptes());
    }

    // --- Story 4.3, partie 1 : crédits et export Word ---

    private static final String ARASAAC = "Pictogrammes : Sergio Palao. Origine : ARASAAC (https://arasaac.org)."
            + " Propriété : Gobierno de Aragón (Espagne). Licence : CC BY-NC-SA 4.0.";
    private static final String SA = "Cette fiche est partagée sous la même licence (CC BY-SA ou CC BY-NC-SA).";
    private static final String ALBUM = "Illustrations extraites de « Roule galette », Natha Caputo."
            + " Usage pédagogique.";

    @Test
    void lExportNominalDonneUnDocxRelisibleAvecTitreTableauImagesLignesEtCredits() throws IOException {
        illustrer("loup", CLAIRE, "privee", "image_libre", "arasaac_cc_by_nc_sa", "ARASAAC", "Sergio Palao", null,
                FichiersDeTest.png(40, 30));
        illustrer("four", CLAIRE, "privee", "photo_personnelle", "droits_auteur_enseignant", null, "Claire M.", null,
                FichiersDeTest.jpeg(30, 60));
        illustrer("galette", CLAIRE, "privee", "image_album", "usage_pedagogique_album", null, "Natha",
                rouleGalette, FichiersDeTest.png(50, 50));

        Response reponse = exporter(preparation, "saisie", 4, List.of(), "Roule galette",
                List.of("script", "cursive"), false);

        reponse.then().statusCode(200)
                .contentType("application/vnd.openxmlformats-officedocument.wordprocessingml.document")
                .header("Content-Disposition", startsWith("attachment; filename=\"Roule galette.docx\""));
        try (XWPFDocument docx = docx(reponse)) {
            assertEquals("Roule galette", docx.getParagraphs().get(0).getText());
            assertEquals(1, docx.getTables().size());
            assertEquals(3, images(docx.getTables().get(0)));
            assertEquals(List.of("loup", "loup", "four", "four", "galette", "galette"), lignes(docx));
            assertEquals(List.of("Andika", "Playwrite FR Moderne"), polices(docx));
            assertEquals(List.of(ARASAAC, "Photos : Claire M.", ALBUM, SA), pied(docx));
        }
    }

    @Test
    void lesPolicesAndikaEtPlaywriteSontIntegreesMasquees() throws IOException {
        illustrer("loup", CLAIRE, "privee", "image_libre", "cc0_domaine_public", "x", "x", null,
                FichiersDeTest.png(20, 20));

        Map<String, byte[]> parties = parties(exporter(preparation, "saisie", 4, List.of(), "t",
                List.of("script", "cursive"), false).then().statusCode(200).extract().asByteArray());

        String tablePolices = new String(parties.get("word/fontTable.xml"), StandardCharsets.UTF_8);
        String relations = new String(parties.get("word/_rels/fontTable.xml.rels"), StandardCharsets.UTF_8);
        assertTrue(new String(parties.get("word/settings.xml"), StandardCharsets.UTF_8)
                .contains("embedTrueTypeFonts"));
        assertTrue(tablePolices.contains("w:name=\"Arial\""));
        for (String[] police : List.of(new String[] { "Andika", "polices/andika/Andika-Regular.ttf" },
                new String[] { "Playwrite FR Moderne", "polices/playwrite-fr-moderne/PlaywriteFRModerne-wght.ttf" })) {
            Matcher declaration = Pattern.compile("<w:font w:name=\"" + police[0] + "\">.*?<w:embedRegular"
                    + " r:id=\"(rId\\d+)\" w:fontKey=\"(\\{[0-9A-F-]{36}\\})\"").matcher(tablePolices);
            assertTrue(declaration.find(), police[0] + " déclarée intégrée");
            Matcher cible = Pattern.compile("Id=\"" + declaration.group(1) + "\"[^>]*Target=\"([^\"]+)\""
                    + "|Target=\"([^\"]+)\"[^>]*Id=\"" + declaration.group(1) + "\"").matcher(relations);
            assertTrue(cible.find());
            String fichier = "word/" + (cible.group(1) != null ? cible.group(1) : cible.group(2));
            assertTrue(fichier.matches("word/fonts/font\\d+\\.odttf"), fichier);
            assertArrayEquals(ressource(police[1]), demasquer(parties.get(fichier), declaration.group(2)));
        }

        // Sans ligne cursive, seule Andika est intégrée.
        Map<String, byte[]> sansCursive = parties(exporter(preparation, "saisie", 4, List.of(), "t",
                List.of("script", "arial"), false).then().statusCode(200).extract().asByteArray());
        String tableSansCursive = new String(sansCursive.get("word/fontTable.xml"), StandardCharsets.UTF_8);
        assertTrue(tableSansCursive.contains("w:name=\"Andika\""));
        assertFalse(tableSansCursive.contains("Playwrite"));
        assertEquals(1, sansCursive.keySet().stream().filter(nom -> nom.startsWith("word/fonts/")).count());
    }

    @Test
    void lesEcrituresSontEcritesUneFoisChacuneDansLOrdreCanonique() throws IOException {
        illustrer("loup", CLAIRE, "privee", "image_libre", "cc0_domaine_public", "x", "x", null,
                FichiersDeTest.png(20, 20));

        try (XWPFDocument docx = docx(exporter(preparation, "saisie", 4, List.of(), "t",
                List.of("arial", "script", "script"), false))) {
            assertEquals(List.of("loup", "loup"), lignes(docx));
            assertEquals(List.of("Andika", "Arial"), polices(docx));
        }
    }

    @Test
    void uneFicheSansCarteSExporteAvecSonTitreSeul() throws IOException {
        String loup = ajouter("loup");
        String four = ajouter("four");

        try (XWPFDocument docx = docx(exporter(preparation, "saisie", 4, List.of(loup, four), "Rien",
                List.of("script"), false))) {
            assertEquals(0, docx.getTables().size());
            assertEquals("Rien", docx.getParagraphs().get(0).getText());
        }
    }

    @Test
    void sansTexteAucuneLigneEtCapitalesAvecArticle() throws IOException {
        ajouter("l'arbre");

        try (XWPFDocument docx = docx(exporter(preparation, "saisie", 4, List.of(), "t", List.of(), true))) {
            assertEquals(List.of(), lignes(docx));
            assertEquals(1, docx.getTables().get(0).getRows().size());
        }
        try (XWPFDocument docx = docx(exporter(preparation, "saisie", 4, List.of(), "t", List.of("capitales"),
                true))) {
            assertEquals(List.of("L'ARBRE"), lignes(docx));
        }
    }

    @Test
    void unMotAIllustrerDonneUneCelluleBordeeSansImageNiLegendeNiMention() throws IOException {
        ajouter("four");

        try (XWPFDocument docx = docx(exporter(preparation, "saisie", 4, List.of(), "t", List.of("script"),
                false))) {
            XWPFTableCell cadre = docx.getTables().get(0).getRow(0).getCell(0);
            assertTrue(borde(cadre));
            assertEquals(0, images(docx.getTables().get(0)));
            assertEquals("", cadre.getText());
            assertEquals(List.of(), pied(docx));
        }
    }

    @Test
    void unMotExcluNAniCarteNiMention() throws IOException {
        illustrer("loup", CLAIRE, "privee", "photo_personnelle", "droits_auteur_enseignant", null, "Claire M.", null,
                FichiersDeTest.png(20, 20));
        String exclu = illustrer("renard", CLAIRE, "privee", "image_libre", "arasaac_cc_by_nc_sa", "ARASAAC",
                "Sergio Palao", null, FichiersDeTest.png(30, 20)).motPreparationId();

        try (XWPFDocument docx = docx(exporter(preparation, "saisie", 4, List.of(exclu), "t", List.of("script"),
                false))) {
            assertEquals(List.of("loup"), lignes(docx));
            assertEquals(1, images(docx.getTables().get(0)));
            assertEquals(List.of("Photos : Claire M."), pied(docx));
        }
        apercu(preparation, "saisie", 4, List.of(exclu)).statusCode(200).body("credits",
                equalTo(List.of("Photos : Claire M.")));
    }

    @Test
    void lApercuDonneLesMemesCreditsQueLePiedDePage() throws IOException {
        illustrer("loup", CLAIRE, "privee", "image_libre", "arasaac_cc_by_nc_sa", "ARASAAC", "Sergio Palao", null,
                FichiersDeTest.png(20, 20));
        illustrer("renard", CLAIRE, "privee", "image_libre", "arasaac_cc_by_nc_sa", "ARASAAC", "Sergio Palao", null,
                FichiersDeTest.png(21, 20));
        illustrer("ours", CLAIRE, "privee", "image_libre", "mulberry_cc_by_sa", "Mulberry", "Steve Lee", null,
                FichiersDeTest.png(22, 20));

        List<String> credits = apercu(preparation, "alphabetique", 2, List.of()).statusCode(200)
                .extract().jsonPath().getList("credits", String.class);

        assertEquals(List.of(ARASAAC, "Symboles Mulberry (mulberrysymbols.org) : Steve Lee. Licence : CC BY-SA 4.0.",
                SA), credits);
        try (XWPFDocument docx = docx(exporter(preparation, "alphabetique", 2, List.of(), "t", List.of("script"),
                false))) {
            assertEquals(credits, pied(docx));
            assertEquals(2, docx.getTables().size());
        }
    }

    @Test
    void lesCreditsCitentLAuteurJamaisLeProprietaire() {
        illustrer("loup", ZOE, "versee", "photo_personnelle", "droits_auteur_enseignant", null, "Claire M.", null,
                FichiersDeTest.png(20, 20));

        apercu(preparation, "saisie", 4, List.of()).statusCode(200).body("credits",
                equalTo(List.of("Photos : Claire M.")));
    }

    @Test
    void leNomDuFichierVientDuTitreNettoye() {
        ajouter("loup");

        exporter(preparation, "saisie", 4, List.of(), "  ", List.of("script"), false).then().statusCode(200)
                .header("Content-Disposition", equalTo("attachment; filename=\"fiche.docx\";"
                        + " filename*=UTF-8''fiche.docx"));
        exporter(preparation, "saisie", 4, List.of(), null, List.of("script"), false).then().statusCode(200)
                .header("Content-Disposition", startsWith("attachment; filename=\"fiche.docx\""));
        exporter(preparation, "saisie", 4, List.of(), "Été : l'ours/le \"loup\"?", List.of("script"), false).then()
                .statusCode(200)
                .header("Content-Disposition", equalTo("attachment; filename=\"Ete l'ours le loup.docx\";"
                        + " filename*=UTF-8''%C3%89t%C3%A9%20l%27ours%20le%20loup.docx"));
        Map<String, String> noms = Map.of(
                "Mon album.", "Mon album.docx",
                "con", "fiche con.docx",
                "LPT1.txt", "fiche LPT1.txt.docx",
                " ..cache", "cache.docx",
                "abc" + (char) 0x202E + "def", "abc def.docx",
                "b".repeat(200), "b".repeat(150) + ".docx");
        noms.forEach((titre, nom) -> exporter(preparation, "saisie", 4, List.of(), titre, List.of("script"), false)
                .then().statusCode(200)
                .header("Content-Disposition", startsWith("attachment; filename=\"" + nom + "\"")));
    }

    @Test
    void unExportInvalideEstRefuse() {
        ajouter("loup");

        refus(exporter(preparation, "x", 4, List.of(), "t", List.of("script"), false).then(), 400,
                "requete.invalide");
        refus(exporter(preparation, "saisie", 3, List.of(), "t", List.of("script"), false).then(), 400,
                "requete.invalide");
        refus(exporter(preparation, "saisie", 4, List.of(), "t", List.of("gothique"), false).then(), 400,
                "requete.invalide");
        refus(exporter(preparation, "saisie", 4, List.of(), "t", null, false).then(), 400, "requete.invalide");
        refus(exporter(preparation, "saisie", 4, List.of(), "a".repeat(201), List.of("script"), false).then(), 400,
                "requete.invalide");
        exporter(preparation, "saisie", 4, List.of(), "a".repeat(200), List.of("script"), false).then()
                .statusCode(200);
        // Le titre est compté en caractères : 200 émojis (400 unités UTF-16) passent.
        exporter(preparation, "saisie", 4, List.of(), Character.toString(0x1F43A).repeat(200), List.of("script"),
                false).then().statusCode(200);
        Map<String, Object> sansArticle = new HashMap<>();
        sansArticle.put("preparationId", preparation.toString());
        sansArticle.put("tri", "saisie");
        sansArticle.put("cartesParPage", 4);
        sansArticle.put("ecritures", List.of("script"));
        refus(given().contentType(ContentType.JSON).body(sansArticle).when().post("/api/fiches/export-word").then(),
                400, "requete.invalide");
        refus(given().contentType(ContentType.JSON).when().post("/api/fiches/export-word").then(), 400,
                "requete.invalide");
    }

    @Test
    void lExportDUnePreparationDUnCollegueOuInconnueEstIntrouvable() {
        UUID deZoe = preparation(ZOE);

        refus(exporter(deZoe, "saisie", 4, List.of(), "t", List.of("script"), false).then(), 404,
                "ressource.introuvable");
        refus(exporter(UUID.randomUUID(), "saisie", 4, List.of(), "t", List.of("script"), false).then(), 404,
                "ressource.introuvable");
    }

    @Test
    void unFichierIllisibleDonneUnCadreVideSansLegende() throws IOException {
        UUID image = illustrer("loup", CLAIRE, "privee", "image_libre", "cc0_domaine_public", "x", "x", null,
                FichiersDeTest.png(20, 20)).imageId();
        QuarkusTransaction.requiringNew().run(() -> entityManager
                .createNativeQuery("delete from image_fichier where image_id = :id")
                .setParameter("id", image).executeUpdate());

        try (XWPFDocument docx = docx(exporter(preparation, "saisie", 4, List.of(), "t", List.of("script"),
                false))) {
            XWPFTableCell cadre = docx.getTables().get(0).getRow(0).getCell(0);
            assertTrue(borde(cadre));
            assertEquals("", cadre.getText());
            assertEquals(0, images(docx.getTables().get(0)));
            assertEquals(List.of("loup"), lignes(docx));
        }
    }

    @Test
    void trenteMotsIllustresSExportentEnMoinsDeDixSecondes() throws IOException {
        for (int numero = 0; numero < 30; numero++) {
            illustrer("mot" + numero, CLAIRE, "privee", "photo_personnelle", "droits_auteur_enseignant", null,
                    "Claire M.", null, FichiersDeTest.jpeg(1600, 1200));
        }

        long debut = System.nanoTime();
        Response reponse = exporter(preparation, "saisie", 4, List.of(), "Trente mots",
                List.of("capitales", "script", "cursive", "arial"), true);
        long millis = (System.nanoTime() - debut) / 1_000_000;

        reponse.then().statusCode(200);
        assertTrue(millis < 10_000, "export en " + millis + " ms");
        try (XWPFDocument docx = docx(reponse)) {
            assertEquals(8, docx.getTables().size());
            assertEquals(120, lignes(docx).size());
            assertEquals(List.of("Andika", "Andika", "Playwrite FR Moderne", "Arial"), polices(docx));
        }
    }

    // --- Story 4.4, partie 1 : export PowerPoint ---

    @Test
    void lExportPowerPointNominalDonneTitreCartesEtCreditsEn16Sur9() throws IOException {
        illustrer("loup", CLAIRE, "privee", "image_libre", "arasaac_cc_by_nc_sa", "ARASAAC", "Sergio Palao", null,
                FichiersDeTest.png(40, 30));
        illustrer("four", CLAIRE, "privee", "photo_personnelle", "droits_auteur_enseignant", null, "Claire M.", null,
                FichiersDeTest.jpeg(30, 60));
        illustrer("galette", CLAIRE, "privee", "image_album", "usage_pedagogique_album", null, "Natha",
                rouleGalette, FichiersDeTest.png(50, 50));
        List<String> credits = apercu(preparation, "saisie", 4, List.of()).statusCode(200)
                .extract().jsonPath().getList("credits", String.class);

        Response reponse = exporterPowerPoint(preparation, "saisie", 4, List.of(), "Le loup",
                List.of("script", "cursive"), false);

        reponse.then().statusCode(200)
                .contentType(FichierFicheVue.TYPE_PPTX)
                .header("Content-Disposition", equalTo("attachment; filename=\"Le loup.pptx\";"
                        + " filename*=UTF-8''Le%20loup.pptx"));
        try (XMLSlideShow pptx = pptx(reponse)) {
            assertEquals(new Dimension(960, 540), pptx.getPageSize());
            List<XSLFSlide> diapositives = pptx.getSlides();
            assertEquals(5, diapositives.size());
            assertEquals(List.of("Le loup"), textesPptx(diapositives.get(0)));
            assertEquals(List.of("loup", "loup"), textesPptx(diapositives.get(1)));
            assertEquals(List.of("four", "four"), textesPptx(diapositives.get(2)));
            assertEquals(List.of("galette", "galette"), textesPptx(diapositives.get(3)));
            for (XSLFSlide carte : diapositives.subList(1, 4)) {
                assertEquals(2, zonesDeTexte(carte));
                assertEquals(1, carte.getShapes().stream().filter(XSLFPictureShape.class::isInstance).count());
            }
            assertEquals(3, pptx.getPictureData().size());
            assertEquals(List.of(ARASAAC, "Photos : Claire M.", ALBUM, SA), creditsPptx(pptx));
            assertEquals(credits, creditsPptx(pptx));
        }
    }

    @Test
    void lesCartesParPageSontSansEffetSurLesDiapositives() throws IOException {
        ajouter("loup");
        ajouter("four");
        ajouter("ours");

        for (int cartesParPage : List.of(1, 8)) {
            try (XMLSlideShow pptx = pptx(exporterPowerPoint(preparation, "saisie", cartesParPage, List.of(), "t",
                    List.of("script"), false))) {
                assertEquals(5, pptx.getSlides().size());
            }
        }
    }

    @Test
    void unTitreVideNeDonneNiDiapositiveDeTitreNiNomDeFichier() throws IOException {
        ajouter("loup");

        for (String titre : Arrays.asList("  ", null)) {
            Response reponse = exporterPowerPoint(preparation, "saisie", 4, List.of(), titre, List.of("script"),
                    false);
            reponse.then().statusCode(200).header("Content-Disposition",
                    equalTo("attachment; filename=\"fiche.pptx\"; filename*=UTF-8''fiche.pptx"));
            try (XMLSlideShow pptx = pptx(reponse)) {
                assertEquals(2, pptx.getSlides().size());
                assertEquals(List.of("loup"), textesPptx(pptx.getSlides().get(0)));
            }
        }
    }

    @Test
    void andikaEtPlaywriteSontIntegreesAuPptxEtArialJamais() throws IOException {
        ajouter("loup");

        try (XMLSlideShow pptx = pptx(exporterPowerPoint(preparation, "saisie", 4, List.of(), "t",
                List.of("script", "cursive", "arial"), false))) {
            assertEquals(List.of("Andika", "Playwrite FR Moderne"), policesIntegrees(pptx));
            assertEquals(List.of("Andika", "Playwrite FR Moderne", "Arial"), policesPptx(pptx.getSlides().get(1)));
        }
        try (XMLSlideShow pptx = pptx(exporterPowerPoint(preparation, "saisie", 4, List.of(), "t",
                List.of("script", "arial"), false))) {
            assertEquals(List.of("Andika"), policesIntegrees(pptx));
        }
    }

    @Test
    void sansTexteAucuneZoneDeTexteEtCapitalesAvecArticleEnPowerPoint() throws IOException {
        ajouter("l'arbre");

        try (XMLSlideShow pptx = pptx(exporterPowerPoint(preparation, "saisie", 4, List.of(), "t", List.of(),
                true))) {
            assertEquals(0, zonesDeTexte(pptx.getSlides().get(1)));
        }
        try (XMLSlideShow pptx = pptx(exporterPowerPoint(preparation, "saisie", 4, List.of(), "t",
                List.of("capitales"), true))) {
            assertEquals(List.of("L'ARBRE"), textesPptx(pptx.getSlides().get(1)));
        }
    }

    @Test
    void unMotAIllustrerOuUnFichierIllisibleDonneUnCadreVideSansImageNiLegende() throws IOException {
        ajouter("four");
        UUID image = illustrer("loup", CLAIRE, "privee", "image_libre", "cc0_domaine_public", "x", "x", null,
                FichiersDeTest.png(20, 20)).imageId();
        QuarkusTransaction.requiringNew().run(() -> entityManager
                .createNativeQuery("delete from image_fichier where image_id = :id")
                .setParameter("id", image).executeUpdate());

        try (XMLSlideShow pptx = pptx(exporterPowerPoint(preparation, "saisie", 4, List.of(), "t",
                List.of("script"), false))) {
            for (XSLFSlide carte : pptx.getSlides().subList(1, 3)) {
                List<XSLFShape> cadres = carte.getShapes().stream()
                        .filter(forme -> forme instanceof XSLFAutoShape && !(forme instanceof XSLFTextBox)).toList();
                assertEquals(1, cadres.size());
                assertEquals("", ((XSLFAutoShape) cadres.get(0)).getText());
                assertTrue(((XSLFAutoShape) cadres.get(0)).getLineColor() != null);
            }
            assertEquals(0, pptx.getPictureData().size());
            assertEquals(List.of("four"), textesPptx(pptx.getSlides().get(1)));
            assertEquals(List.of("loup"), textesPptx(pptx.getSlides().get(2)));
        }
    }

    @Test
    void unMotExcluNAniDiapositiveNiMentionEnPowerPoint() throws IOException {
        illustrer("loup", CLAIRE, "privee", "photo_personnelle", "droits_auteur_enseignant", null, "Claire M.", null,
                FichiersDeTest.png(20, 20));
        String exclu = illustrer("renard", CLAIRE, "privee", "image_libre", "arasaac_cc_by_nc_sa", "ARASAAC",
                "Sergio Palao", null, FichiersDeTest.png(30, 20)).motPreparationId();

        try (XMLSlideShow pptx = pptx(exporterPowerPoint(preparation, "saisie", 4, List.of(exclu), "t",
                List.of("script"), false))) {
            assertEquals(3, pptx.getSlides().size());
            assertEquals(List.of("loup"), textesPptx(pptx.getSlides().get(1)));
            assertEquals(1, pptx.getPictureData().size());
            assertEquals(List.of("Photos : Claire M."), creditsPptx(pptx));
        }
    }

    @Test
    void uneFicheSansCarteDonneLeTitreEtAucuneMention() throws IOException {
        String loup = ajouter("loup");
        String four = ajouter("four");

        try (XMLSlideShow pptx = pptx(exporterPowerPoint(preparation, "saisie", 4, List.of(loup, four), "Rien",
                List.of("script"), false))) {
            assertEquals(2, pptx.getSlides().size());
            assertEquals(List.of("Rien"), textesPptx(pptx.getSlides().get(0)));
            assertEquals(List.of("Crédits", "Aucune mention."), textesPptx(pptx.getSlides().get(1)));
        }
    }

    @Test
    void unExportPowerPointInvalideEstRefuse() {
        ajouter("loup");

        refus(exporterPowerPoint(preparation, "x", 4, List.of(), "t", List.of("script"), false).then(), 400,
                "requete.invalide");
        refus(exporterPowerPoint(preparation, "saisie", 3, List.of(), "t", List.of("script"), false).then(), 400,
                "requete.invalide");
        refus(exporterPowerPoint(preparation, "saisie", 4, List.of(), "t", List.of("gothique"), false).then(), 400,
                "requete.invalide");
        refus(exporterPowerPoint(preparation, "saisie", 4, List.of(), "t", null, false).then(), 400,
                "requete.invalide");
        refus(exporterPowerPoint(preparation, "saisie", 4, List.of(), "a".repeat(201), List.of("script"), false)
                .then(), 400, "requete.invalide");
        Map<String, Object> sansArticle = new HashMap<>();
        sansArticle.put("preparationId", preparation.toString());
        sansArticle.put("tri", "saisie");
        sansArticle.put("cartesParPage", 4);
        sansArticle.put("ecritures", List.of("script"));
        refus(given().contentType(ContentType.JSON).body(sansArticle).when().post("/api/fiches/export-powerpoint")
                .then(), 400, "requete.invalide");
        refus(given().contentType(ContentType.JSON).when().post("/api/fiches/export-powerpoint").then(), 400,
                "requete.invalide");
    }

    @Test
    void lExportPowerPointDUnePreparationDUnCollegueOuInconnueEstIntrouvable() {
        UUID deZoe = preparation(ZOE);

        refus(exporterPowerPoint(deZoe, "saisie", 4, List.of(), "t", List.of("script"), false).then(), 404,
                "ressource.introuvable");
        refus(exporterPowerPoint(UUID.randomUUID(), "saisie", 4, List.of(), "t", List.of("script"), false).then(),
                404, "ressource.introuvable");
    }

    @Test
    void trenteMotsIllustresSExportentEnPowerPointEnMoinsDeDixSecondes() throws IOException {
        // Trente fichiers distincts : POI ne fusionne pas les images, le coût réel de 30 images est mesuré.
        for (int numero = 0; numero < 30; numero++) {
            illustrer("mot" + numero, CLAIRE, "privee", "photo_personnelle", "droits_auteur_enseignant", null,
                    "Claire M.", null, FichiersDeTest.jpeg(1600 + numero, 1200));
        }

        long debut = System.nanoTime();
        Response reponse = exporterPowerPoint(preparation, "saisie", 4, List.of(), "Trente mots",
                List.of("capitales", "script", "cursive", "arial"), true);
        long millis = (System.nanoTime() - debut) / 1_000_000;

        reponse.then().statusCode(200);
        assertTrue(millis < 10_000, "export en " + millis + " ms");
        try (XMLSlideShow pptx = pptx(reponse)) {
            assertEquals(32, pptx.getSlides().size());
            assertEquals(30, pptx.getPictureData().size());
            assertEquals(4, zonesDeTexte(pptx.getSlides().get(1)));
        }
    }

    // --- Story 4.5, partie 1 : liste illustrée ---

    private static final String WORD = "/api/fiches/export-word";
    private static final String POWERPOINT = "/api/fiches/export-powerpoint";

    @Test
    void sansModeleLApercuEtLesExportsSontCeuxDesCartes() throws IOException {
        illustrer("loup", CLAIRE, "privee", "photo_personnelle", "droits_auteur_enseignant", null, "Claire M.", null,
                FichiersDeTest.png(40, 30));
        ajouter("four");
        ajouter("ours");

        String sans = apercu(null, preparation, "saisie", 2, List.of()).statusCode(200).extract().asString();
        String cartes = apercu("cartes", preparation, "saisie", 2, List.of()).statusCode(200).extract().asString();
        assertEquals(sans, cartes);
        try (XWPFDocument sansModele = docx(exporter(WORD, null, preparation, "saisie", 2, List.of(), "t",
                List.of("script"), false));
                XWPFDocument avecCartes = docx(exporter(WORD, "cartes", preparation, "saisie", 2, List.of(), "t",
                        List.of("script"), false))) {
            assertEquals(2, avecCartes.getTables().size());
            assertEquals(sansModele.getTables().size(), avecCartes.getTables().size());
            assertEquals(lignes(sansModele), lignes(avecCartes));
            assertEquals(4, avecCartes.getTables().get(0).getRows().size());
        }
        try (XMLSlideShow sansModele = pptx(exporter(POWERPOINT, null, preparation, "saisie", 2, List.of(), "t",
                List.of("script"), false));
                XMLSlideShow avecCartes = pptx(exporter(POWERPOINT, "cartes", preparation, "saisie", 2, List.of(),
                        "t", List.of("script"), false))) {
            assertEquals(5, avecCartes.getSlides().size());
            assertEquals(sansModele.getSlides().size(), avecCartes.getSlides().size());
        }
    }

    @Test
    void lApercuDeListeDonneDesPagesDeHuitDansLOrdreDuTriEtLesCreditsDesCartes() {
        illustrer("loup", CLAIRE, "privee", "photo_personnelle", "droits_auteur_enseignant", null, "Claire M.", null,
                FichiersDeTest.png(40, 30));
        illustrer("renard", CLAIRE, "privee", "image_libre", "arasaac_cc_by_nc_sa", "ARASAAC", "Sergio Palao", null,
                FichiersDeTest.png(30, 40));
        List.of("ane", "four", "ours", "lapin", "galette", "chat", "vache", "biche").forEach(this::ajouter);

        ValidatableResponse liste = apercu("liste", preparation, "alphabetique", 4, List.of()).statusCode(200)
                .body("pages", hasSize(2))
                .body("pages.numero", contains(1, 2))
                .body("pages[0].cartes.forme", contains("ane", "biche", "chat", "four", "galette", "lapin", "loup",
                        "ours"))
                .body("pages[1].cartes.forme", contains("renard", "vache"));
        List<String> credits = apercu("cartes", preparation, "alphabetique", 4, List.of()).statusCode(200)
                .body("pages", hasSize(3))
                .extract().jsonPath().getList("credits", String.class);
        assertEquals(List.of(ARASAAC, "Photos : Claire M.", SA), credits);
        assertEquals(credits, liste.extract().jsonPath().getList("credits", String.class));
    }

    @Test
    void lesCartesParPageSontSansEffetSurLaListe() {
        for (int numero = 0; numero < 10; numero++) {
            ajouter("mot" + numero);
        }

        String parUne = apercu("liste", preparation, "saisie", 1, List.of()).statusCode(200)
                .body("pages", hasSize(2)).extract().jsonPath().prettify();
        String parHuit = apercu("liste", preparation, "saisie", 8, List.of()).statusCode(200)
                .extract().jsonPath().prettify();
        assertEquals(parUne, parHuit);
    }

    @Test
    void laListeEnWordDonneUnTableauDeDeuxColonnesParPageAvecImagesEcrituresEtCredits() throws IOException {
        for (int numero = 0; numero < 10; numero++) {
            illustrer("mot" + numero, CLAIRE, "privee", "photo_personnelle", "droits_auteur_enseignant", null,
                    "Claire M.", null, FichiersDeTest.png(40 + numero, 30));
        }

        Response reponse = exporter(WORD, "liste", preparation, "saisie", 4, List.of(), "Ma liste",
                List.of("script", "cursive"), false);

        reponse.then().statusCode(200)
                .header("Content-Disposition", startsWith("attachment; filename=\"Ma liste.docx\""));
        try (XWPFDocument docx = docx(reponse)) {
            assertEquals("Ma liste", docx.getParagraphs().get(0).getText());
            assertEquals(2, docx.getTables().size());
            assertEquals(8, docx.getTables().get(0).getRows().size());
            assertEquals(2, docx.getTables().get(1).getRows().size());
            List<String> droite = new ArrayList<>();
            int images = 0;
            for (XWPFTable tableau : docx.getTables()) {
                images += images(tableau);
                for (XWPFTableRow rangee : tableau.getRows()) {
                    assertEquals(2, rangee.getTableCells().size());
                    assertEquals("", rangee.getCell(0).getText());
                    XWPFTableCell texte = rangee.getCell(1);
                    texte.getParagraphs().forEach(paragraphe -> droite.add(paragraphe.getText()));
                    assertEquals(List.of("Andika", "Playwrite FR Moderne"), texte.getParagraphs().stream()
                            .map(paragraphe -> paragraphe.getRuns().get(0).getFontFamily()).toList());
                }
            }
            assertEquals(10, images);
            assertEquals(List.of("mot0", "mot0", "mot1", "mot1", "mot2", "mot2", "mot3", "mot3", "mot4", "mot4",
                    "mot5", "mot5", "mot6", "mot6", "mot7", "mot7", "mot8", "mot8", "mot9", "mot9"), droite);
            assertEquals(List.of("Photos : Claire M."), pied(docx));
        }
    }

    @Test
    void laListeEnPowerPointDonneTitrePagesEtCredits() throws IOException {
        for (int numero = 0; numero < 10; numero++) {
            illustrer("mot" + numero, CLAIRE, "privee", "photo_personnelle", "droits_auteur_enseignant", null,
                    "Claire M.", null, FichiersDeTest.png(40 + numero, 30));
        }

        try (XMLSlideShow pptx = pptx(exporter(POWERPOINT, "liste", preparation, "saisie", 4, List.of(), "Ma liste",
                List.of("script", "cursive"), false))) {
            List<XSLFSlide> diapositives = pptx.getSlides();
            assertEquals(4, diapositives.size());
            assertEquals(List.of("Ma liste"), textesPptx(diapositives.get(0)));
            assertEquals(8, imagesPptx(diapositives.get(1)));
            assertEquals(2, imagesPptx(diapositives.get(2)));
            assertEquals(16, zonesDeTexte(diapositives.get(1)));
            assertEquals(4, zonesDeTexte(diapositives.get(2)));
            assertEquals(List.of("mot8", "mot8", "mot9", "mot9"), textesPptx(diapositives.get(2)));
            assertEquals(List.of("Photos : Claire M."), creditsPptx(pptx));
        }
    }

    @Test
    void laListeSansTexteNaQueSesImagesEtLesCapitalesEcriventLArticle() throws IOException {
        ajouter("l'arbre");

        try (XWPFDocument docx = docx(exporter(WORD, "liste", preparation, "saisie", 4, List.of(), "t", List.of(),
                true))) {
            assertEquals(List.of(), lignes(docx));
            assertEquals(1, docx.getTables().get(0).getRows().size());
        }
        try (XMLSlideShow pptx = pptx(exporter(POWERPOINT, "liste", preparation, "saisie", 4, List.of(), "t",
                List.of(), true))) {
            assertEquals(0, zonesDeTexte(pptx.getSlides().get(1)));
        }
        try (XWPFDocument docx = docx(exporter(WORD, "liste", preparation, "saisie", 4, List.of(), "t",
                List.of("capitales"), true))) {
            assertEquals(List.of("L'ARBRE"), lignes(docx));
        }
        try (XMLSlideShow pptx = pptx(exporter(POWERPOINT, "liste", preparation, "saisie", 4, List.of(), "t",
                List.of("capitales"), true))) {
            assertEquals(List.of("L'ARBRE"), textesPptx(pptx.getSlides().get(1)));
        }
    }

    @Test
    void dansLaListeUnMotAIllustrerEtUnFichierIllisibleDonnentUnCadreVide() throws IOException {
        ajouter("four");
        UUID image = illustrer("loup", CLAIRE, "privee", "image_libre", "cc0_domaine_public", "x", "x", null,
                FichiersDeTest.png(20, 20)).imageId();
        QuarkusTransaction.requiringNew().run(() -> entityManager
                .createNativeQuery("delete from image_fichier where image_id = :id")
                .setParameter("id", image).executeUpdate());

        try (XWPFDocument docx = docx(exporter(WORD, "liste", preparation, "saisie", 4, List.of(), "t",
                List.of("script"), false))) {
            XWPFTable tableau = docx.getTables().get(0);
            for (XWPFTableRow rangee : tableau.getRows()) {
                assertTrue(borde(rangee.getCell(0)));
                assertEquals("", rangee.getCell(0).getText());
            }
            assertEquals(0, images(tableau));
            assertEquals(List.of("four", "loup"), lignes(docx));
        }
        try (XMLSlideShow pptx = pptx(exporter(POWERPOINT, "liste", preparation, "saisie", 4, List.of(), "t",
                List.of("script"), false))) {
            XSLFSlide page = pptx.getSlides().get(1);
            List<XSLFShape> cadres = page.getShapes().stream()
                    .filter(forme -> forme instanceof XSLFAutoShape && !(forme instanceof XSLFTextBox)).toList();
            assertEquals(2, cadres.size());
            assertTrue(cadres.stream().allMatch(cadre -> ((XSLFAutoShape) cadre).getLineColor() != null));
            assertEquals(0, imagesPptx(page));
            assertEquals(List.of("four", "loup"), textesPptx(page));
        }
    }

    @Test
    void dansLaListeUnMotExcluNAniLigneNiMention() throws IOException {
        illustrer("loup", CLAIRE, "privee", "photo_personnelle", "droits_auteur_enseignant", null, "Claire M.", null,
                FichiersDeTest.png(20, 20));
        String exclu = illustrer("renard", CLAIRE, "privee", "image_libre", "arasaac_cc_by_nc_sa", "ARASAAC",
                "Sergio Palao", null, FichiersDeTest.png(30, 20)).motPreparationId();

        apercu("liste", preparation, "saisie", 4, List.of(exclu)).statusCode(200)
                .body("pages[0].cartes.forme", contains("loup"))
                .body("credits", equalTo(List.of("Photos : Claire M.")));
        try (XWPFDocument docx = docx(exporter(WORD, "liste", preparation, "saisie", 4, List.of(exclu), "t",
                List.of("script"), false))) {
            assertEquals(1, docx.getTables().get(0).getRows().size());
            assertEquals(List.of("loup"), lignes(docx));
            assertEquals(List.of("Photos : Claire M."), pied(docx));
        }
        try (XMLSlideShow pptx = pptx(exporter(POWERPOINT, "liste", preparation, "saisie", 4, List.of(exclu), "t",
                List.of("script"), false))) {
            assertEquals(List.of("loup"), textesPptx(pptx.getSlides().get(1)));
            assertEquals(1, pptx.getPictureData().size());
            assertEquals(List.of("Photos : Claire M."), creditsPptx(pptx));
        }
    }

    @Test
    void uneListeDeHuitMotsTientSurUnePageEtSansMotRetenuIlNeResteQueTitreEtCredits() throws IOException {
        List<String> ids = new ArrayList<>();
        for (int numero = 0; numero < 8; numero++) {
            ids.add(ajouter("mot" + numero));
        }

        apercu("liste", preparation, "saisie", 1, List.of()).statusCode(200)
                .body("pages", hasSize(1))
                .body("pages[0].cartes", hasSize(8));
        try (XWPFDocument docx = docx(exporter(WORD, "liste", preparation, "saisie", 1, List.of(), "t",
                List.of("script"), false))) {
            assertEquals(1, docx.getTables().size());
            assertEquals(8, docx.getTables().get(0).getRows().size());
        }
        try (XMLSlideShow pptx = pptx(exporter(POWERPOINT, "liste", preparation, "saisie", 1, List.of(), "t",
                List.of("script"), false))) {
            assertEquals(3, pptx.getSlides().size());
        }

        apercu("liste", preparation, "saisie", 4, ids).statusCode(200).body("pages", empty());
        try (XWPFDocument docx = docx(exporter(WORD, "liste", preparation, "saisie", 4, ids, "Rien",
                List.of("script"), false))) {
            assertEquals(0, docx.getTables().size());
            assertEquals("Rien", docx.getParagraphs().get(0).getText());
        }
        try (XMLSlideShow pptx = pptx(exporter(POWERPOINT, "liste", preparation, "saisie", 4, ids, "Rien",
                List.of("script"), false))) {
            assertEquals(2, pptx.getSlides().size());
            assertEquals(List.of("Rien"), textesPptx(pptx.getSlides().get(0)));
            assertEquals(List.of("Crédits", "Aucune mention."), textesPptx(pptx.getSlides().get(1)));
        }
    }

    @Test
    void unModeleInconnuEstRefuse() {
        ajouter("loup");

        for (String modele : List.of("planches", "fiche", "", "PLANCHE")) {
            refus(apercu(modele, preparation, "saisie", 4, List.of()), 400, "requete.invalide");
            refus(exporter(WORD, modele, preparation, "saisie", 4, List.of(), "t", List.of("script"), false).then(),
                    400, "requete.invalide");
            refus(exporter(POWERPOINT, modele, preparation, "saisie", 4, List.of(), "t", List.of("script"), false)
                    .then(), 400, "requete.invalide");
        }
    }

    @Test
    void trenteMotsIllustresEnListeSExportentEnMoinsDeDixSecondesDansChaqueFormat() throws IOException {
        for (int numero = 0; numero < 30; numero++) {
            illustrer("mot" + numero, CLAIRE, "privee", "photo_personnelle", "droits_auteur_enseignant", null,
                    "Claire M.", null, FichiersDeTest.jpeg(1600 + numero, 1200));
        }

        long debut = System.nanoTime();
        Response word = exporter(WORD, "liste", preparation, "saisie", 4, List.of(), "Trente mots",
                List.of("capitales", "script", "cursive", "arial"), true);
        long millisWord = (System.nanoTime() - debut) / 1_000_000;
        debut = System.nanoTime();
        Response powerPoint = exporter(POWERPOINT, "liste", preparation, "saisie", 4, List.of(), "Trente mots",
                List.of("capitales", "script", "cursive", "arial"), true);
        long millisPowerPoint = (System.nanoTime() - debut) / 1_000_000;

        assertTrue(millisWord < 10_000, "Word en " + millisWord + " ms");
        assertTrue(millisPowerPoint < 10_000, "PowerPoint en " + millisPowerPoint + " ms");
        try (XWPFDocument docx = docx(word)) {
            assertEquals(4, docx.getTables().size());
            assertEquals(120, lignes(docx).size());
        }
        try (XMLSlideShow pptx = pptx(powerPoint)) {
            assertEquals(6, pptx.getSlides().size());
            assertEquals(30, pptx.getPictureData().size());
            assertEquals(32, zonesDeTexte(pptx.getSlides().get(1)));
        }
    }

    // --- Story 4.5, partie 3 : fiche d'activité ---

    private static final String CONSIGNE = "Colorie les fruits.";

    @Test
    void lApercuDActiviteALesPagesDesCartes() {
        List.of("loup", "four", "ours", "lapin", "chat", "vache").forEach(this::ajouter);

        String activite = apercu("activite", preparation, "saisie", 4, List.of()).statusCode(200)
                .body("pages", hasSize(2))
                .body("pages[0].cartes", hasSize(4))
                .body("pages[1].cartes", hasSize(2))
                .extract().asString();
        assertEquals(apercu("cartes", preparation, "saisie", 4, List.of()).statusCode(200).extract().asString(),
                activite);
    }

    @Test
    void lActiviteEnWordDonneParPageLeBandeauDeLaConsignePuisLaGrille() throws IOException {
        for (int numero = 0; numero < 6; numero++) {
            illustrer("mot" + numero, CLAIRE, "privee", "photo_personnelle", "droits_auteur_enseignant", null,
                    "Claire M.", null, FichiersDeTest.png(40 + numero, 30));
        }

        try (XWPFDocument docx = docx(exporter(WORD, "activite", preparation, 4, List.of(), "Fruits",
                List.of("script"), CONSIGNE))) {
            assertEquals("Fruits", docx.getParagraphs().get(0).getText());
            assertEquals(4, docx.getTables().size());
            for (int page = 0; page < 2; page++) {
                XWPFTable bandeau = docx.getTables().get(2 * page);
                assertEquals(1, bandeau.getRows().size());
                assertEquals(1, bandeau.getRow(0).getTableCells().size());
                XWPFTableCell cellule = bandeau.getRow(0).getCell(0);
                assertTrue(borde(cellule));
                assertEquals(CONSIGNE, cellule.getText());
                assertEquals("Andika", cellule.getParagraphs().get(0).getRuns().get(0).getFontFamily());
            }
            assertEquals(4, images(docx.getTables().get(1)));
            assertEquals(2, images(docx.getTables().get(3)));
            assertEquals(List.of(CONSIGNE, "mot0", "mot1", "mot2", "mot3", CONSIGNE, "mot4", "mot5"), lignes(docx));
            assertEquals(1, docx.getParagraphs().stream().filter(XWPFParagraph::isPageBreak).count());
            assertEquals(List.of("Photos : Claire M."), pied(docx));
        }
    }

    @Test
    void uneConsigneAbsenteVideOuBlancheLaisseLeBandeauEncadreEtVide() throws IOException {
        ajouter("loup");

        for (String consigne : Arrays.asList(null, "", "  \t\n ")) {
            try (XWPFDocument docx = docx(exporter(WORD, "activite", preparation, 4, List.of(), "t",
                    List.of("script"), consigne))) {
                assertEquals(2, docx.getTables().size());
                XWPFTableCell cellule = docx.getTables().get(0).getRow(0).getCell(0);
                assertTrue(borde(cellule));
                assertEquals("", cellule.getText());
            }
            try (XMLSlideShow pptx = pptx(exporter(POWERPOINT, "activite", preparation, 4, List.of(), "t",
                    List.of("script"), consigne))) {
                XSLFSlide page = pptx.getSlides().get(1);
                XSLFTextBox boite = (XSLFTextBox) page.getShapes().get(0);
                assertTrue(boite.getLineColor() != null);
                assertEquals("", boite.getText());
                assertEquals(List.of("loup"), textesPptx(page));
            }
        }
    }

    @Test
    void uneConsigneDePlusDeDeuxCentsCaracteresEstRefusee() throws IOException {
        ajouter("loup");

        for (String route : List.of(WORD, POWERPOINT)) {
            for (String modele : List.of("activite", "cartes", "liste")) {
                // La longueur est vérifiée pour tout Modèle, même ceux qui n'écrivent pas la consigne.
                refus(exporter(route, modele, preparation, 4, List.of(), "t", List.of("script"), "a".repeat(201))
                        .then(), 400, "requete.invalide");
            }
            exporter(route, "activite", preparation, 4, List.of(), "t", List.of("script"),
                    " " + "a".repeat(200) + " ").then().statusCode(200);
        }
        // Contrôles, caractères de format et séparateurs Unicode deviennent des espaces, réduites à une seule.
        try (XWPFDocument docx = docx(exporter(WORD, "activite", preparation, 4, List.of(), "t", List.of("script"),
                "​Colorie\r\n\tles  fruits‮\u0007  rouges.\u0085"))) {
            assertEquals("Colorie les fruits rouges.", docx.getTables().get(0).getRow(0).getCell(0).getText());
        }
        try (XMLSlideShow pptx = pptx(exporter(POWERPOINT, "activite", preparation, 4, List.of(), "t",
                List.of("script"), "Colorie les​ fruits."))) {
            assertEquals(List.of("Colorie les fruits.", "loup"), textesPptx(pptx.getSlides().get(1)));
        }
    }

    @Test
    void laConsigneEstSansEffetSurLesCartesEtLaListe() throws IOException {
        illustrer("loup", CLAIRE, "privee", "photo_personnelle", "droits_auteur_enseignant", null, "Claire M.", null,
                FichiersDeTest.png(40, 30));
        ajouter("four");

        for (String modele : List.of("cartes", "liste")) {
            try (XWPFDocument sans = docx(exporter(WORD, modele, preparation, 2, List.of(), "t", List.of("script"),
                    null));
                    XWPFDocument avec = docx(exporter(WORD, modele, preparation, 2, List.of(), "t",
                            List.of("script"), CONSIGNE))) {
                assertEquals(sans.getTables().size(), avec.getTables().size());
                assertEquals(lignes(sans), lignes(avec));
                assertEquals(texteDuCorps(sans), texteDuCorps(avec));
                assertFalse(texteDuCorps(avec).contains("Colorie"));
            }
            try (XMLSlideShow sans = pptx(exporter(POWERPOINT, modele, preparation, 2, List.of(), "t",
                    List.of("script"), null));
                    XMLSlideShow avec = pptx(exporter(POWERPOINT, modele, preparation, 2, List.of(), "t",
                            List.of("script"), CONSIGNE))) {
                assertEquals(sans.getSlides().size(), avec.getSlides().size());
                for (int index = 0; index < sans.getSlides().size(); index++) {
                    assertEquals(textesPptx(sans.getSlides().get(index)), textesPptx(avec.getSlides().get(index)));
                }
            }
        }
    }

    @Test
    void lActiviteEnPowerPointDonneTitreDeuxPagesEtCredits() throws IOException {
        for (int numero = 0; numero < 7; numero++) {
            illustrer("mot" + numero, CLAIRE, "privee", "photo_personnelle", "droits_auteur_enseignant", null,
                    "Claire M.", null, FichiersDeTest.png(40 + numero, 30));
        }

        try (XMLSlideShow pptx = pptx(exporter(POWERPOINT, "activite", preparation, 6, List.of(), "Fruits",
                List.of("script"), CONSIGNE))) {
            List<XSLFSlide> diapositives = pptx.getSlides();
            assertEquals(4, diapositives.size());
            assertEquals(List.of("Fruits"), textesPptx(diapositives.get(0)));
            assertEquals(List.of(CONSIGNE, "mot0", "mot1", "mot2", "mot3", "mot4", "mot5"),
                    textesPptx(diapositives.get(1)));
            assertEquals(6, imagesPptx(diapositives.get(1)));
            assertEquals(List.of(CONSIGNE, "mot6"), textesPptx(diapositives.get(2)));
            assertEquals(1, imagesPptx(diapositives.get(2)));
            assertEquals(List.of("Photos : Claire M."), creditsPptx(pptx));
        }
    }

    @Test
    void sansTitreNiMotLActiviteEnPowerPointNaQueLesCredits() throws IOException {
        String loup = ajouter("loup");

        try (XMLSlideShow pptx = pptx(exporter(POWERPOINT, "activite", preparation, 6, List.of(loup), "",
                List.of("script"), CONSIGNE))) {
            assertEquals(1, pptx.getSlides().size());
            assertEquals(List.of("Crédits", "Aucune mention."), textesPptx(pptx.getSlides().get(0)));
        }
    }

    @Test
    void leModeleActiviteAccentueEstRefuse() {
        ajouter("loup");

        refus(apercu("activité", preparation, "saisie", 4, List.of()), 400, "requete.invalide");
        for (String route : List.of(WORD, POWERPOINT)) {
            refus(exporter(route, "activité", preparation, 4, List.of(), "t", List.of("script"), CONSIGNE).then(),
                    400, "requete.invalide");
        }
    }

    // --- Story 4.5, partie 5 : planche de catégorisation ---

    @Test
    void laRangeeCompleteGardeLImageLieePuisLesTroisPremieresAutresDansLOrdreFr9() {
        Illustration loup = illustrer("loup", CLAIRE, "privee");
        UUID sens = images.sensId(loup.imageId());
        UUID autreAlbum = referentiels.album("Le loup qui voulait changer de couleur", "Orianne Lallemand");
        UUID ancienne = autreImage(sens, ZOE, "versee");
        vieillir(ancienne, 3);
        UUID recente = autreImage(sens, ZOE, "versee");
        vieillir(recente, 2);
        UUID deClaire = autreImage(sens, CLAIRE, "privee");
        vieillir(deClaire, 1);
        UUID lieeAilleurs = autreImage(sens, ZOE, "versee");
        vieillir(lieeAilleurs, 4);
        images.lien(lieeAilleurs, UUID.fromString(ZOE), autreAlbum);
        UUID deSection = autreImage(sens, ZOE, "versee");
        vieillir(deSection, 5);
        images.classer(deSection, null, List.of(), List.of("ms"));

        apercu("planche", preparation, "saisie", 4, List.of()).statusCode(200)
                .body("pages[0].cartes[0].image.id", equalTo(loup.imageId().toString()))
                .body("pages[0].cartes[0].cadreVide", nullValue())
                .body("pages[0].cartes[0].autresImages.id", contains(deSection.toString(), lieeAilleurs.toString(),
                        deClaire.toString()))
                .body("pages[0].cartes[0].autresImages[0].proprietaireId", equalTo(ZOE))
                .body("pages[0].cartes[0].autresImages[0].etat", equalTo("versee"));
    }

    @Test
    void uneImageLieeClasseeHorsDesQuatrePremieresResteLImageEtLesTroisPremieresAutresSuivent() {
        Illustration loup = illustrer("loup", CLAIRE, "privee");
        UUID sens = images.sensId(loup.imageId());
        vieillir(loup.imageId(), 10);
        List<UUID> deSection = new ArrayList<>();
        for (int jours = 1; jours <= 5; jours++) {
            UUID image = autreImage(sens, ZOE, "versee");
            vieillir(image, jours);
            images.classer(image, null, List.of(), List.of("ms"));
            deSection.add(image);
        }

        apercu("planche", preparation, "saisie", 4, List.of()).statusCode(200)
                .body("pages[0].cartes[0].image.id", equalTo(loup.imageId().toString()))
                .body("pages[0].cartes[0].autresImages.id", contains(deSection.get(0).toString(),
                        deSection.get(1).toString(), deSection.get(2).toString()));
    }

    @Test
    void sansImageLieeLaRangeePrendLesProposablesDeSonSensEtGardeSonCadreVide() {
        String four = ajouter("four");
        UUID sens = sensRetenu(four);
        UUID une = autreImage(sens, ZOE, "versee");
        vieillir(une, 1);
        UUID deux = autreImage(sens, CLAIRE, "privee");

        apercu("planche", preparation, "saisie", 4, List.of()).statusCode(200)
                .body("pages[0].cartes[0].image", nullValue())
                .body("pages[0].cartes[0].cadreVide", equalTo("a_illustrer"))
                .body("pages[0].cartes[0].autresImages.id", contains(deux.toString(), une.toString()));
    }

    @Test
    void sansLienNiProposableLaRangeeNAQueSonCadreVide() {
        String four = ajouter("four");
        autreImage(sensRetenu(four), ZOE, "privee");

        apercu("planche", preparation, "saisie", 4, List.of()).statusCode(200)
                .body("pages[0].cartes[0].image", nullValue())
                .body("pages[0].cartes[0].cadreVide", equalTo("a_illustrer"))
                .body("pages[0].cartes[0].autresImages", empty());
    }

    @Test
    void seuleLImageVerseeDUnCollegueFigureParmiLesAutres() {
        Illustration loup = illustrer("loup", CLAIRE, "privee");
        UUID sens = images.sensId(loup.imageId());
        autreImage(sens, ZOE, "privee");
        autreImage(sens, ZOE, "abandonnee");
        UUID versee = autreImage(sens, ZOE, "versee");

        apercu("planche", preparation, "saisie", 4, List.of()).statusCode(200)
                .body("pages[0].cartes[0].autresImages.id", contains(versee.toString()));
    }

    @Test
    void uneImageLieeNonProposableResteLImageEtNEntreJamaisParmiLesAutres() {
        Illustration renard = illustrer("renard", ZOE, "versee");
        UUID sens = images.sensId(renard.imageId());
        UUID autre = autreImage(sens, ZOE, "versee");
        // Zoé ne verse plus son Image : Claire la garde par son lien, retirée de la Banque.
        QuarkusTransaction.requiringNew().run(() -> entityManager
                .createNativeQuery("update image set etat = 'privee' where id = :id")
                .setParameter("id", renard.imageId()).executeUpdate());

        apercu("planche", preparation, "saisie", 4, List.of()).statusCode(200)
                .body("pages[0].cartes[0].image.id", equalTo(renard.imageId().toString()))
                .body("pages[0].cartes[0].image.aRemplacer", equalTo("retiree"))
                .body("pages[0].cartes[0].autresImages.id", contains(autre.toString()));
    }

    @Test
    void lesSensDeTousLesMotsSontLusEtChaqueRangeeGardeLesSiens() {
        Illustration loup = illustrer("loup", CLAIRE, "privee");
        Illustration four = illustrer("four", CLAIRE, "privee");
        UUID duLoup = autreImage(images.sensId(loup.imageId()), ZOE, "versee");
        UUID duFour = autreImage(images.sensId(four.imageId()), ZOE, "versee");
        String exclu = ajouter("ours");
        autreImage(sensRetenu(exclu), ZOE, "versee");

        apercu("planche", preparation, "saisie", 4, List.of(exclu)).statusCode(200)
                .body("pages[0].cartes", hasSize(2))
                .body("pages[0].cartes[0].autresImages.id", contains(duLoup.toString()))
                .body("pages[0].cartes[1].autresImages.id", contains(duFour.toString()));
    }

    @Test
    void laPlancheDeSixMotsDonneDeuxPagesDeQuatreRangeesPuisDeux() {
        List.of("ane", "four", "ours", "lapin", "galette", "chat").forEach(this::ajouter);

        for (int parPage : List.of(1, 8)) {
            apercu("planche", preparation, "saisie", parPage, List.of()).statusCode(200)
                    .body("pages", hasSize(2))
                    .body("pages[0].cartes.forme", contains("ane", "four", "ours", "lapin"))
                    .body("pages[1].cartes.forme", contains("galette", "chat"));
        }
    }

    @Test
    void lesAutresModelesNOntAucuneAutreImage() {
        Illustration loup = illustrer("loup", CLAIRE, "privee");
        autreImage(images.sensId(loup.imageId()), ZOE, "versee");

        for (String modele : List.of("cartes", "liste", "activite")) {
            apercu(modele, preparation, "saisie", 4, List.of()).statusCode(200)
                    .body("pages[0].cartes[0].image.id", equalTo(loup.imageId().toString()))
                    .body("pages[0].cartes[0].autresImages", empty());
        }
    }

    @Test
    void laPlancheEnWordDonneParPageUnTableauMotPuisQuatreImagesEtTousLesCredits() throws IOException {
        for (int numero = 0; numero < 6; numero++) {
            Illustration illustration = illustrer("mot" + numero, CLAIRE, "privee", "photo_personnelle",
                    "droits_auteur_enseignant", null, "Claire M.", null, FichiersDeTest.png(40 + numero, 30));
            if (numero == 0) {
                UUID sens = images.sensId(illustration.imageId());
                for (int autre = 0; autre < 4; autre++) {
                    pictogramme(sens);
                }
            }
        }

        Response reponse = exporter(WORD, "planche", preparation, "saisie", 8, List.of(), "Ma planche",
                List.of("script", "cursive"), false);

        try (XWPFDocument docx = docx(reponse)) {
            assertEquals("Ma planche", docx.getParagraphs().get(0).getText());
            assertEquals(2, docx.getTables().size());
            assertEquals(4, docx.getTables().get(0).getRows().size());
            assertEquals(2, docx.getTables().get(1).getRows().size());
            List<String> mots = new ArrayList<>();
            for (XWPFTable tableau : docx.getTables()) {
                for (XWPFTableRow rangee : tableau.getRows()) {
                    assertEquals(5, rangee.getTableCells().size());
                    rangee.getCell(0).getParagraphs().forEach(paragraphe -> mots.add(paragraphe.getText()));
                    for (int colonne = 1; colonne < 5; colonne++) {
                        assertEquals("", rangee.getCell(colonne).getText());
                    }
                }
            }
            assertEquals(List.of("mot0", "mot0", "mot1", "mot1", "mot2", "mot2", "mot3", "mot3", "mot4", "mot4",
                    "mot5", "mot5"), mots);
            // La première rangée : l'Image liée puis 3 pictogrammes ; les autres : leur Image liée seule.
            assertEquals(4 + 3, images(docx.getTables().get(0)));
            assertEquals(2, images(docx.getTables().get(1)));
            assertEquals(List.of(ARASAAC, "Photos : Claire M.", SA), pied(docx));
        }
    }

    @Test
    void laPlancheEnPowerPointDonneTitreDeuxPagesEtCredits() throws IOException {
        for (int numero = 0; numero < 6; numero++) {
            illustrer("mot" + numero, CLAIRE, "privee", "photo_personnelle", "droits_auteur_enseignant", null,
                    "Claire M.", null, FichiersDeTest.png(40 + numero, 30));
        }

        try (XMLSlideShow pptx = pptx(exporter(POWERPOINT, "planche", preparation, "saisie", 4, List.of(),
                "Ma planche", List.of("script"), false))) {
            List<XSLFSlide> diapositives = pptx.getSlides();
            assertEquals(4, diapositives.size());
            assertEquals(List.of("Ma planche"), textesPptx(diapositives.get(0)));
            assertEquals(List.of("mot0", "mot1", "mot2", "mot3"), textesPptx(diapositives.get(1)));
            assertEquals(List.of("mot4", "mot5"), textesPptx(diapositives.get(2)));
            assertEquals(4, imagesPptx(diapositives.get(1)));
            assertEquals(List.of("Photos : Claire M."), creditsPptx(pptx));
        }
    }

    @Test
    void lesCreditsDeLaPlancheCitentArasaacMemeSiAucuneImageLieeNeLEst() throws IOException {
        Illustration loup = illustrer("loup", CLAIRE, "privee", "photo_personnelle", "droits_auteur_enseignant",
                null, "Claire M.", null, FichiersDeTest.png(40, 30));
        UUID pictogramme = pictogramme(images.sensId(loup.imageId()));

        List<String> cartes = apercu("cartes", preparation, "saisie", 4, List.of()).statusCode(200)
                .extract().jsonPath().getList("credits", String.class);
        assertEquals(List.of("Photos : Claire M."), cartes);
        List<String> planche = apercu("planche", preparation, "saisie", 4, List.of()).statusCode(200)
                .body("pages[0].cartes[0].autresImages.id", contains(pictogramme.toString()))
                .extract().jsonPath().getList("credits", String.class);
        assertEquals(List.of(ARASAAC, "Photos : Claire M.", SA), planche);
        try (XWPFDocument docx = docx(exporter(WORD, "planche", preparation, "saisie", 4, List.of(), "t",
                List.of("script"), false))) {
            assertEquals(planche, pied(docx));
            assertEquals(2, images(docx.getTables().get(0)));
        }
        try (XMLSlideShow pptx = pptx(exporter(POWERPOINT, "planche", preparation, "saisie", 4, List.of(), "t",
                List.of("script"), false))) {
            assertEquals(planche, creditsPptx(pptx));
            assertEquals(2, imagesPptx(pptx.getSlides().get(1)));
        }
    }

    @Test
    void laPlancheNEcritRien() {
        Illustration loup = illustrer("loup", CLAIRE, "privee");
        autreImage(images.sensId(loup.imageId()), ZOE, "versee");
        Map<String, Long> avant = comptes();

        apercu("planche", preparation, "saisie", 4, List.of()).statusCode(200);
        exporter(WORD, "planche", preparation, "saisie", 4, List.of(), "t", List.of("script"), false).then()
                .statusCode(200);

        assertEquals(avant, comptes());
    }

    // --- Story 4.6, partie 1 : Fiche thématique par filtres et sélection de la Banque ---

    @Test
    void laFicheThematiqueDonneUneCarteParImageProposableDeTousLesAlbumsEtLeNomDuTheme() {
        UUID automne = referentiels.theme("automne");
        UUID hiver = referentiels.theme("hiver");
        UUID feuille = imageBanque("feuille", CLAIRE, "privee", automne, "gs");
        UUID feuilleBis = imageBanque("feuille", CLAIRE, "versee", automne, "gs");
        UUID chataigne = imageBanque("châtaigne", ZOE, "versee", automne, "gs");
        UUID album = referentiels.album("Bonhomme", "X");
        UUID dAlbum = images.image(UUID.fromString(ZOE), sens("écureuil"), "versee", "image_album",
                "usage_pedagogique_album", null, "X", album);
        images.classer(dAlbum, null, List.of(automne), List.of("gs"));
        imageBanque("gland", CLAIRE, "privee", automne, "ms");
        imageBanque("neige", CLAIRE, "privee", hiver, "gs");

        List<String> attendues = given().queryParam("provenance", "tout").queryParam("themeId", automne.toString())
                .queryParam("section", "gs").when().get("/api/images").then().statusCode(200)
                .extract().jsonPath().getList("elements.id", String.class);
        apercuSource(Map.of("filtres", Map.of("provenance", "tout", "themeId", automne.toString(), "section", "gs")),
                "cartes", "saisie", 8, null)
                .statusCode(200)
                .body("titre", equalTo("automne"))
                .body("tronquee", equalTo(false))
                .body("pages", hasSize(1))
                .body("pages[0].cartes.motPreparationId", equalTo(attendues))
                .body("pages[0].cartes.image.id", equalTo(attendues))
                .body("pages[0].cartes.forme", contains("châtaigne", "écureuil", "feuille", "feuille"))
                .body("pages[0].cartes.cadreVide", contains(nullValue(), nullValue(), nullValue(), nullValue()))
                .body("pages[0].cartes.image.reutilisable", contains(true, true, true, true))
                .body("mots.motPreparationId", equalTo(attendues))
                .body("mots.selectionne", contains(true, true, true, true));
        assertTrue(attendues.containsAll(List.of(feuille.toString(), feuilleBis.toString(), chataigne.toString(),
                dAlbum.toString())));
    }

    @Test
    void laFicheThematiqueNeMontreJamaisUneImageNonVerseeDUnCollegue() {
        UUID automne = referentiels.theme("automne");
        UUID privee = imageBanque("feuille", ZOE, "privee", automne, "gs");
        UUID versee = imageBanque("feuille", ZOE, "versee", automne, "gs");
        UUID abandonnee = imageBanque("feuille", ZOE, "abandonnee", automne, "gs");
        // Même liée par Claire, l'Image privée de Zoé n'est pas proposable.
        images.lien(privee, UUID.fromString(CLAIRE), rouleGalette);

        for (String provenance : List.of("tout", "banque", "mes-mots")) {
            List<String> ids = apercuSource(Map.of("filtres", Map.of("provenance", provenance,
                    "themeId", automne.toString(), "section", "gs")), "cartes", "saisie", 8, null)
                    .statusCode(200)
                    .extract().jsonPath().getList("pages.cartes.flatten().image.id", String.class);
            assertFalse(ids.contains(privee.toString()), provenance);
            assertFalse(ids.contains(abandonnee.toString()), provenance);
            assertEquals(provenance.equals("mes-mots") ? List.of() : List.of(versee.toString()), ids, provenance);
        }
        for (String modele : List.of("planche", "liste")) {
            apercuSource(Map.of("filtres", Map.of("provenance", "tout", "themeId", automne.toString())), modele,
                    "saisie", 4, null)
                    .statusCode(200)
                    .body("pages.cartes.flatten().image.id", contains(versee.toString()))
                    .body("pages.cartes.flatten().autresImages.flatten()", empty());
        }
    }

    @Test
    void laProvenanceMesMotsNeDonneQueLesImagesDeLEnseignant() {
        UUID privee = imageBanque("loup", CLAIRE, "privee", null, null);
        UUID versee = imageBanque("lapin", CLAIRE, "versee", null, null);
        imageBanque("loutre", ZOE, "versee", null, null);
        imageBanque("ours", CLAIRE, "abandonnee", null, null);

        apercuSource(Map.of("filtres", Map.of("provenance", "mes-mots")), "cartes", "saisie", 8, null)
                .statusCode(200)
                .body("titre", equalTo(""))
                .body("pages[0].cartes.image.id", contains(versee.toString(), privee.toString()));
    }

    @Test
    void unFiltreSansResultatNeDonneAucunePageEtUnWordAvecLeSeulTitre() throws IOException {
        imageBanque("loup", CLAIRE, "privee", null, "ms");
        Map<String, Object> filtres = Map.of("provenance", "tout", "section", "gs", "categorie", "verbe");

        apercuSource(Map.of("filtres", filtres), "cartes", "saisie", 4, null)
                .statusCode(200)
                .body("pages", empty())
                .body("mots", empty())
                .body("credits", empty())
                .body("tronquee", equalTo(false));
        try (XWPFDocument docx = docx(exporterSource("/api/fiches/export-word", Map.of("filtres", filtres),
                "cartes", "Rien", null))) {
            assertEquals("Rien", texteDuCorps(docx).strip());
            assertEquals(List.of(), pied(docx));
        }
    }

    @Test
    void auDelaDeCentImagesLaFicheThematiqueGardeLesCentPremieresDeLaBanqueEtSeDitTronquee() {
        UUID sens = sens("feuille");
        QuarkusTransaction.requiringNew().run(() -> entityManager.createNativeQuery(
                "insert into image (proprietaire_id, sens_id, type_image, licence, source, etat)"
                        + " select :proprietaire, :sens, 'image_libre', 'cc0_domaine_public', 'test', 'versee'"
                        + " from generate_series(1, 130)")
                .setParameter("proprietaire", UUID.fromString(CLAIRE))
                .setParameter("sens", sens)
                .executeUpdate());
        List<String> banque = given().queryParam("provenance", "tout").queryParam("taille", 100)
                .when().get("/api/images").then().statusCode(200).body("total", equalTo(130))
                .extract().jsonPath().getList("elements.id", String.class);

        List<String> cartes = apercuSource(Map.of("filtres", Map.of("provenance", "tout")), "cartes", "saisie", 8,
                null)
                .statusCode(200)
                .body("tronquee", equalTo(true))
                .body("mots", hasSize(100))
                .body("pages", hasSize(13))
                .extract().jsonPath().getList("pages.cartes.flatten().image.id", String.class);
        assertEquals(banque, cartes);
    }

    @Test
    void laSelectionDonneUneCarteParImageDansLOrdreRecuEtUnTitreVide() {
        UUID a = imageBanque("âne", CLAIRE, "privee", referentiels.theme("ferme"), null);
        UUID b = imageBanque("zèbre", ZOE, "versee", null, null);

        apercuSource(Map.of("imageIds", List.of(b.toString(), a.toString())), "cartes", "saisie", 4, null)
                .statusCode(200)
                .body("titre", equalTo(""))
                .body("tronquee", equalTo(false))
                .body("pages[0].cartes.image.id", contains(b.toString(), a.toString()))
                .body("pages[0].cartes.forme", contains("zèbre", "âne"))
                .body("mots.motPreparationId", contains(b.toString(), a.toString()));
        apercuSource(Map.of("imageIds", List.of(b.toString(), a.toString())), "cartes", "alphabetique", 4, null)
                .statusCode(200)
                .body("pages[0].cartes.image.id", contains(a.toString(), b.toString()));
    }

    @Test
    void uneImageDeLaSelectionNonProposableEstEcarteeSansErreur() {
        UUID mienne = imageBanque("loup", CLAIRE, "privee", null, null);
        UUID priveeDeZoe = imageBanque("lapin", ZOE, "privee", null, null);
        UUID abandonnee = imageBanque("ours", CLAIRE, "abandonnee", null, null);
        UUID supprimee = imageBanque("renard", CLAIRE, "supprimee", null, null);
        images.lien(priveeDeZoe, UUID.fromString(CLAIRE), rouleGalette);

        apercuSource(Map.of("imageIds", List.of(priveeDeZoe.toString(), mienne.toString(), abandonnee.toString(),
                supprimee.toString(), UUID.randomUUID().toString(), mienne.toString())), "cartes", "saisie", 4, null)
                .statusCode(200)
                .body("pages[0].cartes.image.id", contains(mienne.toString()))
                .body("mots.motPreparationId", contains(mienne.toString()));
    }

    @Test
    void uneSelectionVideOuFaiteDeNulsNeComptePasCommeSource() {
        illustrer("loup", CLAIRE, "privee");

        refus(apercuSource(Map.of("imageIds", List.of()), "cartes", "saisie", 4, null), 400, "requete.invalide");
        Map<String, Object> nuls = new HashMap<>();
        nuls.put("imageIds", Arrays.asList(null, null));
        refus(apercuSource(nuls, "cartes", "saisie", 4, null), 400, "requete.invalide");
        apercuSource(Map.of("preparationId", preparation.toString(), "imageIds", List.of()), "cartes", "saisie", 4,
                null)
                .statusCode(200)
                .body("titre", equalTo("Roule galette"))
                .body("pages[0].cartes.forme", contains("loup"));
    }

    @Test
    void laSelectionTrieeParCategorieSuitLaCategorieDuSens() {
        UUID verbe = imageBanque("rouler", CLAIRE, "privee", null, null, "verbe");
        UUID nom = imageBanque("zèbre", CLAIRE, "privee", null, null);

        apercuSource(Map.of("imageIds", List.of(verbe.toString(), nom.toString())), "cartes", "categorie", 4, null)
                .statusCode(200)
                .body("pages[0].cartes.image.id", contains(nom.toString(), verbe.toString()));
    }

    @Test
    void laPlancheDUneSelectionRegroupeLesImagesParSens() {
        UUID sensLoup = sens("loup");
        UUID loupUn = images.image(UUID.fromString(CLAIRE), sensLoup, "privee", new byte[] { 1 }, new byte[] { 2 });
        UUID loupDeux = images.image(UUID.fromString(ZOE), sensLoup, "versee", new byte[] { 1 }, new byte[] { 2 });
        UUID four = imageBanque("four", CLAIRE, "privee", null, null);

        apercuSource(Map.of("imageIds", List.of(loupUn.toString(), four.toString(), loupDeux.toString())), "planche",
                "saisie", 4, null)
                .statusCode(200)
                .body("pages[0].cartes", hasSize(2))
                .body("pages[0].cartes[0].image.id", equalTo(loupUn.toString()))
                .body("pages[0].cartes[0].autresImages.id", contains(loupDeux.toString()))
                .body("pages[0].cartes[1].image.id", equalTo(four.toString()))
                .body("pages[0].cartes[1].autresImages", empty());
    }

    @Test
    void retirerTousLesIdentifiantsDUneRangeeDePlancheLaRetireSeule() {
        UUID sensLoup = sens("loup");
        List<UUID> loups = new ArrayList<>();
        for (int numero = 0; numero < 3; numero++) {
            loups.add(images.image(UUID.fromString(CLAIRE), sensLoup, "privee", new byte[] { 1 }, new byte[] { 2 }));
        }
        UUID four = imageBanque("four", CLAIRE, "privee", null, null);
        List<String> selection = List.of(four.toString(), loups.get(0).toString(), loups.get(1).toString(),
                loups.get(2).toString());

        var avant = apercuSource(Map.of("imageIds", selection), "planche", "saisie", 4, null)
                .statusCode(200)
                .body("pages[0].cartes", hasSize(2))
                .extract().jsonPath();
        // Le front retire une rangée en envoyant tous ses identifiants : l'Image puis les autres Images.
        List<String> rangee = new ArrayList<>();
        rangee.add(avant.getString("pages[0].cartes[1].image.id"));
        rangee.addAll(avant.getList("pages[0].cartes[1].autresImages.id", String.class));
        assertEquals(loups.stream().map(UUID::toString).toList(), rangee);

        apercuSource(Map.of("imageIds", selection), "planche", "saisie", 4, rangee)
                .statusCode(200)
                .body("pages[0].cartes", hasSize(1))
                .body("pages[0].cartes[0].image.id", equalTo(four.toString()))
                .body("pages[0].cartes[0].autresImages", empty())
                .body("mots.selectionne", contains(true, false, false, false));
    }

    @Test
    void leFiltreCategorieNeGardeQueLesImagesDeCetteCategorie() {
        imageBanque("pomme", CLAIRE, "privee", null, null);
        UUID verbe = imageBanque("courir", ZOE, "versee", null, null, "verbe");

        apercuSource(Map.of("filtres", Map.of("provenance", "tout", "categorie", "verbe")), "cartes", "saisie", 4,
                null)
                .statusCode(200)
                .body("pages[0].cartes.image.id", contains(verbe.toString()))
                .body("pages[0].cartes.forme", contains("courir"));
    }

    @Test
    void sousMesMotsLaSectionCompteAussiCelleDUneDeMesPreparationsQuiUtiliseLImage() {
        UUID cocheeGs = imageBanque("loup", CLAIRE, "privee", null, "gs");
        UUID lieeEnGs = imageBanque("lapin", CLAIRE, "privee", null, "ms");
        images.lien(lieeEnGs, UUID.fromString(CLAIRE), rouleGalette, "gs");
        UUID lieeParZoe = imageBanque("ours", CLAIRE, "privee", null, "ms");
        images.lien(lieeParZoe, UUID.fromString(ZOE), rouleGalette, "gs");

        apercuSource(Map.of("filtres", Map.of("provenance", "mes-mots", "section", "gs")), "cartes", "saisie", 4,
                null)
                .statusCode(200)
                .body("pages[0].cartes.image.id", contains(lieeEnGs.toString(), cocheeGs.toString()));
    }

    @Test
    void leRetraitDUneImageDeLaSourceRetireSaCarte() {
        UUID loup = imageBanque("loup", CLAIRE, "privee", null, null);
        UUID lapin = imageBanque("lapin", CLAIRE, "privee", null, null);

        apercuSource(Map.of("filtres", Map.of("provenance", "mes-mots")), "cartes", "saisie", 4,
                List.of(lapin.toString()))
                .statusCode(200)
                .body("pages[0].cartes.image.id", contains(loup.toString()))
                .body("mots.selectionne", contains(false, true));
        apercuSource(Map.of("imageIds", List.of(loup.toString(), lapin.toString())), "cartes", "saisie", 4,
                List.of(loup.toString()))
                .statusCode(200)
                .body("pages[0].cartes.image.id", contains(lapin.toString()));
    }

    @Test
    void laPlancheThematiqueRegroupeLesImagesDUnMemeSensParQuatre() {
        UUID sens = sens("loup");
        List<UUID> loups = new ArrayList<>();
        for (int jours = 0; jours < 5; jours++) {
            UUID image = images.image(UUID.fromString(CLAIRE), sens, "privee", new byte[] { 1 }, new byte[] { 2 });
            vieillir(image, jours);
            loups.add(image);
        }
        UUID four = imageBanque("four", CLAIRE, "privee", null, null);

        apercuSource(Map.of("filtres", Map.of("provenance", "mes-mots")), "planche", "saisie", 4, null)
                .statusCode(200)
                .body("pages", hasSize(1))
                .body("pages[0].cartes", hasSize(3))
                .body("pages[0].cartes[0].forme", equalTo("four"))
                .body("pages[0].cartes[0].image.id", equalTo(four.toString()))
                .body("pages[0].cartes[0].autresImages", empty())
                .body("pages[0].cartes[1].motPreparationId", equalTo(loups.get(0).toString()))
                .body("pages[0].cartes[1].image.id", equalTo(loups.get(0).toString()))
                .body("pages[0].cartes[1].autresImages.id", contains(loups.get(1).toString(),
                        loups.get(2).toString(), loups.get(3).toString()))
                .body("pages[0].cartes[2].image.id", equalTo(loups.get(4).toString()))
                .body("pages[0].cartes[2].autresImages", empty());
    }

    @Test
    void uneFicheThematiqueOuUneSelectionExporteeRespecteModeleEcrituresTitreEtCredits() throws IOException {
        UUID automne = referentiels.theme("automne");
        UUID feuille = images.image(UUID.fromString(ZOE), sens("feuille"), "versee", "image_libre",
                "arasaac_cc_by_nc_sa", "ARASAAC", "Sergio Palao", null);
        UUID four = images.image(UUID.fromString(CLAIRE), sens("four"), "privee", "photo_personnelle",
                "droits_auteur_enseignant", null, "Claire M.", null);
        for (UUID image : List.of(feuille, four)) {
            byte[] fichier = FichiersDeTest.png(30, 30);
            images.fichier(image, fichier, fichier, "image/png", 30, 30);
            images.classer(image, null, List.of(automne), List.of("gs"));
        }
        Map<String, Object> filtres = Map.of("filtres", Map.of("provenance", "tout", "themeId", automne.toString()));

        try (XWPFDocument docx = docx(exporterSource("/api/fiches/export-word", filtres, "cartes", "automne",
                null))) {
            assertEquals("automne", docx.getParagraphs().get(0).getText());
            assertEquals(2, images(docx.getTables().get(0)));
            assertEquals(List.of("feuille", "feuille", "four", "four"), lignes(docx));
            assertEquals(List.of("Andika", "Playwrite FR Moderne"), polices(docx));
            assertEquals(List.of(ARASAAC, "Photos : Claire M.", SA), pied(docx));
        }
        try (XMLSlideShow pptx = pptx(exporterSource("/api/fiches/export-powerpoint",
                Map.of("imageIds", List.of(four.toString(), feuille.toString())), "liste", "Ma sélection", null))) {
            List<XSLFSlide> diapositives = pptx.getSlides();
            assertEquals(3, diapositives.size());
            assertEquals(List.of("Ma sélection"), textesPptx(diapositives.get(0)));
            assertEquals(List.of("four", "four", "feuille", "feuille"), textesPptx(diapositives.get(1)));
            assertEquals(2, imagesPptx(diapositives.get(1)));
            assertEquals(List.of(ARASAAC, "Photos : Claire M.", SA), creditsPptx(pptx));
        }
    }

    @Test
    void ilFautExactementUneSourceValide() {
        UUID automne = referentiels.theme("automne");
        Map<String, Object> filtres = Map.of("provenance", "tout", "themeId", automne.toString());
        refus(apercuSource(Map.of("preparationId", preparation.toString(), "filtres", filtres), "cartes", "saisie", 4,
                null), 400, "requete.invalide");
        refus(apercuSource(Map.of("preparationId", preparation.toString(), "imageIds",
                List.of(UUID.randomUUID().toString())), "cartes", "saisie", 4, null), 400, "requete.invalide");
        refus(apercuSource(Map.of("filtres", filtres, "imageIds", List.of(UUID.randomUUID().toString())), "cartes",
                "saisie", 4, null), 400, "requete.invalide");
        refus(apercuSource(Map.of(), "cartes", "saisie", 4, null), 400, "requete.invalide");
        List<String> centUne = new ArrayList<>();
        for (int numero = 0; numero < 101; numero++) {
            centUne.add(UUID.randomUUID().toString());
        }
        refus(apercuSource(Map.of("imageIds", centUne), "cartes", "saisie", 4, null), 400, "requete.invalide");
        apercuSource(Map.of("imageIds", centUne.subList(0, 100)), "cartes", "saisie", 4, null).statusCode(200);
        // Nuls et doublons ne comptent pas dans la limite : 100 identifiants distincts passent.
        List<String> avecDoublonsEtNuls = new ArrayList<>(centUne.subList(0, 100));
        avecDoublonsEtNuls.add(centUne.get(0));
        avecDoublonsEtNuls.add(null);
        Map<String, Object> distincts = new HashMap<>();
        distincts.put("imageIds", avecDoublonsEtNuls);
        apercuSource(distincts, "cartes", "saisie", 4, null).statusCode(200);
        refus(apercuSource(Map.of("filtres", Map.of()), "cartes", "saisie", 4, null), 400, "requete.invalide");
        for (Map<String, Object> invalide : List.<Map<String, Object>>of(
                Map.of("provenance", "toutes"),
                Map.of("provenance", "tout", "themeId", UUID.randomUUID().toString()),
                Map.of("provenance", "tout", "section", "cp"),
                Map.of("provenance", "tout", "categorie", "pronom"))) {
            refus(apercuSource(Map.of("filtres", invalide), "cartes", "saisie", 4, null), 400, "requete.invalide");
        }
        refus(given().contentType(ContentType.JSON).body(Map.of("tri", "saisie", "cartesParPage", 4,
                "ecritures", List.of("script"), "afficherArticle", false, "filtres", filtres, "imageIds",
                List.of(UUID.randomUUID().toString())))
                .when().post("/api/fiches/export-word").then(), 400, "requete.invalide");
        refus(given().contentType(ContentType.JSON).body(Map.of("tri", "saisie", "cartesParPage", 4,
                "ecritures", List.of("script"), "afficherArticle", false))
                .when().post("/api/fiches/export-powerpoint").then(), 400, "requete.invalide");
    }

    @Test
    void laFicheDePreparationResteInchangeeEtNonTronquee() {
        illustrer("loup", CLAIRE, "privee");

        apercu(preparation, "saisie", 4, List.of())
                .statusCode(200)
                .body("titre", equalTo("Roule galette"))
                .body("tronquee", equalTo(false))
                .body("pages[0].cartes.forme", contains("loup"));
    }

    @Test
    void lesNouvellesSourcesNEcriventRien() {
        UUID loup = imageBanque("loup", CLAIRE, "privee", referentiels.theme("automne"), "gs");
        Map<String, Long> avant = comptes();

        apercuSource(Map.of("filtres", Map.of("provenance", "tout")), "planche", "saisie", 4, null).statusCode(200);
        exporterSource("/api/fiches/export-word", Map.of("imageIds", List.of(loup.toString())), "cartes", "t",
                null).then().statusCode(200);

        assertEquals(avant, comptes());
    }

    /** Sens « nom » du Mot de cette forme, créés au besoin. */
    private UUID sens(String forme) {
        MotVue mot = QuarkusTransaction.requiringNew().call(() -> lexique.obtenirOuCreerMot(forme));
        return QuarkusTransaction.requiringNew().call(() -> lexique.obtenirOuCreerSens(mot.id(), forme, "nom")).id();
    }

    /** Image de la Banque de ce Mot (Sens « nom »), sans lien, classée dans ce Thème et cette Section s'ils sont donnés. */
    private UUID imageBanque(String forme, String proprietaire, String etat, UUID theme, String section) {
        return imageBanque(forme, proprietaire, etat, theme, section, "nom");
    }

    /** Image de la Banque de ce Mot, dans son Sens de cette catégorie, comme {@link #imageBanque}. */
    private UUID imageBanque(String forme, String proprietaire, String etat, UUID theme, String section,
            String categorie) {
        MotVue mot = QuarkusTransaction.requiringNew().call(() -> lexique.obtenirOuCreerMot(forme));
        UUID sens = QuarkusTransaction.requiringNew()
                .call(() -> lexique.obtenirOuCreerSens(mot.id(), forme, categorie)).id();
        UUID image = images.image(UUID.fromString(proprietaire), sens, etat, new byte[] { 1 }, new byte[] { 2 });
        if (theme != null || section != null) {
            images.classer(image, null, theme == null ? List.of() : List.of(theme),
                    section == null ? List.of() : List.of(section));
        }
        return image;
    }

    /** Aperçu depuis cette source (champs {@code preparationId}, {@code filtres}, {@code imageIds}). */
    private static ValidatableResponse apercuSource(Map<String, Object> source, String modele, String tri,
            Integer cartesParPage, List<String> exclus) {
        Map<String, Object> corps = new HashMap<>(source);
        corps.put("modele", modele);
        corps.put("tri", tri);
        corps.put("cartesParPage", cartesParPage);
        corps.put("motsExclus", exclus);
        return given().contentType(ContentType.JSON).body(corps).when().post("/api/fiches/apercu").then();
    }

    /** Export par cette route depuis cette source, Écritures script et cursive, sans article. */
    private static Response exporterSource(String route, Map<String, Object> source, String modele, String titre,
            List<String> exclus) {
        Map<String, Object> corps = new HashMap<>(source);
        corps.put("modele", modele);
        corps.put("tri", "saisie");
        corps.put("cartesParPage", 4);
        corps.put("motsExclus", exclus);
        corps.put("titre", titre);
        corps.put("ecritures", List.of("script", "cursive"));
        corps.put("afficherArticle", false);
        return given().contentType(ContentType.JSON).body(corps).when().post(route);
    }

    /** Insère une autre Image dans ce Sens, de ce propriétaire et à cet état, sans lien. */
    private UUID autreImage(UUID sens, String proprietaire, String etat) {
        return images.image(UUID.fromString(proprietaire), sens, etat, new byte[] { 1 }, new byte[] { 2 });
    }

    /** Insère un pictogramme ARASAAC versé par Zoé dans ce Sens, avec un vrai fichier PNG. */
    private UUID pictogramme(UUID sens) {
        UUID image = images.image(UUID.fromString(ZOE), sens, "versee", "image_libre", "arasaac_cc_by_nc_sa",
                "ARASAAC", "Sergio Palao", null);
        byte[] fichier = FichiersDeTest.png(30, 30);
        images.fichier(image, fichier, fichier, "image/png", 30, 30);
        return image;
    }

    /** Recule la date de création de l'Image de ce nombre de jours. */
    private void vieillir(UUID image, int jours) {
        QuarkusTransaction.requiringNew().run(() -> entityManager
                .createNativeQuery("update image set cree_le = now() - make_interval(days => :jours) where id = :id")
                .setParameter("jours", jours)
                .setParameter("id", image)
                .executeUpdate());
    }

    /** Sens retenu du Mot de Préparation. */
    private UUID sensRetenu(String motPreparationId) {
        return QuarkusTransaction.requiringNew().call(() -> (UUID) entityManager.createNativeQuery(
                "select sens_id from sens_retenu where preparation_mot_id = :id")
                .setParameter("id", UUID.fromString(motPreparationId))
                .getSingleResult());
    }

    /** Texte des paragraphes et des tableaux du corps, dans l'ordre du document. */
    private static String texteDuCorps(XWPFDocument docx) {
        StringBuilder texte = new StringBuilder();
        docx.getBodyElements().forEach(element -> {
            if (element instanceof XWPFParagraph paragraphe) {
                texte.append(paragraphe.getText()).append('\n');
            } else if (element instanceof XWPFTable tableau) {
                texte.append(tableau.getText()).append('\n');
            }
        });
        return texte.toString();
    }

    private static long imagesPptx(XSLFSlide diapositive) {
        return diapositive.getShapes().stream().filter(XSLFPictureShape.class::isInstance).count();
    }

    // --- Outils de l'export ---

    private static Response exporter(UUID preparationId, String tri, Integer cartesParPage, List<String> motsExclus,
            String titre, List<String> ecritures, boolean afficherArticle) {
        return exporter("/api/fiches/export-word", preparationId, tri, cartesParPage, motsExclus, titre, ecritures,
                afficherArticle);
    }

    private static Response exporterPowerPoint(UUID preparationId, String tri, Integer cartesParPage,
            List<String> motsExclus, String titre, List<String> ecritures, boolean afficherArticle) {
        return exporter("/api/fiches/export-powerpoint", preparationId, tri, cartesParPage, motsExclus, titre,
                ecritures, afficherArticle);
    }

    private static Response exporter(String route, UUID preparationId, String tri, Integer cartesParPage,
            List<String> motsExclus, String titre, List<String> ecritures, boolean afficherArticle) {
        return exporter(route, null, preparationId, tri, cartesParPage, motsExclus, titre, ecritures, afficherArticle);
    }

    /** Export par cette route avec ce Modèle ; {@code null} : sans le champ {@code modele}. */
    private static Response exporter(String route, String modele, UUID preparationId, String tri,
            Integer cartesParPage, List<String> motsExclus, String titre, List<String> ecritures,
            boolean afficherArticle) {
        return given().contentType(ContentType.JSON)
                .body(corps(modele, preparationId, tri, cartesParPage, motsExclus, titre, ecritures, afficherArticle))
                .when().post(route);
    }

    /** Export par cette route avec ce Modèle et cette consigne ({@code null} : champ {@code consigne} absent). */
    private static Response exporter(String route, String modele, UUID preparationId, Integer cartesParPage,
            List<String> motsExclus, String titre, List<String> ecritures, String consigne) {
        Map<String, Object> corps = corps(modele, preparationId, "saisie", cartesParPage, motsExclus, titre,
                ecritures, false);
        if (consigne != null) {
            corps.put("consigne", consigne);
        }
        return given().contentType(ContentType.JSON).body(corps).when().post(route);
    }

    private static Map<String, Object> corps(String modele, UUID preparationId, String tri, Integer cartesParPage,
            List<String> motsExclus, String titre, List<String> ecritures, boolean afficherArticle) {
        Map<String, Object> corps = new HashMap<>();
        if (modele != null) {
            corps.put("modele", modele);
        }
        corps.put("preparationId", preparationId == null ? null : preparationId.toString());
        corps.put("tri", tri);
        corps.put("cartesParPage", cartesParPage);
        corps.put("motsExclus", motsExclus);
        corps.put("titre", titre);
        corps.put("ecritures", ecritures);
        corps.put("afficherArticle", afficherArticle);
        return corps;
    }

    private static XMLSlideShow pptx(Response reponse) throws IOException {
        return new XMLSlideShow(new ByteArrayInputStream(reponse.then().statusCode(200).extract().asByteArray()));
    }

    /** Textes des paragraphes non vides des zones de texte d'une diapositive (légendes des cadres exclues). */
    private static List<String> textesPptx(XSLFSlide diapositive) {
        return diapositive.getShapes().stream().filter(XSLFTextBox.class::isInstance)
                .flatMap(forme -> ((XSLFTextBox) forme).getTextParagraphs().stream())
                .map(XSLFTextParagraph::getText).filter(texte -> !texte.isEmpty()).toList();
    }

    private static List<String> policesPptx(XSLFSlide diapositive) {
        return diapositive.getShapes().stream().filter(XSLFTextBox.class::isInstance)
                .flatMap(forme -> ((XSLFTextBox) forme).getTextParagraphs().stream())
                .flatMap(paragraphe -> paragraphe.getTextRuns().stream()).map(XSLFTextRun::getFontFamily).toList();
    }

    private static long zonesDeTexte(XSLFSlide diapositive) {
        return diapositive.getShapes().stream().filter(XSLFTextBox.class::isInstance).count();
    }

    /** Mentions de la diapositive finale de crédits, sans son titre. */
    private static List<String> creditsPptx(XMLSlideShow pptx) {
        List<String> textes = textesPptx(pptx.getSlides().get(pptx.getSlides().size() - 1));
        assertEquals("Crédits", textes.get(0));
        return textes.subList(1, textes.size());
    }

    private static List<String> policesIntegrees(XMLSlideShow pptx) {
        return XSLFFontInfo.getFonts(pptx).stream().map(XSLFFontInfo::getTypeface).toList();
    }

    private static XWPFDocument docx(Response reponse) throws IOException {
        return new XWPFDocument(new ByteArrayInputStream(reponse.then().statusCode(200).extract().asByteArray()));
    }

    /** Nombre d'images placées dans les cellules du tableau. */
    private static int images(XWPFTable tableau) {
        int nombre = 0;
        for (XWPFTableRow rangee : tableau.getRows()) {
            for (XWPFTableCell cellule : rangee.getTableCells()) {
                for (XWPFParagraph paragraphe : cellule.getParagraphs()) {
                    for (XWPFRun run : paragraphe.getRuns()) {
                        nombre += run.getEmbeddedPictures().size();
                    }
                }
            }
        }
        return nombre;
    }

    /** Textes des lignes d'Écriture de toutes les cartes, dans l'ordre du document (légendes exclues). */
    private static List<String> lignes(XWPFDocument docx) {
        List<String> lignes = new ArrayList<>();
        for (XWPFTable tableau : docx.getTables()) {
            for (XWPFTableRow rangee : tableau.getRows()) {
                for (XWPFTableCell cellule : rangee.getTableCells()) {
                    for (XWPFParagraph paragraphe : cellule.getParagraphs()) {
                        String texte = paragraphe.getText();
                        if (!texte.isEmpty() && !texte.equals("image supprimée")) {
                            lignes.add(texte);
                        }
                    }
                }
            }
        }
        return lignes;
    }

    /** Polices des lignes de la première cellule de texte. */
    private static List<String> polices(XWPFDocument docx) {
        List<String> polices = new ArrayList<>();
        XWPFTableCell texte = docx.getTables().get(0).getRow(1).getCell(0);
        texte.getParagraphs().forEach(paragraphe -> paragraphe.getRuns()
                .forEach(run -> polices.add(run.getFontFamily())));
        return polices;
    }

    private static List<String> pied(XWPFDocument docx) {
        return docx.getFooterList().stream().flatMap(pied -> pied.getParagraphs().stream())
                .map(XWPFParagraph::getText).filter(texte -> !texte.isEmpty()).toList();
    }

    private static boolean borde(XWPFTableCell cellule) {
        var proprietes = cellule.getCTTc().getTcPr();
        return proprietes != null && proprietes.isSetTcBorders() && proprietes.getTcBorders().isSetTop()
                && proprietes.getTcBorders().isSetBottom() && proprietes.getTcBorders().isSetLeft()
                && proprietes.getTcBorders().isSetRight();
    }

    private static Map<String, byte[]> parties(byte[] docx) throws IOException {
        Map<String, byte[]> parties = new HashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(docx))) {
            for (ZipEntry entree = zip.getNextEntry(); entree != null; entree = zip.getNextEntry()) {
                parties.put(entree.getName(), zip.readAllBytes());
            }
        }
        return parties;
    }

    private static byte[] ressource(String chemin) {
        try (InputStream entree = Thread.currentThread().getContextClassLoader().getResourceAsStream(chemin)) {
            return entree.readAllBytes();
        } catch (IOException erreur) {
            throw new UncheckedIOException(erreur);
        }
    }

    /** Police démasquée par la clé GUID (ECMA-376 § 17.8.1), écrite indépendamment de l'implémentation. */
    private static byte[] demasquer(byte[] masquee, String cle) {
        String hexa = cle.replaceAll("[{}-]", "");
        byte[] police = masquee.clone();
        for (int index = 0; index < 32; index++) {
            int octet = 15 - index % 16;
            police[index] ^= (byte) Integer.parseInt(hexa.substring(2 * octet, 2 * octet + 2), 16);
        }
        return police;
    }

    /**
     * Ajoute le Mot à la Préparation de Claire, illustré par une Image de ce propriétaire, à cet état et avec cette
     * Carte d'identité et ce fichier PNG ou JPEG (réutilisée) ; renvoie l'identifiant du Mot de Préparation et celui de
     * l'Image.
     */
    private Illustration illustrer(String forme, String proprietaire, String etat, String typeImage, String licence,
            String source, String auteur, UUID albumId, byte[] fichier) {
        MotVue mot = QuarkusTransaction.requiringNew().call(() -> lexique.obtenirOuCreerMot(forme));
        UUID sens = QuarkusTransaction.requiringNew()
                .call(() -> lexique.obtenirOuCreerSens(mot.id(), forme, "nom")).id();
        UUID image = images.image(UUID.fromString(proprietaire), sens, etat, typeImage, licence, source, auteur,
                albumId);
        boolean png = fichier[0] == (byte) 0x89;
        BufferedImage decode = FichiersDeTest.lire(fichier);
        images.fichier(image, fichier, fichier, png ? "image/png" : "image/jpeg", decode.getWidth(),
                decode.getHeight());
        String motPreparationId = given().contentType(ContentType.JSON)
                .body(Map.of("motId", mot.id().toString(), "imageId", image.toString()))
                .when().post("/api/preparations/" + preparation + "/mots/reutilisation")
                .then().statusCode(201).extract().path("id");
        return new Illustration(motPreparationId, image);
    }

    // --- Outils ---

    private static void refus(ValidatableResponse reponse, int statut, String code) {
        reponse.statusCode(statut)
                .contentType(ProblemeDto.MEDIA_TYPE)
                .body("code", equalTo(code));
    }

    private static ValidatableResponse apercu(UUID preparationId, String tri, Integer cartesParPage,
            List<String> motsExclus) {
        return apercu(null, preparationId, tri, cartesParPage, motsExclus);
    }

    /** Aperçu avec ce Modèle ; {@code null} : sans le champ {@code modele}. */
    private static ValidatableResponse apercu(String modele, UUID preparationId, String tri, Integer cartesParPage,
            List<String> motsExclus) {
        Map<String, Object> corps = new HashMap<>();
        if (modele != null) {
            corps.put("modele", modele);
        }
        corps.put("preparationId", preparationId == null ? null : preparationId.toString());
        corps.put("tri", tri);
        corps.put("cartesParPage", cartesParPage);
        corps.put("motsExclus", motsExclus);
        return given().contentType(ContentType.JSON).body(corps)
                .when().post("/api/fiches/apercu")
                .then();
    }

    /** Ajoute le Mot à la Préparation de Claire, Sens « à compléter », sans Image ; renvoie son identifiant. */
    private String ajouter(String saisie) {
        return given().contentType(ContentType.JSON).body(Map.of("saisie", saisie))
                .when().post("/api/preparations/" + preparation + "/mots")
                .then().statusCode(201).extract().path("id");
    }

    /**
     * Ajoute le Mot à la Préparation de Claire, illustré par une Image de ce propriétaire à cet état (réutilisée) ;
     * renvoie l'identifiant du Mot de Préparation et celui de l'Image.
     */
    private Illustration illustrer(String forme, String proprietaire, String etat) {
        MotVue mot = QuarkusTransaction.requiringNew().call(() -> lexique.obtenirOuCreerMot(forme));
        UUID sens = QuarkusTransaction.requiringNew()
                .call(() -> lexique.obtenirOuCreerSens(mot.id(), forme, "nom")).id();
        UUID image = images.image(UUID.fromString(proprietaire), sens, etat, new byte[] { 1 }, new byte[] { 2 });
        String motPreparationId = given().contentType(ContentType.JSON)
                .body(Map.of("motId", mot.id().toString(), "imageId", image.toString()))
                .when().post("/api/preparations/" + preparation + "/mots/reutilisation")
                .then().statusCode(201).extract().path("id");
        return new Illustration(motPreparationId, image);
    }

    /** Mot de Préparation illustré et Image qui l'illustre. */
    private record Illustration(String motPreparationId, UUID imageId) {
    }

    private UUID preparation(String proprietaire) {
        return QuarkusTransaction.requiringNew().call(() -> (UUID) entityManager.createNativeQuery(
                "insert into preparation (proprietaire_id, album_id, section) values (:proprietaire, :album, 'ms')"
                        + " returning id")
                .setParameter("proprietaire", UUID.fromString(proprietaire))
                .setParameter("album", rouleGalette)
                .getSingleResult());
    }

    private Map<String, Long> comptes() {
        Map<String, Long> comptes = new HashMap<>();
        TABLES.forEach(table -> comptes.put(table, QuarkusTransaction.requiringNew()
                .call(() -> ((Number) entityManager.createNativeQuery("select count(*) from " + table)
                        .getSingleResult()).longValue())));
        return comptes;
    }
}
