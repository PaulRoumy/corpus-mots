package fr.corpusmots.vocabulaire.api;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.corpusmots.commun.api.EnseignantsDeTest;
import fr.corpusmots.commun.api.ProblemeDto;
import fr.corpusmots.notifications.api.NotificationsDeTest;
import fr.corpusmots.referentiels.api.ReferentielsDeTest;
import fr.corpusmots.vocabulaire.service.Acteur;
import fr.corpusmots.vocabulaire.service.Lexique;
import fr.corpusmots.vocabulaire.service.MotVue;
import fr.corpusmots.vocabulaire.service.SuppressionsImages;
import fr.corpusmots.vocabulaire.service.Versements;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@code DELETE /images/{id}} (story 3.6) : le propriétaire supprime son Image. Sans lien de collègue, elle est effacée
 * avec son fichier et les liens du propriétaire ; avec un lien de collègue, elle passe à {@code abandonnee}, les liens
 * du propriétaire sont supprimés, chaque collègue lié est notifié, et elle est effacée à la suppression de son dernier
 * lien (retrait du Mot, changement d'Image ou de Sens, suppression de la Préparation). Une méthode par ligne back de la
 * matrice de la spec ; Mot « diabolo » propre à cette classe.
 */
@QuarkusTest
class SuppressionImagesResourceTest {

    static final String PAUL = "0190f0a0-0000-7000-8000-000000000931";
    static final String ZOE = "0190f0a0-0000-7000-8000-000000000932";
    static final String MARC = "0190f0a0-0000-7000-8000-000000000933";

    @Inject
    EnseignantsDeTest enseignants;

    @Inject
    ImagesDeTest images;

    @Inject
    ReferentielsDeTest referentiels;

    @Inject
    NotificationsDeTest notifications;

    @Inject
    Lexique lexique;

    @Inject
    SuppressionsImages suppressions;

    @Inject
    Versements versements;

    @Inject
    EntityManager entityManager;

    UUID paul = UUID.fromString(PAUL);
    UUID zoe = UUID.fromString(ZOE);
    UUID marc = UUID.fromString(MARC);

    UUID album;
    MotVue diabolo;
    /** Sens « jouet » du Mot « diabolo ». */
    UUID jouet;
    /** Sens « personnage » du Mot « diabolo ». */
    UUID personnage;

    @BeforeEach
    void donnees() {
        enseignants.seulsActifs(PAUL, ZOE, MARC);
        images.effacer();
        notifications.effacer();
        QuarkusTransaction.requiringNew().run(() -> {
            entityManager.createNativeQuery("delete from sens_retenu").executeUpdate();
            entityManager.createNativeQuery("delete from preparation").executeUpdate();
        });
        referentiels.effacer();
        album = referentiels.album("Le diabolo de Lou", "Anne Martin");
        diabolo = QuarkusTransaction.requiringNew().call(() -> lexique.obtenirOuCreerMot("diabolo"));
        jouet = QuarkusTransaction.requiringNew()
                .call(() -> lexique.obtenirOuCreerSens(diabolo.id(), "jouet", "nom")).id();
        personnage = QuarkusTransaction.requiringNew()
                .call(() -> lexique.obtenirOuCreerSens(diabolo.id(), "personnage", "nom")).id();
    }

    @Test
    @TestSecurity(user = PAUL)
    @OidcSecurity(claims = @Claim(key = "sub", value = PAUL))
    void sansCollegueLImageEstEffaceeEtMesMotsRedeviennentAIllustrer() {
        UUID image = photo(paul, "privee");
        UUID premiere = preparation(paul);
        UUID seconde = preparation(paul);
        reutiliser(premiere, image).statusCode(201);
        reutiliser(seconde, image).statusCode(201);

        supprimer(image).statusCode(204);

        assertFalse(existe(image));
        assertEquals(0L, nombre("select count(*) from image_fichier where image_id = '" + image + "'"));
        assertEquals(0L, nombre("select count(*) from lien_image where image_id = '" + image + "'"));
        for (UUID preparation : List.of(premiere, seconde)) {
            given().when().get("/api/preparations/" + preparation + "/mots")
                    .then().statusCode(200)
                    .body("[0].forme", equalTo("diabolo"))
                    .body("[0].illustre", equalTo(false));
        }
        assertEquals(0L, notifications.nombre());
    }

    @Test
    @TestSecurity(user = PAUL)
    @OidcSecurity(claims = @Claim(key = "sub", value = PAUL))
    void avecCollegueLImageEstAbandonneeEtChaqueCollegueNotifie() {
        UUID image = photo(paul, "versee");
        images.lien(image, paul, album);
        images.lien(image, paul, album);
        images.lien(image, zoe, album);
        images.lien(image, zoe, album);
        images.lien(image, marc, album);

        supprimer(image).statusCode(204);

        assertEquals("abandonnee", images.etat(image));
        assertEquals(0L, images.nombreLiens(image, paul));
        assertEquals(2L, images.nombreLiens(image, zoe));
        assertEquals(1L, images.nombreLiens(image, marc));
        String attendue = "image_supprimee|" + image + "|diabolo|jouet|false";
        assertEquals(List.of(attendue), notifications.de(zoe));
        assertEquals(List.of(attendue), notifications.de(marc));
        assertEquals(List.of(), notifications.de(paul));
        for (String provenance : List.of("mes-mots", "banque", "tout")) {
            given().queryParam("provenance", provenance).when().get("/api/images")
                    .then().statusCode(200)
                    .body("elements.id", not(hasItem(image.toString())));
        }
    }

    /** Un collègue déjà prévenu par « Ne plus verser » est notifié de nouveau ; l'ancienne Notification reste. */
    @Test
    @TestSecurity(user = PAUL)
    @OidcSecurity(claims = @Claim(key = "sub", value = PAUL))
    void uneImagePriveeEncoreLieeEstAbandonneeEtLeCollegueNotifie() {
        UUID image = photo(paul, "versee");
        images.lien(image, zoe, album);
        given().queryParam("confirme", true).when().delete("/api/images/" + image + "/versement")
                .then().statusCode(200);
        assertEquals("privee", images.etat(image));

        supprimer(image).statusCode(204);

        assertEquals("abandonnee", images.etat(image));
        assertEquals(List.of("image_retiree|" + image + "|diabolo|jouet|false",
                "image_supprimee|" + image + "|diabolo|jouet|false"), notifications.de(zoe));
    }

    @Test
    @TestSecurity(user = ZOE)
    @OidcSecurity(claims = @Claim(key = "sub", value = ZOE))
    void leCollegueLitLImageAbandonneeCommeRetireeDansSaPreparation() {
        UUID image = photo(paul, "versee");
        UUID preparation = preparation(zoe);
        reutiliser(preparation, image).statusCode(201);

        suppressions.supprimer(image, new Acteur.Proprietaire(paul));

        given().when().get("/api/preparations/" + preparation + "/mots")
                .then().statusCode(200)
                .body("[0].illustre", equalTo(true))
                .body("[0].image.id", equalTo(image.toString()))
                .body("[0].image.etat", equalTo("abandonnee"))
                .body("[0].image.aRemplacer", equalTo("retiree"))
                .body("[0].image.reutilisable", equalTo(false));
        given().when().get("/api/images/" + image)
                .then().statusCode(200)
                .body("aRemplacer", equalTo("retiree"))
                .body("reutilisable", equalTo(false));
        given().when().get("/api/images/" + image + "/fichier").then().statusCode(200);
        given().queryParam("provenance", "tout").when().get("/api/images")
                .then().statusCode(200)
                .body("elements.id", not(hasItem(image.toString())));
    }

    @Test
    @TestSecurity(user = ZOE)
    @OidcSecurity(claims = @Claim(key = "sub", value = ZOE))
    void retirerLeDernierMotEffaceLImageAbandonnee() {
        UUID image = photo(paul, "versee");
        UUID preparation = preparation(zoe);
        String mot = reutiliser(preparation, image).statusCode(201).extract().path("id");
        suppressions.supprimer(image, new Acteur.Proprietaire(paul));

        given().when().delete("/api/preparations/" + preparation + "/mots/" + mot).then().statusCode(200);

        effacee(image);
    }

    @Test
    @TestSecurity(user = ZOE)
    @OidcSecurity(claims = @Claim(key = "sub", value = ZOE))
    void changerDImageEffaceLImageAbandonnee() {
        UUID image = photo(paul, "versee");
        UUID autre = photo(zoe, "privee");
        UUID preparation = preparation(zoe);
        String mot = reutiliser(preparation, image).statusCode(201).extract().path("id");
        suppressions.supprimer(image, new Acteur.Proprietaire(paul));

        given().contentType(ContentType.JSON).body(Map.of("imageId", autre.toString()))
                .when().put("/api/preparations/" + preparation + "/mots/" + mot + "/image")
                .then().statusCode(200)
                .body("image.id", equalTo(autre.toString()));

        effacee(image);
        assertTrue(existe(autre));
    }

    @Test
    @TestSecurity(user = ZOE)
    @OidcSecurity(claims = @Claim(key = "sub", value = ZOE))
    void changerDeSensEffaceLImageAbandonnee() {
        UUID image = photo(paul, "versee");
        // Une Image de Zoé sur « personnage » lui rend ce Sens visible.
        images.image(zoe, personnage, "privee", new byte[] { 1 }, new byte[] { 2 });
        UUID preparation = preparation(zoe);
        String mot = reutiliser(preparation, image).statusCode(201).extract().path("id");
        suppressions.supprimer(image, new Acteur.Proprietaire(paul));

        given().contentType(ContentType.JSON).body(Map.of("sensId", personnage.toString()))
                .when().put("/api/preparations/" + preparation + "/mots/" + mot + "/sens")
                .then().statusCode(200)
                .body("illustre", equalTo(false));

        effacee(image);
    }

    @Test
    @TestSecurity(user = ZOE)
    @OidcSecurity(claims = @Claim(key = "sub", value = ZOE))
    void supprimerLaPreparationEffaceLImageAbandonnee() {
        UUID image = photo(paul, "versee");
        UUID preparation = preparation(zoe);
        reutiliser(preparation, image).statusCode(201);
        suppressions.supprimer(image, new Acteur.Proprietaire(paul));

        given().when().delete("/api/preparations/" + preparation).then().statusCode(204);

        effacee(image);
    }

    @Test
    @TestSecurity(user = ZOE)
    @OidcSecurity(claims = @Claim(key = "sub", value = ZOE))
    void retirerUnLienQuiNEstPasLeDernierGardeLImage() {
        UUID image = photo(paul, "versee");
        UUID preparation = preparation(zoe);
        String mot = reutiliser(preparation, image).statusCode(201).extract().path("id");
        images.lien(image, marc, album);
        suppressions.supprimer(image, new Acteur.Proprietaire(paul));

        given().when().delete("/api/preparations/" + preparation + "/mots/" + mot).then().statusCode(200);

        assertEquals("abandonnee", images.etat(image));
        assertEquals(1L, images.nombreLiens(image, marc));
    }

    @Test
    @TestSecurity(user = ZOE)
    @OidcSecurity(claims = @Claim(key = "sub", value = ZOE))
    void retirerLeMotDUneImageNonAbandonneeLaGarde() {
        UUID image = photo(paul, "versee");
        UUID preparation = preparation(zoe);
        String mot = reutiliser(preparation, image).statusCode(201).extract().path("id");

        given().when().delete("/api/preparations/" + preparation + "/mots/" + mot).then().statusCode(200);

        assertEquals("versee", images.etat(image));
    }

    /** Le lien de Zoé arrive pendant la suppression, qui attend le verrou : l'Image est abandonnée, jamais effacée. */
    @Test
    @TestSecurity(user = PAUL)
    @OidcSecurity(claims = @Claim(key = "sub", value = PAUL))
    void unLienCreePendantLaSuppressionGardeLImageAbandonnee() throws Exception {
        UUID image = photo(paul, "versee");
        ExecutorService executeur = Executors.newSingleThreadExecutor();
        try {
            List<CompletableFuture<Integer>> reponses = new ArrayList<>();
            // Comme Usages.lierImage : verrou de l'Image, puis lien, pendant que la suppression attend.
            QuarkusTransaction.requiringNew().run(() -> {
                entityManager.createNativeQuery("select id from image where id = :id for update")
                        .setParameter("id", image)
                        .getSingleResult();
                reponses.add(CompletableFuture.supplyAsync(
                        () -> supprimer(image).extract().statusCode(), executeur));
                try {
                    // Le temps que la requête arrive au verrou de l'Image.
                    Thread.sleep(500);
                } catch (InterruptedException interrompu) {
                    Thread.currentThread().interrupt();
                }
                assertFalse(reponses.get(0).isDone(), "La suppression aurait dû attendre le lien");
                entityManager.createNativeQuery(
                        "insert into lien_image (preparation_id, preparation_mot_id, image_id, enseignant_id,"
                                + " album_id, section, origine) values (uuidv7(), uuidv7(), :image, :enseignant,"
                                + " :album, 'ms', 'reutilisee')")
                        .setParameter("image", image)
                        .setParameter("enseignant", zoe)
                        .setParameter("album", album)
                        .executeUpdate();
            });
            assertEquals(204, reponses.get(0).get());
        } finally {
            executeur.shutdownNow();
        }
        assertEquals("abandonnee", images.etat(image));
        assertEquals(1L, images.nombreLiens(image, zoe));
        assertEquals(List.of("image_supprimee|" + image + "|diabolo|jouet|false"), notifications.de(zoe));
    }

    /** Lier une Image déjà abandonnée est refusé : elle n'est plus proposable. */
    @Test
    @TestSecurity(user = ZOE)
    @OidcSecurity(claims = @Claim(key = "sub", value = ZOE))
    void lierUneImageAbandonneeEstRefuse() {
        UUID image = photo(paul, "versee");
        images.lien(image, marc, album);
        suppressions.supprimer(image, new Acteur.Proprietaire(paul));

        refus(reutiliser(preparation(zoe), image), 404, "image.indisponible");
        assertEquals(0L, images.nombreLiens(image, zoe));
    }

    // --- « Annuler » le retrait d'un Mot et duplication face à une Image retirée ou abandonnée ---

    /** Paul ne verse plus son Image : rétablir le Mot de Zoé avec l'ancienne Image le rend « à illustrer ». */
    @Test
    @TestSecurity(user = ZOE)
    @OidcSecurity(claims = @Claim(key = "sub", value = ZOE))
    void retablirAvecLImageRetireeDeLaBanqueRetablitLeMotSansImage() {
        UUID image = photo(paul, "versee");
        UUID preparation = preparation(zoe);
        String mot = reutiliser(preparation, image).statusCode(201).extract().path("id");
        QuarkusTransaction.requiringNew().run(() -> versements.nePlusVerser(image, true, new Acteur.Proprietaire(paul)));
        assertEquals("privee", images.etat(image));

        retirerPuisRetablir(preparation, mot, image)
                .statusCode(201)
                .body("forme", equalTo("diabolo"))
                .body("sens.id", equalTo(jouet.toString()))
                .body("illustre", equalTo(false))
                .body("image", nullValue());

        assertEquals("privee", images.etat(image));
        assertEquals(0L, nombre("select count(*) from lien_image where image_id = '" + image + "'"));
    }

    /** Paul supprime son Image ; le retrait du Mot de Zoé, dernier lien, l'efface : le rétablissement réussit sans elle. */
    @Test
    @TestSecurity(user = ZOE)
    @OidcSecurity(claims = @Claim(key = "sub", value = ZOE))
    void retablirApresLEffacementDeLImageAbandonneeRetablitLeMotSansImage() {
        UUID image = photo(paul, "versee");
        UUID preparation = preparation(zoe);
        String mot = reutiliser(preparation, image).statusCode(201).extract().path("id");
        suppressions.supprimer(image, new Acteur.Proprietaire(paul));
        assertEquals("abandonnee", images.etat(image));

        Map<String, Object> retire = retirer(preparation, mot, image);
        effacee(image);
        retablir(preparation, retire)
                .statusCode(201)
                .body("forme", equalTo("diabolo"))
                .body("illustre", equalTo(false))
                .body("image", nullValue());

        effacee(image);
    }

    /** L'Image abandonnée, gardée par le lien de Marc, n'est pas reliée au Mot rétabli de Zoé. */
    @Test
    @TestSecurity(user = ZOE)
    @OidcSecurity(claims = @Claim(key = "sub", value = ZOE))
    void retablirSansRelierUneImageAbandonneeGardeeParUnAutreLien() {
        UUID image = photo(paul, "versee");
        UUID preparation = preparation(zoe);
        String mot = reutiliser(preparation, image).statusCode(201).extract().path("id");
        images.lien(image, marc, album);
        suppressions.supprimer(image, new Acteur.Proprietaire(paul));

        retirerPuisRetablir(preparation, mot, image)
                .statusCode(201)
                .body("illustre", equalTo(false))
                .body("image", nullValue());

        assertEquals("abandonnee", images.etat(image));
        assertEquals(0L, images.nombreLiens(image, zoe));
        assertEquals(1L, images.nombreLiens(image, marc));
    }

    /** La duplication lie l'Image abandonnée telle quelle : elle a maintenant deux liens. */
    @Test
    @TestSecurity(user = ZOE)
    @OidcSecurity(claims = @Claim(key = "sub", value = ZOE))
    void dupliquerCopieLeLienVersUneImageAbandonnee() {
        UUID image = photo(paul, "versee");
        UUID preparation = preparation(zoe);
        reutiliser(preparation, image).statusCode(201);
        suppressions.supprimer(image, new Acteur.Proprietaire(paul));

        String copie = dupliquer(preparation).statusCode(201).extract().path("id");

        lienCopie(copie, image, "abandonnee");
        assertEquals(2L, images.nombreLiens(image, zoe));
        assertEquals(2L, nombre("select count(*) from lien_image where image_id = '" + image + "'"));
    }

    /** La duplication lie l'Image que Paul ne verse plus, privée, telle quelle. */
    @Test
    @TestSecurity(user = ZOE)
    @OidcSecurity(claims = @Claim(key = "sub", value = ZOE))
    void dupliquerCopieLeLienVersUneImageRetireeDeLaBanque() {
        UUID image = photo(paul, "versee");
        UUID preparation = preparation(zoe);
        reutiliser(preparation, image).statusCode(201);
        QuarkusTransaction.requiringNew().run(() -> versements.nePlusVerser(image, true, new Acteur.Proprietaire(paul)));

        String copie = dupliquer(preparation).statusCode(201).extract().path("id");

        lienCopie(copie, image, "privee");
        assertEquals(2L, images.nombreLiens(image, zoe));
    }

    @Test
    @TestSecurity(user = PAUL)
    @OidcSecurity(claims = @Claim(key = "sub", value = PAUL))
    void lImageDUnCollegueEstReserveeAuProprietaire() {
        UUID deZoe = photo(zoe, "versee");

        refus(supprimer(deZoe), 403, "image.reservee_au_proprietaire");
        assertEquals("versee", images.etat(deZoe));
    }

    @Test
    @TestSecurity(user = ZOE, roles = "admin")
    @OidcSecurity(claims = @Claim(key = "sub", value = ZOE))
    void lAdministrateurNonProprietaireNePeutPasSupprimer() {
        UUID dePaul = photo(paul, "versee");

        refus(supprimer(dePaul), 403, "image.reservee_au_proprietaire");
        assertEquals("versee", images.etat(dePaul));
    }

    @Test
    @TestSecurity(user = PAUL)
    @OidcSecurity(claims = @Claim(key = "sub", value = PAUL))
    void uneImageInconnueInvisibleOuDejaAbandonneeEstIntrouvable() {
        UUID priveeDeZoe = photo(zoe, "privee");
        UUID abandonnee = photo(paul, "versee");
        images.lien(abandonnee, zoe, album);
        supprimer(abandonnee).statusCode(204);

        for (UUID image : List.of(UUID.randomUUID(), priveeDeZoe, abandonnee)) {
            refus(supprimer(image), 404, "ressource.introuvable");
        }
        assertEquals("privee", images.etat(priveeDeZoe));
        assertEquals("abandonnee", images.etat(abandonnee));
        assertEquals(1, notifications.de(zoe).size());
    }

    @Test
    void sansJetonLaSuppressionEstRefusee() {
        given().when().delete("/api/images/" + UUID.randomUUID()).then().statusCode(401);
    }

    /** Photo personnelle de ce propriétaire, à cet état, sur « diabolo (jouet) ». */
    private UUID photo(UUID proprietaire, String etat) {
        return images.image(proprietaire, jouet, etat, "photo_personnelle", "droits_auteur_enseignant", null, null,
                null);
    }

    private UUID preparation(UUID proprietaire) {
        return QuarkusTransaction.requiringNew().call(() -> (UUID) entityManager.createNativeQuery(
                "insert into preparation (proprietaire_id, album_id, section) values (:proprietaire, :album, 'ms')"
                        + " returning id")
                .setParameter("proprietaire", proprietaire)
                .setParameter("album", album)
                .getSingleResult());
    }

    /** Ajoute « diabolo » à la Préparation de l'enseignant connecté, illustré par cette Image. */
    private ValidatableResponse reutiliser(UUID preparation, UUID image) {
        return given().contentType(ContentType.JSON)
                .body(Map.of("motId", diabolo.id().toString(), "imageId", image.toString()))
                .when().post("/api/preparations/" + preparation + "/mots/reutilisation").then();
    }

    private static ValidatableResponse supprimer(UUID image) {
        return given().when().delete("/api/images/" + image).then();
    }

    /** Retire le Mot de la Préparation, puis le rétablit comme « Annuler » ({@link #retirer}, {@link #retablir}). */
    private static ValidatableResponse retirerPuisRetablir(UUID preparation, String mot, UUID image) {
        return retablir(preparation, retirer(preparation, mot, image));
    }

    /** Retire le Mot de la Préparation ; la réponse porte encore l'Image qu'il avait. */
    private static Map<String, Object> retirer(UUID preparation, String mot, UUID image) {
        return given().when().delete("/api/preparations/" + preparation + "/mots/" + mot)
                .then().statusCode(200)
                .body("image.id", equalTo(image.toString()))
                .extract().jsonPath().getMap("$");
    }

    /**
     * Rétablit le Mot retiré exactement comme le front après « Annuler » : Mot, Sens, place, Thème et Image renvoyés par
     * le retrait.
     */
    @SuppressWarnings("unchecked")
    private static ValidatableResponse retablir(UUID preparation, Map<String, Object> retire) {
        Map<String, Object> corps = new HashMap<>();
        corps.put("motId", retire.get("motId"));
        corps.put("sensId", ((Map<String, Object>) retire.get("sens")).get("id"));
        corps.put("ordre", retire.get("ordre"));
        corps.put("themeId", retire.get("themeId"));
        corps.put("imageId", ((Map<String, Object>) retire.get("image")).get("id"));
        return given().contentType(ContentType.JSON).body(corps)
                .when().post("/api/preparations/" + preparation + "/mots/retablissement").then();
    }

    private static ValidatableResponse dupliquer(UUID preparation) {
        return given().contentType(ContentType.JSON).body(Map.of("section", "gs"))
                .when().post("/api/preparations/" + preparation + "/duplication").then();
    }

    /** La copie lie l'Image avec l'origine {@code reutilisee}, et l'Image garde son état. */
    private void lienCopie(String copie, UUID image, String etat) {
        assertEquals(1L, nombre("select count(*) from lien_image where preparation_id = '" + copie
                + "' and image_id = '" + image + "' and origine = 'reutilisee'"));
        assertEquals(etat, images.etat(image));
    }

    private boolean existe(UUID image) {
        return nombre("select count(*) from image where id = '" + image + "'") > 0;
    }

    /** L'Image, son fichier et ses liens sont effacés. */
    private void effacee(UUID image) {
        assertFalse(existe(image));
        assertEquals(0L, nombre("select count(*) from image_fichier where image_id = '" + image + "'"));
        assertEquals(0L, nombre("select count(*) from lien_image where image_id = '" + image + "'"));
    }

    private long nombre(String requete) {
        return QuarkusTransaction.requiringNew()
                .call(() -> ((Number) entityManager.createNativeQuery(requete).getSingleResult()).longValue());
    }

    private static void refus(ValidatableResponse reponse, int statut, String code) {
        reponse.statusCode(statut)
                .contentType(ProblemeDto.MEDIA_TYPE)
                .body("code", equalTo(code));
    }
}
