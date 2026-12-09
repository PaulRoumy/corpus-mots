package fr.corpusmots.importation.api;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import fr.corpusmots.commun.api.EnseignantsDeTest;
import fr.corpusmots.commun.api.ProblemeDto;
import fr.corpusmots.importation.service.PurgeImports;
import fr.corpusmots.vocabulaire.service.FichiersDeTest;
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
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Reprise et abandon d'un Import interrompu (story 5.5) : un seul brouillon en cours par enseignant, résumé pour
 * l'accueil, abandon idempotent, purge et migration des brouillons en surnombre. Une méthode par ligne back de la
 * matrice de la spec, avec une collègue (Zoé).
 */
@QuarkusTest
@TestSecurity(user = ReprisImportResourceTest.CLAIRE)
@OidcSecurity(claims = @Claim(key = "sub", value = ReprisImportResourceTest.CLAIRE))
class ReprisImportResourceTest {

    static final String CLAIRE = "0190f0a0-0000-7000-8000-000000000c81";
    static final String ZOE = "0190f0a0-0000-7000-8000-000000000c82";

    private static final String MIGRATION = "db/migration/V202612091100__importation_brouillon_unique_en_cours.sql";

    @Inject
    EnseignantsDeTest enseignants;

    @Inject
    PurgeImports purge;

    @Inject
    EntityManager entityManager;

    @BeforeEach
    void donnees() {
        enseignants.seulsActifs(CLAIRE, ZOE);
        QuarkusTransaction.requiringNew().run(() -> {
            entityManager.createNativeQuery("delete from import_brouillon").executeUpdate();
            entityManager.createNativeQuery("delete from lien_image").executeUpdate();
            entityManager.createNativeQuery("delete from image_fichier").executeUpdate();
            entityManager.createNativeQuery("delete from image").executeUpdate();
        });
    }

    // --- Brouillon en cours ---

    @Test
    void leBrouillonOuvertEstResumeAvecSesFichiersEtSesPairesAVerifier() {
        UUID brouillon = brouillon(CLAIRE, "en_cours");
        UUID automne = fichier(brouillon, "Imagier automne.docx", 2);
        UUID noel = fichier(brouillon, "Noël.pptx", 1);
        List<UUID> paires = new ArrayList<>();
        for (int rang = 1; rang <= 6; rang++) {
            paires.add(paire(automne, rang));
            paires.add(paire(noel, rang));
        }
        QuarkusTransaction.requiringNew().run(() -> {
            for (UUID paire : paires.subList(0, 2)) {
                entityManager.createNativeQuery("update import_paire set ecartee = true where id = :id")
                        .setParameter("id", paire).executeUpdate();
            }
            for (UUID paire : paires.subList(2, 5)) {
                entityManager.createNativeQuery("update import_paire set image_id = uuidv7() where id = :id")
                        .setParameter("id", paire).executeUpdate();
            }
        });

        enCours().statusCode(200)
                .body("id", equalTo(brouillon.toString()))
                .body("fichiers", contains("Noël.pptx", "Imagier automne.docx"))
                .body("pairesAVerifier", equalTo(7));
    }

    @Test
    void sansBrouillonOuvertLaReponseEstVide() {
        brouillon(CLAIRE, "valide");
        brouillon(CLAIRE, "abandonne");
        brouillon(ZOE, "en_cours");

        enCours().statusCode(204);
    }

    @Test
    void unNouvelImportRendLeBrouillonOuvert() {
        String cree = given().when().post("/api/imports").then().statusCode(201)
                .body("etat", equalTo("en_cours")).extract().path("id");
        fichier(UUID.fromString(cree), "a.docx", 1);

        given().when().post("/api/imports").then().statusCode(200)
                .body("id", equalTo(cree))
                .body("etat", equalTo("en_cours"))
                .body("fichiers.nom", contains("a.docx"));
        assertEquals(1, nombre("select count(*) from import_brouillon"));
    }

    @Test
    void unNouvelImportApresUnBrouillonClosEnCreeUnAutre() {
        UUID clos = brouillon(CLAIRE, "valide");

        String cree = given().when().post("/api/imports").then().statusCode(201).extract().path("id");
        assertNotEquals(clos.toString(), cree);
        assertEquals(1, nombre("select count(*) from import_brouillon where etat = 'en_cours'"));
    }

    @Test
    void deuxNouveauxImportsSimultanesNeCreentQuUnBrouillon() throws Exception {
        CountDownLatch depart = new CountDownLatch(1);
        Callable<Response> creation = () -> {
            depart.await();
            return given().when().post("/api/imports");
        };
        ExecutorService executeur = Executors.newFixedThreadPool(2);
        try {
            Future<Response> un = executeur.submit(creation);
            Future<Response> autre = executeur.submit(creation);
            depart.countDown();
            assertEquals(un.get().<String>path("id"), autre.get().<String>path("id"));
            assertEquals(List.of(200, 201),
                    Stream.of(un.get().statusCode(), autre.get().statusCode()).sorted().toList());
        } finally {
            executeur.shutdownNow();
        }
        assertEquals(1, nombre("select count(*) from import_brouillon"));
    }

    // --- Abandon ---

    @Test
    void abandonnerClotLeBrouillonSansToucherAuxImagesValidees() {
        UUID brouillon = brouillon(CLAIRE, "en_cours");
        UUID fichier = fichier(brouillon, "a.docx", 1);
        UUID validee = paireAvecImage(fichier, 1, "loup");
        paireAvecImage(fichier, 2, "chèvre");
        String imageId = given().contentType(ContentType.JSON).body(Map.of())
                .when().post("/api/imports/" + brouillon + "/paires/" + validee + "/validation")
                .then().statusCode(200).body("brouillonValide", equalTo(false)).extract().path("imageId");

        abandonner(brouillon).statusCode(204);

        assertEquals("abandonne", texte("select etat from import_brouillon where id = '" + brouillon + "'"));
        assertNotNull(texte("select cast(clos_le as text) from import_brouillon where id = '" + brouillon + "'"));
        assertEquals(1, nombre("select count(*) from image"));
        assertEquals(1, nombre("select count(*) from image where id = '" + imageId + "'"));
        assertEquals(2, nombre("select count(*) from import_paire where fichier_id = '" + fichier + "'"));
        enCours().statusCode(204);
    }

    @Test
    void unNouvelImportApresUnAbandonEnCreeUnAutre() {
        String abandonne = given().when().post("/api/imports").then().statusCode(201).extract().path("id");
        abandonner(UUID.fromString(abandonne)).statusCode(204);

        String cree = given().when().post("/api/imports").then().statusCode(201)
                .body("etat", equalTo("en_cours")).extract().path("id");
        assertNotEquals(abandonne, cree);
        assertEquals(1, nombre("select count(*) from import_brouillon where etat = 'en_cours'"));
    }

    @Test
    void abandonnerUnBrouillonValideEstRefuse() {
        UUID brouillon = brouillon(CLAIRE, "valide");

        refus(abandonner(brouillon), 409, "importation.brouillon_clos");
        assertEquals("valide", texte("select etat from import_brouillon where id = '" + brouillon + "'"));
    }

    @Test
    void unAbandonRejoueEstSansEffet() {
        UUID brouillon = brouillon(CLAIRE, "en_cours");
        abandonner(brouillon).statusCode(204);
        String closLe = texte("select cast(clos_le as text) from import_brouillon where id = '" + brouillon + "'");

        abandonner(brouillon).statusCode(204);

        assertEquals("abandonne", texte("select etat from import_brouillon where id = '" + brouillon + "'"));
        assertEquals(closLe, texte("select cast(clos_le as text) from import_brouillon where id = '" + brouillon
                + "'"));
    }

    @Test
    void leBrouillonDUneCollegueEstIntrouvable() {
        UUID deZoe = brouillon(ZOE, "en_cours");

        refus(abandonner(deZoe), 404, "ressource.introuvable");
        refus(abandonner(UUID.randomUUID()), 404, "ressource.introuvable");
        assertEquals("en_cours", texte("select etat from import_brouillon where id = '" + deZoe + "'"));
        assertNull(texte("select cast(clos_le as text) from import_brouillon where id = '" + deZoe + "'"));
    }

    @Test
    void unBrouillonAbandonneDepuisPlusDeTrenteJoursEstPurge() {
        UUID ancien = brouillon(CLAIRE, "en_cours");
        abandonner(ancien).statusCode(204);
        UUID recent = brouillon(CLAIRE, "en_cours");
        abandonner(recent).statusCode(204);
        QuarkusTransaction.requiringNew().run(() -> entityManager.createNativeQuery(
                "update import_brouillon set clos_le = now() - interval '31 days' where id = :id")
                .setParameter("id", ancien).executeUpdate());

        purge.purger();

        assertEquals(0, nombre("select count(*) from import_brouillon where id = '" + ancien + "'"));
        assertEquals(1, nombre("select count(*) from import_brouillon where id = '" + recent + "'"));
    }

    // --- Migration ---

    @Test
    void laMigrationNeGardeQueLeBrouillonEnCoursLePlusRecemmentModifie() {
        String script = migration();
        RuntimeException annulation = new RuntimeException("annulation de la transaction de test");
        Runnable essai = () -> {
            // Dans une transaction annulée à la fin : l'index unique est retiré le temps de recréer les doublons.
            entityManager.createNativeQuery("drop index import_brouillon_un_en_cours").executeUpdate();
            UUID ancien = brouillonModifieIlYA(CLAIRE, 3);
            UUID recent = brouillonModifieIlYA(CLAIRE, 1);
            UUID moyen = brouillonModifieIlYA(CLAIRE, 2);
            UUID deZoe = brouillonModifieIlYA(ZOE, 5);
            for (String instruction : script.split(";")) {
                if (!instruction.isBlank()) {
                    entityManager.createNativeQuery(instruction).executeUpdate();
                }
            }
            assertEquals("en_cours", etatEtClos(recent));
            assertEquals("abandonne clos", etatEtClos(ancien));
            assertEquals("abandonne clos", etatEtClos(moyen));
            assertEquals("en_cours", etatEtClos(deZoe));
            throw annulation;
        };
        assertSame(annulation,
                assertThrows(RuntimeException.class, () -> QuarkusTransaction.requiringNew().run(essai)));
        assertEquals(0, nombre("select count(*) from import_brouillon"));
    }

    // --- Outils ---

    private UUID brouillon(String proprietaire, String etat) {
        return QuarkusTransaction.requiringNew().call(() -> (UUID) entityManager.createNativeQuery(
                "insert into import_brouillon (proprietaire_id, etat, clos_le) values (:proprietaire, :etat,"
                        + " case when :etat = 'en_cours' then null else now() end) returning id")
                .setParameter("proprietaire", UUID.fromString(proprietaire))
                .setParameter("etat", etat)
                .getSingleResult());
    }

    /** Dans la transaction en cours : brouillon en cours de {@code proprietaire}, modifié il y a tant de jours. */
    private UUID brouillonModifieIlYA(String proprietaire, int jours) {
        return (UUID) entityManager.createNativeQuery("insert into import_brouillon (proprietaire_id, modifie_le)"
                + " values (:proprietaire, now() - make_interval(days => :jours)) returning id")
                .setParameter("proprietaire", UUID.fromString(proprietaire))
                .setParameter("jours", jours)
                .getSingleResult();
    }

    private String etatEtClos(UUID brouillon) {
        return (String) entityManager.createNativeQuery("select etat || case when clos_le is null then '' else ' clos'"
                + " end from import_brouillon where id = :id")
                .setParameter("id", brouillon)
                .getSingleResult();
    }

    private UUID fichier(UUID brouillon, String nom, int ordre) {
        return QuarkusTransaction.requiringNew().call(() -> (UUID) entityManager.createNativeQuery(
                "insert into import_fichier (brouillon_id, nom, ordre, statut) values (:brouillon, :nom, :ordre,"
                        + " 'extrait') returning id")
                .setParameter("brouillon", brouillon)
                .setParameter("nom", nom)
                .setParameter("ordre", ordre)
                .getSingleResult());
    }

    private UUID paire(UUID fichier, int ordre) {
        return QuarkusTransaction.requiringNew().call(() -> (UUID) entityManager.createNativeQuery(
                "insert into import_paire (fichier_id, ordre, mot_propose, octets, miniature, type_mime, largeur,"
                        + " hauteur, empreinte) values (:fichier, :ordre, 'mot', '\\x01', '\\x02', 'image/png', 1, 1,"
                        + " repeat('a', 64)) returning id")
                .setParameter("fichier", fichier)
                .setParameter("ordre", ordre)
                .getSingleResult());
    }

    /** Paire qui porte une vraie image PNG de 10 × 10 px, validable. */
    private UUID paireAvecImage(UUID fichier, int ordre, String motPropose) {
        byte[] octets = FichiersDeTest.png(10, 10);
        return QuarkusTransaction.requiringNew().call(() -> (UUID) entityManager.createNativeQuery(
                "insert into import_paire (fichier_id, ordre, mot_propose, octets, miniature, type_mime, largeur,"
                        + " hauteur, empreinte) values (:fichier, :ordre, :mot, :octets, :octets, 'image/png', 10, 10,"
                        + " repeat('a', 64)) returning id")
                .setParameter("fichier", fichier)
                .setParameter("ordre", ordre)
                .setParameter("mot", motPropose)
                .setParameter("octets", octets)
                .getSingleResult());
    }

    /** Instructions SQL de la migration, sans ses commentaires. */
    private static String migration() {
        try (InputStream flux = Thread.currentThread().getContextClassLoader().getResourceAsStream(MIGRATION)) {
            assertNotNull(flux, MIGRATION);
            return new String(flux.readAllBytes(), StandardCharsets.UTF_8).lines()
                    .filter(ligne -> !ligne.strip().startsWith("--"))
                    .collect(Collectors.joining("\n"));
        } catch (IOException erreur) {
            throw new UncheckedIOException(erreur);
        }
    }

    private static ValidatableResponse enCours() {
        return given().when().get("/api/imports/en-cours").then();
    }

    private static ValidatableResponse abandonner(UUID brouillon) {
        return given().when().post("/api/imports/" + brouillon + "/abandon").then();
    }

    private static void refus(ValidatableResponse reponse, int status, String code) {
        reponse.statusCode(status)
                .contentType(ProblemeDto.MEDIA_TYPE)
                .body("code", equalTo(code));
    }

    private long nombre(String requete) {
        return QuarkusTransaction.requiringNew()
                .call(() -> ((Number) entityManager.createNativeQuery(requete).getSingleResult()).longValue());
    }

    private String texte(String requete) {
        return QuarkusTransaction.requiringNew().call(() -> {
            List<?> lignes = entityManager.createNativeQuery(requete).getResultList();
            return lignes.isEmpty() || lignes.get(0) == null ? null : lignes.get(0).toString();
        });
    }
}
