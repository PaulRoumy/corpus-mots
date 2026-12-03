package fr.corpusmots.fiches.api;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

import fr.corpusmots.commun.api.EnseignantsDeTest;
import fr.corpusmots.commun.api.ProblemeDto;
import fr.corpusmots.referentiels.api.ReferentielsDeTest;
import fr.corpusmots.vocabulaire.api.ImagesDeTest;
import fr.corpusmots.vocabulaire.service.Lexique;
import fr.corpusmots.vocabulaire.service.MotVue;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@code POST /fiches/apercu} (story 4.1, partie 1) : composition d'une Fiche de cartes depuis une Préparation, sans
 * rien écrire. Une ligne de test par ligne de la matrice de la spec ; tri par catégorie, grilles et Image supprimée
 * sont couverts sans base par {@code FichesTest}.
 */
@QuarkusTest
@TestSecurity(user = FichesResourceTest.CLAIRE)
@OidcSecurity(claims = @Claim(key = "sub", value = FichesResourceTest.CLAIRE))
class FichesResourceTest {

    static final String CLAIRE = "0190f0a0-0000-7000-8000-000000000941";
    static final String ZOE = "0190f0a0-0000-7000-8000-000000000942";

    /** Tables lues par l'Aperçu, dont le nombre de lignes ne doit pas changer. */
    private static final List<String> TABLES = List.of("preparation", "preparation_mot", "sens_retenu", "lien_image",
            "image", "mot", "sens");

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

    // --- Outils ---

    private static void refus(ValidatableResponse reponse, int statut, String code) {
        reponse.statusCode(statut)
                .contentType(ProblemeDto.MEDIA_TYPE)
                .body("code", equalTo(code));
    }

    private static ValidatableResponse apercu(UUID preparationId, String tri, Integer cartesParPage,
            List<String> motsExclus) {
        Map<String, Object> corps = new HashMap<>();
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
