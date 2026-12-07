package fr.corpusmots.fiches.api;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.corpusmots.commun.api.EnseignantsDeTest;
import fr.corpusmots.commun.api.ProblemeDto;
import fr.corpusmots.fiches.service.HistoriqueEnEchec;
import fr.corpusmots.fiches.service.HistoriqueFiches;
import fr.corpusmots.referentiels.api.ReferentielsDeTest;
import fr.corpusmots.vocabulaire.api.ImagesDeTest;
import fr.corpusmots.vocabulaire.service.FichierImageVue;
import fr.corpusmots.vocabulaire.service.FichiersDeTest;
import fr.corpusmots.vocabulaire.service.FichiersImages;
import fr.corpusmots.vocabulaire.service.Lexique;
import fr.corpusmots.vocabulaire.service.MotVue;
import fr.corpusmots.vocabulaire.service.UsageFichierImage;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Historique des Fiches (story 4.7, partie 1) : enregistrement après chaque export réussi, doublon, {@code GET /fiches}
 * et source rendue indisponible par la suppression d'une Préparation ou d'un Thème. Une ligne de test par ligne de la
 * matrice de la spec, avec une collègue (Zoé).
 */
@QuarkusTest
@TestSecurity(user = HistoriqueFichesResourceTest.CLAIRE)
@OidcSecurity(claims = @Claim(key = "sub", value = HistoriqueFichesResourceTest.CLAIRE))
class HistoriqueFichesResourceTest {

    static final String CLAIRE = "0190f0a0-0000-7000-8000-000000000971";
    static final String ZOE = "0190f0a0-0000-7000-8000-000000000972";

    private static final String WORD = "/api/fiches/export-word";
    private static final String POWERPOINT = "/api/fiches/export-powerpoint";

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
    UUID loup;

    @BeforeEach
    void donnees() {
        enseignants.seulsActifs(CLAIRE, ZOE);
        images.effacer();
        QuarkusTransaction.requiringNew().run(() -> {
            entityManager.createNativeQuery("delete from fiche").executeUpdate();
            entityManager.createNativeQuery("delete from sens_retenu").executeUpdate();
            entityManager.createNativeQuery("delete from preparation").executeUpdate();
            entityManager.createNativeQuery("delete from sens").executeUpdate();
            entityManager.createNativeQuery("delete from mot").executeUpdate();
        });
        referentiels.effacer();
        ObservateurSuppressionEnEchec.echouer = false;
        rouleGalette = referentiels.album("Roule galette", "Natha Caputo");
        loup = preparation(CLAIRE, "Loup");
    }

    @AfterEach
    void retablir() {
        ObservateurSuppressionEnEchec.echouer = false;
    }

    // --- Enregistrement ---

    @Test
    void lExportWordDUnePreparationEnregistreSaSourceEtSesReglages() {
        String four = illustrer(loup, "four");
        illustrer(loup, "galette");
        Map<String, Object> corps = reglages(Map.of("preparationId", loup.toString()), "activite");
        corps.put("titre", "  Le loup  ");
        corps.put("ecritures", List.of("cursive", "capitales", "cursive"));
        corps.put("afficherArticle", true);
        corps.put("tri", "alphabetique");
        corps.put("cartesParPage", 6);
        corps.put("consigne", " Entoure\nle loup ");
        corps.put("motsExclus", List.of(four));

        exporter(WORD, corps).statusCode(200);

        historique()
                .body("", hasSize(1))
                .body("[0].id", notNullValue())
                .body("[0].titre", equalTo("Le loup"))
                .body("[0].modele", equalTo("activite"))
                .body("[0].ecritures", contains("capitales", "cursive"))
                .body("[0].afficherArticle", equalTo(true))
                .body("[0].tri", equalTo("alphabetique"))
                .body("[0].cartesParPage", equalTo(6))
                .body("[0].consigne", equalTo("Entoure le loup"))
                .body("[0].source.type", equalTo("preparation"))
                .body("[0].source.preparationId", equalTo(loup.toString()))
                .body("[0].source.filtres", nullValue())
                .body("[0].source.imageIds", nullValue())
                .body("[0].source.libelle", equalTo("Loup"))
                .body("[0].sourceDisponible", equalTo(true))
                .body("[0].exporteeLe", notNullValue())
                .body("[0]", not(hasKey("motsExclus")));
        assertEquals(1L, nombre("select count(*) from fiche where enseignant_id = '" + CLAIRE + "'"));
    }

    @Test
    void uneFicheDePreparationSansNomPrendLeTitreDeLAlbumPourLibelle() {
        UUID sansNom = preparation(CLAIRE, null);

        exporter(WORD, reglages(Map.of("preparationId", sansNom.toString()), "cartes")).statusCode(200);

        historique().body("[0].source.libelle", equalTo("Roule galette"));
    }

    @Test
    void lExportPowerPointDUneFicheThematiqueEnregistreSesFiltresEtLeNomDuTheme() {
        UUID automne = referentiels.theme("automne");
        imageBanque("feuille", CLAIRE, automne, "gs");
        Map<String, Object> filtres = new HashMap<>();
        filtres.put("provenance", "tout");
        filtres.put("themeId", automne.toString());
        filtres.put("section", "gs");

        exporter(POWERPOINT, reglages(Map.of("filtres", filtres), "liste")).statusCode(200);

        historique()
                .body("", hasSize(1))
                .body("[0].modele", equalTo("liste"))
                .body("[0].source.type", equalTo("filtres"))
                .body("[0].source.preparationId", nullValue())
                .body("[0].source.filtres.provenance", equalTo("tout"))
                .body("[0].source.filtres.themeId", equalTo(automne.toString()))
                .body("[0].source.filtres.section", equalTo("gs"))
                .body("[0].source.filtres.categorie", nullValue())
                .body("[0].source.imageIds", nullValue())
                .body("[0].source.libelle", equalTo("automne"));
    }

    @Test
    void desFiltresSansThemeNOntPasDeLibelle() {
        exporter(WORD, reglages(Map.of("filtres", Map.of("provenance", "mes-mots", "categorie", "verbe")), "cartes"))
                .statusCode(200);

        historique()
                .body("[0].source.filtres.provenance", equalTo("mes-mots"))
                .body("[0].source.filtres.themeId", nullValue())
                .body("[0].source.filtres.categorie", equalTo("verbe"))
                .body("[0].source.libelle", nullValue());
    }

    @Test
    void lExportDUneSelectionEnregistreSesImagesDansLOrdreRecu() {
        UUID a = imageBanque("arbre", CLAIRE, null, null);
        UUID b = imageBanque("biche", CLAIRE, null, null);

        Map<String, Object> corps = reglages(Map.of("imageIds", List.of(b.toString(), a.toString(), b.toString())),
                "cartes");
        corps.put("titre", null);
        exporter(WORD, corps).statusCode(200);

        historique()
                .body("", hasSize(1))
                .body("[0].source.type", equalTo("selection"))
                .body("[0].source.imageIds", contains(b.toString(), a.toString()))
                .body("[0].source.preparationId", nullValue())
                .body("[0].source.filtres", nullValue())
                .body("[0].source.libelle", nullValue())
                .body("[0].titre", equalTo(""));
    }

    @Test
    void unExportRefuseNEnregistreRien() {
        Map<String, Object> tropLong = reglages(Map.of("preparationId", loup.toString()), "cartes");
        tropLong.put("titre", "a".repeat(201));
        refus(exporter(WORD, tropLong), 400, "requete.invalide");

        UUID deZoe = preparation(ZOE, "Galette de Zoé");
        refus(exporter(POWERPOINT, reglages(Map.of("preparationId", deZoe.toString()), "cartes")), 404,
                "ressource.introuvable");

        refus(exporter(WORD, reglages(Map.of("filtres", Map.of("provenance", "tout", "themeId",
                UUID.randomUUID().toString())), "cartes")), 400, "requete.invalide");

        assertEquals(0L, nombre("select count(*) from fiche"));
        historique().body("", empty());
    }

    @Test
    void unExportQuiEchoueALaGenerationNEnregistreRien() {
        illustrer(loup, "four");
        // Fichier lisible mais sans type : la génération du .pptx lève une exception en plaçant l'Image.
        QuarkusMock.installMockForType(new FichiersSansType(), FichiersImages.class);

        exporter(POWERPOINT, reglages(Map.of("preparationId", loup.toString()), "cartes")).statusCode(500);

        assertEquals(0L, nombre("select count(*) from fiche"));
    }

    @Test
    void unEnregistrementQuiEchoueNEmpechePasDeRendreLeFichier() {
        illustrer(loup, "four");
        QuarkusMock.installMockForType(new HistoriqueEnEchec(), HistoriqueFiches.class);

        exporter(WORD, reglages(Map.of("preparationId", loup.toString()), "cartes")).statusCode(200)
                .contentType(startsWith("application/vnd.openxmlformats-officedocument.wordprocessingml"));
        exporter(POWERPOINT, reglages(Map.of("preparationId", loup.toString()), "cartes")).statusCode(200)
                .contentType(startsWith("application/vnd.openxmlformats-officedocument.presentationml"));

        assertEquals(0L, nombre("select count(*) from fiche"));
    }

    @Test
    void lApercuNEnregistreRien() {
        illustrer(loup, "four");

        given().contentType(ContentType.JSON)
                .body(Map.of("preparationId", loup.toString(), "tri", "saisie", "cartesParPage", 4))
                .when().post("/api/fiches/apercu")
                .then().statusCode(200);

        assertEquals(0L, nombre("select count(*) from fiche"));
    }

    // --- Doublon ---

    @Test
    void unExportIdentiqueAuPlusRecentNeRemetQueSaDateAJourQuelQueSoitLeFormat() {
        Map<String, Object> corps = reglages(Map.of("preparationId", loup.toString()), "cartes");
        exporter(WORD, corps).statusCode(200);
        OffsetDateTime premier = exporteeLe();
        String id = historique().extract().path("[0].id");

        exporter(WORD, corps).statusCode(200);
        exporter(POWERPOINT, corps).statusCode(200);

        assertEquals(1L, nombre("select count(*) from fiche"));
        historique().body("", hasSize(1)).body("[0].id", equalTo(id));
        assertTrue(exporteeLe().isAfter(premier), "date du dernier export");
    }

    @Test
    void uneSourceOuUnReglageChangeOuUnExportIdentiqueAUnePlusAncienneDonneUneNouvelleFiche() {
        Map<String, Object> corps = reglages(Map.of("preparationId", loup.toString()), "cartes");
        exporter(WORD, corps).statusCode(200);

        Map<String, Object> autreTitre = new HashMap<>(corps);
        autreTitre.put("titre", "Autre titre");
        exporter(WORD, autreTitre).statusCode(200);

        UUID automne = referentiels.theme("automne");
        UUID hiver = referentiels.theme("hiver");
        exporter(WORD, reglages(Map.of("filtres", Map.of("provenance", "tout", "themeId", automne.toString())),
                "cartes")).statusCode(200);
        exporter(WORD, reglages(Map.of("filtres", Map.of("provenance", "tout", "themeId", hiver.toString())),
                "cartes")).statusCode(200);

        // Identique à la première, mais pas à la plus récente.
        exporter(POWERPOINT, corps).statusCode(200);

        historique()
                .body("", hasSize(5))
                .body("source.libelle", contains("Loup", "hiver", "automne", "Loup", "Loup"))
                .body("titre", contains("Titre", "Titre", "Titre", "Autre titre", "Titre"));
    }

    /**
     * Deux exports consécutifs qui ne diffèrent que par ce champ : deux Fiches, la nouvelle valeur en tête.
     */
    @ParameterizedTest
    @ValueSource(strings = { "modele", "ecritures", "afficherArticle", "tri", "cartesParPage", "consigne",
            "preparationId", "provenance", "section", "categorie", "imageIds" })
    void deuxExportsQuiNeDifferentQueParUnChampDonnentDeuxFiches(String champ) {
        Map<String, Object> avant;
        Map<String, Object> apres;
        String chemin;
        Object attendu;
        switch (champ) {
            case "provenance", "section", "categorie" -> {
                Map<String, Object> filtres = new HashMap<>(Map.of("provenance", "tout", "section", "gs",
                        "categorie", "nom"));
                avant = reglages(Map.of("filtres", new HashMap<>(filtres)), "cartes");
                attendu = Map.of("provenance", "banque", "section", "ps", "categorie", "verbe").get(champ);
                filtres.put(champ, attendu);
                apres = reglages(Map.of("filtres", filtres), "cartes");
                chemin = "source.filtres." + champ;
            }
            case "imageIds" -> {
                String a = imageBanque("arbre", CLAIRE, null, null).toString();
                String b = imageBanque("biche", CLAIRE, null, null).toString();
                avant = reglages(Map.of("imageIds", List.of(a, b)), "cartes");
                apres = reglages(Map.of("imageIds", List.of(b, a)), "cartes");
                chemin = "source.imageIds";
                attendu = List.of(b, a);
            }
            case "preparationId" -> {
                UUID ours = preparation(CLAIRE, "Ours");
                avant = reglages(Map.of("preparationId", loup.toString()), "cartes");
                apres = reglages(Map.of("preparationId", ours.toString()), "cartes");
                chemin = "source.preparationId";
                attendu = ours.toString();
            }
            default -> {
                avant = reglages(Map.of("preparationId", loup.toString()), "activite");
                avant.put("consigne", "Entoure");
                apres = new HashMap<>(avant);
                attendu = switch (champ) {
                    case "modele" -> "liste";
                    case "ecritures" -> List.of("script", "cursive");
                    case "afficherArticle" -> true;
                    case "tri" -> "alphabetique";
                    case "cartesParPage" -> 6;
                    case "consigne" -> "Colorie";
                    default -> throw new IllegalArgumentException(champ);
                };
                apres.put(champ, champ.equals("ecritures") ? List.of("cursive", "script") : attendu);
                chemin = champ;
            }
        }

        exporter(WORD, avant).statusCode(200);
        exporter(WORD, apres).statusCode(200);

        assertEquals(2L, nombre("select count(*) from fiche"));
        historique().body("", hasSize(2)).body("[0]." + chemin, equalTo(attendu));
    }

    @Test
    void unePreparationRenommeeEntreDeuxExportsIdentiquesDonneUneFicheAuNouveauLibelle() {
        Map<String, Object> corps = reglages(Map.of("preparationId", loup.toString()), "cartes");
        exporter(WORD, corps).statusCode(200);
        QuarkusTransaction.requiringNew().run(() -> entityManager
                .createNativeQuery("update preparation set nom = 'Le grand loup' where id = :id")
                .setParameter("id", loup)
                .executeUpdate());

        exporter(WORD, corps).statusCode(200);

        historique().body("", hasSize(1)).body("[0].source.libelle", equalTo("Le grand loup"));
    }

    // --- Lecture ---

    @Test
    void lHistoriqueRendLesCinquanteFichesLesPlusRecentesDAbord() {
        OffsetDateTime origine = OffsetDateTime.parse("2026-12-01T08:00:00Z");
        IntStream.rangeClosed(1, 55).forEach(rang -> inserer(CLAIRE, "Fiche " + rang, origine.plusMinutes(rang)));

        historique()
                .body("", hasSize(50))
                .body("[0].titre", equalTo("Fiche 55"))
                .body("[1].titre", equalTo("Fiche 54"))
                .body("[49].titre", equalTo("Fiche 6"));
    }

    @Test
    void lesFichesDUneCollegueNeFigurentJamaisDansMonHistorique() {
        inserer(ZOE, "De Zoé", OffsetDateTime.parse("2026-12-06T08:00:00Z"));
        inserer(CLAIRE, "De Claire", OffsetDateTime.parse("2026-12-05T08:00:00Z"));

        historique().body("", hasSize(1)).body("[0].titre", equalTo("De Claire"));
    }

    @Test
    void sansFicheLHistoriqueEstVide() {
        inserer(ZOE, "De Zoé", OffsetDateTime.parse("2026-12-06T08:00:00Z"));

        historique().body("", empty());
    }

    // --- Source indisponible ---

    @Test
    void supprimerUnePreparationRendSesFichesIndisponibles() {
        exporter(WORD, avecTitre(reglages(Map.of("preparationId", loup.toString()), "cartes"), "Un")).statusCode(200);
        exporter(WORD, avecTitre(reglages(Map.of("preparationId", loup.toString()), "cartes"), "Deux"))
                .statusCode(200);
        UUID autre = preparation(CLAIRE, "Ours");
        exporter(WORD, reglages(Map.of("preparationId", autre.toString()), "cartes")).statusCode(200);

        given().when().delete("/api/preparations/" + loup).then().statusCode(204);

        historique()
                .body("source.libelle", contains("Ours", "Loup", "Loup"))
                .body("sourceDisponible", contains(true, false, false));
    }

    @Test
    void uneSuppressionDePreparationQuiEchoueNeChangeAucuneFiche() {
        exporter(WORD, reglages(Map.of("preparationId", loup.toString()), "cartes")).statusCode(200);
        ObservateurSuppressionEnEchec.echouer = true;

        given().when().delete("/api/preparations/" + loup).then().statusCode(500);

        ObservateurSuppressionEnEchec.echouer = false;
        assertEquals(1L, nombre("select count(*) from preparation where id = '" + loup + "'"));
        historique().body("sourceDisponible", contains(true));
    }

    @Test
    void supprimerUnThemeRendIndisponiblesLesSeulesFichesFiltreesSurLui() {
        UUID automne = referentiels.theme("automne", CLAIRE);
        UUID hiver = referentiels.theme("hiver", CLAIRE);
        exporter(WORD, reglages(Map.of("filtres", Map.of("provenance", "tout", "themeId", automne.toString())),
                "cartes")).statusCode(200);
        exporter(WORD, reglages(Map.of("filtres", Map.of("provenance", "tout", "themeId", hiver.toString())),
                "cartes")).statusCode(200);
        exporter(WORD, reglages(Map.of("preparationId", loup.toString()), "cartes")).statusCode(200);

        given().when().delete("/api/themes/" + automne).then().statusCode(204);

        historique()
                .body("source.libelle", contains("Loup", "hiver", "automne"))
                .body("sourceDisponible", contains(true, true, false));
    }

    @Test
    void supprimerUnThemePartageRendIndisponibleLaFicheDUneCollegueFiltreeSurLui() {
        UUID automne = referentiels.theme("automne", CLAIRE);
        QuarkusTransaction.requiringNew().run(() -> entityManager.createNativeQuery(
                "insert into fiche (enseignant_id, source_type, provenance, theme_id, source_libelle, modele,"
                        + " ecritures, afficher_article, tri, cartes_par_page, titre) values (:zoe, 'filtres', 'tout',"
                        + " :theme, 'automne', 'cartes', array['script'], false, 'saisie', 4, 'De Zoé')")
                .setParameter("zoe", UUID.fromString(ZOE))
                .setParameter("theme", automne)
                .executeUpdate());

        given().when().delete("/api/themes/" + automne).then().statusCode(204);

        assertEquals(1L, nombre("select count(*) from fiche where enseignant_id = '" + ZOE
                + "' and not source_disponible"));
    }

    @Test
    void uneSuppressionDeThemeQuiEchoueNeChangeAucuneFiche() {
        UUID automne = referentiels.theme("automne", CLAIRE);
        exporter(WORD, reglages(Map.of("filtres", Map.of("provenance", "tout", "themeId", automne.toString())),
                "cartes")).statusCode(200);
        ObservateurSuppressionEnEchec.echouer = true;

        given().when().delete("/api/themes/" + automne).then().statusCode(500);

        ObservateurSuppressionEnEchec.echouer = false;
        assertEquals(1L, nombre("select count(*) from theme where id = '" + automne + "'"));
        historique().body("sourceDisponible", contains(true));
    }

    // --- Outils ---

    /**
     * Fichiers d'Images au PNG lisible mais sans type MIME : la génération du .pptx échoue. {@code QuarkusMock} exige
     * une instance de la classe du bean.
     */
    static class FichiersSansType extends FichiersImages {

        @Override
        public Optional<FichierImageVue> lire(UUID imageId, UUID enseignantId, UsageFichierImage usage) {
            return Optional.of(new FichierImageVue(FichiersDeTest.png(30, 30), null, 1));
        }
    }

    private static ValidatableResponse historique() {
        return given().when().get("/api/fiches").then().statusCode(200);
    }

    /** Date d'export de la Fiche la plus récente de Claire. */
    private OffsetDateTime exporteeLe() {
        return OffsetDateTime.parse(historique().extract().path("[0].exporteeLe"));
    }

    /** Corps d'export depuis cette source avec ce Modèle : titre « Titre », script, sans article, saisie, 4 par page. */
    private static Map<String, Object> reglages(Map<String, Object> source, String modele) {
        Map<String, Object> corps = new HashMap<>(source);
        corps.put("modele", modele);
        corps.put("tri", "saisie");
        corps.put("cartesParPage", 4);
        corps.put("titre", "Titre");
        corps.put("ecritures", List.of("script"));
        corps.put("afficherArticle", false);
        return corps;
    }

    private static Map<String, Object> avecTitre(Map<String, Object> corps, String titre) {
        corps.put("titre", titre);
        return corps;
    }

    private static ValidatableResponse exporter(String route, Map<String, Object> corps) {
        return given().contentType(ContentType.JSON).body(corps).when().post(route).then();
    }

    private static void refus(ValidatableResponse reponse, int statut, String code) {
        reponse.statusCode(statut).contentType(ProblemeDto.MEDIA_TYPE).body("code", equalTo(code));
    }

    /** Préparation de cet enseignant, à ce nom ({@code null} : sans nom). */
    private UUID preparation(String proprietaire, String nom) {
        return QuarkusTransaction.requiringNew().call(() -> (UUID) entityManager.createNativeQuery(
                "insert into preparation (proprietaire_id, album_id, section, nom)"
                        + " values (:proprietaire, :album, 'ms', cast(:nom as text)) returning id")
                .setParameter("proprietaire", UUID.fromString(proprietaire))
                .setParameter("album", rouleGalette)
                .setParameter("nom", nom)
                .getSingleResult());
    }

    /** Ajoute le Mot à la Préparation, illustré par une Image privée de Claire ; renvoie l'identifiant du Mot. */
    private String illustrer(UUID preparation, String forme) {
        MotVue mot = QuarkusTransaction.requiringNew().call(() -> lexique.obtenirOuCreerMot(forme));
        UUID sens = QuarkusTransaction.requiringNew()
                .call(() -> lexique.obtenirOuCreerSens(mot.id(), forme, "nom")).id();
        UUID image = images.image(UUID.fromString(CLAIRE), sens, "privee", new byte[] { 1 }, new byte[] { 2 });
        return given().contentType(ContentType.JSON)
                .body(Map.of("motId", mot.id().toString(), "imageId", image.toString()))
                .when().post("/api/preparations/" + preparation + "/mots/reutilisation")
                .then().statusCode(201).extract().path("id");
    }

    /** Image privée de ce propriétaire (Sens « nom »), classée dans ce Thème et cette Section s'ils sont donnés. */
    private UUID imageBanque(String forme, String proprietaire, UUID theme, String section) {
        MotVue mot = QuarkusTransaction.requiringNew().call(() -> lexique.obtenirOuCreerMot(forme));
        UUID sens = QuarkusTransaction.requiringNew()
                .call(() -> lexique.obtenirOuCreerSens(mot.id(), forme, "nom")).id();
        UUID image = images.image(UUID.fromString(proprietaire), sens, "privee", new byte[] { 1 }, new byte[] { 2 });
        if (theme != null || section != null) {
            images.classer(image, null, theme == null ? List.of() : List.of(theme),
                    section == null ? List.of() : List.of(section));
        }
        return image;
    }

    /** Insère une Fiche de sélection de cet enseignant, à ce titre et à cette date d'export. */
    private void inserer(String enseignant, String titre, OffsetDateTime exporteeLe) {
        QuarkusTransaction.requiringNew().run(() -> entityManager.createNativeQuery(
                "insert into fiche (enseignant_id, source_type, image_ids, modele, ecritures, afficher_article, tri,"
                        + " cartes_par_page, titre, exportee_le) values (:enseignant, 'selection',"
                        + " array[gen_random_uuid()], 'cartes', array['script'], false, 'saisie', 4, :titre,"
                        + " :exportee)")
                .setParameter("enseignant", UUID.fromString(enseignant))
                .setParameter("titre", titre)
                .setParameter("exportee", exporteeLe)
                .executeUpdate());
    }

    private long nombre(String requete) {
        return QuarkusTransaction.requiringNew()
                .call(() -> ((Number) entityManager.createNativeQuery(requete).getSingleResult()).longValue());
    }
}
