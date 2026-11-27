package fr.corpusmots.notifications.api;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import fr.corpusmots.commun.api.EnseignantsDeTest;
import fr.corpusmots.commun.api.ProblemeDto;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import jakarta.inject.Inject;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@code GET /notifications} et {@code POST /notifications/lues} (story 3.5, partie 2) : un enseignant ne lit et ne
 * marque lues que ses Notifications. Une ligne de test par ligne de la matrice de la spec.
 */
@QuarkusTest
class NotificationsResourceTest {

    static final String ZOE = "0190f0a0-0000-7000-8000-000000000921";
    static final String MARC = "0190f0a0-0000-7000-8000-000000000922";

    @Inject
    EnseignantsDeTest enseignants;

    @Inject
    NotificationsDeTest notifications;

    UUID zoe = UUID.fromString(ZOE);
    UUID marc = UUID.fromString(MARC);

    /** Notifications de Zoé, la plus ancienne puis la plus récente, et celle de Marc. */
    UUID ancienne;
    UUID recente;
    UUID deMarc;

    @BeforeEach
    void donnees() {
        enseignants.seulsActifs(ZOE, MARC);
        notifications.effacer();
        OffsetDateTime maintenant = OffsetDateTime.now();
        ancienne = notifications.notification(zoe, "chat", "animal", maintenant.minusDays(2));
        recente = notifications.notification(zoe, "toupie", "à compléter", maintenant.minusHours(1));
        deMarc = notifications.notification(marc, "loup", "animal", maintenant);
    }

    @Test
    @TestSecurity(user = ZOE)
    @OidcSecurity(claims = @Claim(key = "sub", value = ZOE))
    void lEnseignantLitSesNotificationsLaPlusRecenteDAbord() {
        given().when().get("/api/notifications").then()
                .statusCode(200)
                .body("", hasSize(2))
                .body("[0].id", equalTo(recente.toString()))
                .body("[0].type", equalTo("image_retiree"))
                .body("[0].motForme", equalTo("toupie"))
                .body("[0].sensLibelle", equalTo("à compléter"))
                .body("[0].imageId", notNullValue())
                .body("[0].creeLe", notNullValue())
                .body("[0].lueLe", nullValue())
                .body("[1].id", equalTo(ancienne.toString()))
                .body("[1].motForme", equalTo("chat"))
                .body("[1].sensLibelle", equalTo("animal"));
    }

    @Test
    @TestSecurity(user = ZOE)
    @OidcSecurity(claims = @Claim(key = "sub", value = ZOE))
    void auPlusCinquanteNotificationsSontLues() {
        OffsetDateTime maintenant = OffsetDateTime.now();
        for (int rang = 0; rang < 50; rang++) {
            notifications.notification(zoe, "mot" + rang, "sens", maintenant.minusMinutes(rang));
        }

        given().when().get("/api/notifications").then()
                .statusCode(200)
                .body("", hasSize(50))
                .body("[0].motForme", equalTo("mot0"))
                .body("[49].motForme", equalTo("mot49"));
    }

    @Test
    @TestSecurity(user = ZOE)
    @OidcSecurity(claims = @Claim(key = "sub", value = ZOE))
    void marquerLuesNeTouchePasCellesDUnAutreEnseignant() {
        marquerLues(List.of(recente.toString(), deMarc.toString(), UUID.randomUUID().toString()))
                .statusCode(204);

        assertNotNull(notifications.lueLe(recente));
        assertNull(notifications.lueLe(ancienne));
        assertNull(notifications.lueLe(deMarc));
        given().when().get("/api/notifications").then()
                .statusCode(200)
                .body("[0].lueLe", notNullValue())
                .body("[1].lueLe", nullValue());
    }

    @Test
    @TestSecurity(user = ZOE)
    @OidcSecurity(claims = @Claim(key = "sub", value = ZOE))
    void uneNotificationDejaLueGardeSaDate() {
        marquerLues(List.of(recente.toString())).statusCode(204);
        OffsetDateTime premiere = notifications.lueLe(recente);

        marquerLues(List.of(recente.toString(), ancienne.toString())).statusCode(204);

        assertEquals(premiere, notifications.lueLe(recente));
        assertNotNull(notifications.lueLe(ancienne));
    }

    @Test
    @TestSecurity(user = ZOE)
    @OidcSecurity(claims = @Claim(key = "sub", value = ZOE))
    void uneListeVideNeChangeRien() {
        marquerLues(List.of()).statusCode(204);

        assertNull(notifications.lueLe(recente));
        assertNull(notifications.lueLe(ancienne));
    }

    @Test
    @TestSecurity(user = ZOE)
    @OidcSecurity(claims = @Claim(key = "sub", value = ZOE))
    void unCorpsInvalideEstRefuse() {
        List<String> tropLongue = new ArrayList<>();
        for (int rang = 0; rang < 51; rang++) {
            tropLongue.add(UUID.randomUUID().toString());
        }

        refus(given().contentType(ContentType.JSON).body(Map.of()).when().post("/api/notifications/lues").then());
        refus(marquerLues(tropLongue));
        refus(given().contentType(ContentType.JSON).body(Map.of("ids", Arrays.asList((Object) null)))
                .when().post("/api/notifications/lues").then());
        refus(marquerLues(List.of("pas-un-uuid")));
        assertNull(notifications.lueLe(recente));
    }

    @Test
    void sansJetonLesNotificationsSontRefusees() {
        given().when().get("/api/notifications").then().statusCode(401);
        given().contentType(ContentType.JSON).body(Map.of("ids", List.of()))
                .when().post("/api/notifications/lues").then().statusCode(401);
    }

    private static ValidatableResponse marquerLues(List<String> ids) {
        return given().contentType(ContentType.JSON).body(Map.of("ids", ids))
                .when().post("/api/notifications/lues").then();
    }

    private static void refus(ValidatableResponse reponse) {
        reponse.statusCode(400)
                .contentType(ProblemeDto.MEDIA_TYPE)
                .body("code", equalTo("requete.invalide"));
    }
}
