package fr.corpusmots.importation.api;

import static fr.corpusmots.importation.service.DocumentsDeTest.docx;
import static fr.corpusmots.importation.service.DocumentsDeTest.image;
import static fr.corpusmots.importation.service.DocumentsDeTest.texte;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

import fr.corpusmots.commun.api.EnseignantsDeTest;
import fr.corpusmots.commun.api.ProblemeDto;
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
import io.restassured.response.ValidatableResponse;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Vérification des paires d'un brouillon d'Import (story 5.2, partie 1) : correction du Mot, détection (AD-2), choix du
 * Sens et écart. Une ligne de test par ligne de la matrice de la spec, avec une collègue (Zoé). Aucun Mot ni Sens n'est
 * créé avant la validation.
 */
@QuarkusTest
@TestSecurity(user = VerificationImportResourceTest.CLAIRE)
@OidcSecurity(claims = @Claim(key = "sub", value = VerificationImportResourceTest.CLAIRE))
class VerificationImportResourceTest {

    static final String CLAIRE = "0190f0a0-0000-7000-8000-000000000b51";
    static final String ZOE = "0190f0a0-0000-7000-8000-000000000b52";

    @Inject
    EnseignantsDeTest enseignants;

    @Inject
    ImagesDeTest images;

    @Inject
    Lexique lexique;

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
            entityManager.createNativeQuery("delete from sens_retenu").executeUpdate();
            entityManager.createNativeQuery("delete from preparation").executeUpdate();
            entityManager.createNativeQuery("delete from sens").executeUpdate();
            entityManager.createNativeQuery("delete from mot").executeUpdate();
        });
    }

    // --- Lecture et détection ---

    @Test
    void unMotExistantAPlusieursSensEstASensAChoisir() {
        MotVue loup = mot("loup");
        UUID animal = sensIllustre(loup, "animal", "nom", CLAIRE);
        UUID mechant = sensIllustre(loup, "méchant", "nom", ZOE, "versee");
        Paire paire = paire(CLAIRE, "le loup");

        lirePaire(paire)
                .body("motPropose", equalTo("le loup"))
                .body("ecartee", equalTo(false))
                .body("typeImage", equalTo("inconnu"))
                .body("motManquant", equalTo(false))
                .body("detection.forme", equalTo("loup"))
                .body("detection.motId", equalTo(loup.id().toString()))
                .body("detection.sens", hasSize(2))
                .body("detection.sens.id", containsInAnyOrder(animal.toString(), mechant.toString()))
                .body("detection.sens[0].libelle", equalTo("animal"))
                .body("detection.sens[0].categorie", equalTo("nom"))
                .body("detection.sens[0].aCompleter", equalTo(false))
                .body("sensChoisi", nullValue())
                .body("sensAChoisir", equalTo(true));
    }

    @Test
    void leSensUniqueDUnMotExistantEstChoisiDOffice() {
        UUID cuisson = sensIllustre(mot("four"), "cuisson", "nom", CLAIRE);

        lirePaire(paire(CLAIRE, "four"))
                .body("detection.sens", hasSize(1))
                .body("sensChoisi.sensId", equalTo(cuisson.toString()))
                .body("sensChoisi.nouveauSens", nullValue())
                .body("sensAChoisir", equalTo(false));
    }

    @Test
    void unMotNouveauNAAucunSensAChoisir() {
        lirePaire(paire(CLAIRE, "gnou"))
                .body("detection.forme", equalTo("gnou"))
                .body("detection.motId", nullValue())
                .body("detection.sens", empty())
                .body("sensChoisi", nullValue())
                .body("sensAChoisir", equalTo(false));
    }

    @Test
    void leMotDUneCollegueIllustreSeulementEnPriveEstUnMotNouveau() {
        sensIllustre(mot("zèbre"), "animal", "nom", ZOE, "privee");

        lirePaire(paire(CLAIRE, "zèbre"))
                .body("detection.motId", nullValue())
                .body("detection.sens", empty())
                .body("sensAChoisir", equalTo(false));
    }

    @Test
    void unMotDeFormeVoisineNEstPasLeMotDeLaPaire() {
        sensIllustre(mot("côte"), "corps", "nom", CLAIRE);

        lirePaire(paire(CLAIRE, "cote")).body("detection.motId", nullValue());
    }

    @Test
    void chaquePaireDUnBrouillonALaDetectionDeSonPropreMot() {
        MotVue loup = mot("loup");
        UUID animal = sensIllustre(loup, "animal", "nom", CLAIRE);
        UUID mechant = sensIllustre(loup, "méchant", "nom", CLAIRE);
        MotVue four = mot("four");
        UUID cuisson = sensIllustre(four, "cuisson", "nom", CLAIRE);
        List<Paire> paires = paires(CLAIRE, "loup", "four", "le loup");

        given().when().get("/api/imports/" + paires.get(0).brouillon())
                .then()
                .statusCode(200)
                .rootPath("fichiers[0]")
                .body("paires.id", contains(paires.stream().map(paire -> paire.paire().toString()).toArray()))
                .body("paires[0].detection.motId", equalTo(loup.id().toString()))
                .body("paires[0].detection.sens.id", contains(animal.toString(), mechant.toString()))
                .body("paires[0].sensChoisi", nullValue())
                .body("paires[0].sensAChoisir", equalTo(true))
                .body("paires[1].detection.motId", equalTo(four.id().toString()))
                .body("paires[1].detection.sens.id", contains(cuisson.toString()))
                .body("paires[1].sensChoisi.sensId", equalTo(cuisson.toString()))
                .body("paires[1].sensAChoisir", equalTo(false))
                .body("paires[2].detection.motId", equalTo(loup.id().toString()))
                .body("paires[2].detection.sens.id", contains(animal.toString(), mechant.toString()))
                .body("paires[2].sensChoisi", nullValue())
                .body("paires[2].sensAChoisir", equalTo(true));
    }

    @Test
    void unSensRetenuDansUnePreparationEstVisibleEtSeChoisit() {
        MotVue poule = mot("poule");
        sensIllustre(poule, "oiseau", "nom", CLAIRE);
        UUID rousse = QuarkusTransaction.requiringNew()
                .call(() -> lexique.obtenirOuCreerSens(poule.id(), "rousse", "adjectif")).id();
        images.sensRetenu(rousse, UUID.fromString(CLAIRE), UUID.randomUUID());
        Paire paire = paire(CLAIRE, "poule");

        lirePaire(paire)
                .body("detection.sens.libelle", contains("oiseau", "rousse"))
                .body("sensAChoisir", equalTo(true));
        choisirSens(paire, rousse).statusCode(200).body("sensChoisi.sensId", equalTo(rousse.toString()));
    }

    @Test
    void unSensEnregistreDevenuInvisibleEstIgnore() {
        MotVue loup = mot("loup");
        UUID animal = sensIllustre(loup, "animal", "nom", CLAIRE);
        UUID mechant = QuarkusTransaction.requiringNew()
                .call(() -> lexique.obtenirOuCreerSens(loup.id(), "méchant", "nom")).id();
        UUID deZoe = images.image(UUID.fromString(ZOE), mechant, "versee", "image_libre", "cc0_domaine_public",
                "site web", null, null);
        Paire paire = paire(CLAIRE, "loup");
        choisirSens(paire, mechant).statusCode(200).body("sensChoisi.sensId", equalTo(mechant.toString()));

        QuarkusTransaction.requiringNew().run(() -> entityManager
                .createNativeQuery("update image set etat = 'privee' where id = :id")
                .setParameter("id", deZoe).executeUpdate());

        lirePaire(paire)
                .body("detection.sens.id", contains(animal.toString()))
                .body("sensChoisi.sensId", equalTo(animal.toString()))
                .body("sensAChoisir", equalTo(false));
    }

    @Test
    void lesSensDetectesSontClassesParLibelleACompleterEnDernier() {
        MotVue chat = mot("chat");
        sensIllustre(chat, "nom de famille", "nom", CLAIRE);
        sensIllustre(chat, "à compléter", null, CLAIRE);
        sensIllustre(chat, "élan", "nom", CLAIRE);
        sensIllustre(chat, "animal", "nom", CLAIRE);

        lirePaire(paire(CLAIRE, "chat"))
                .body("detection.sens.libelle", contains("animal", "élan", "nom de famille", "à compléter"))
                .body("detection.sens.aCompleter", contains(false, false, false, true));
    }

    @Test
    void unMotExistantDUnSeulCaractereEstDetecte() {
        MotVue y = mot("y");
        UUID lettre = sensIllustre(y, "lettre", "nom", CLAIRE);

        lirePaire(paire(CLAIRE, "y"))
                .body("detection.forme", equalTo("y"))
                .body("detection.motId", equalTo(y.id().toString()))
                .body("sensChoisi.sensId", equalTo(lettre.toString()));
    }

    @Test
    void leDepotRendLaDetectionDeSesPaires() {
        UUID cuisson = sensIllustre(mot("four"), "cuisson", "nom", CLAIRE);
        String brouillon = given().when().post("/api/imports").then().statusCode(201).extract().path("id");

        given().multiPart("fichier", "four.docx", docx(document -> {
            image(document.createParagraph(), FichiersDeTest.png(400, 300));
            texte(document.createParagraph(), "le four");
        }), "application/octet-stream")
                .when().post("/api/imports/" + brouillon + "/fichiers")
                .then()
                .statusCode(201)
                .body("paires[0].typeImage", equalTo("inconnu"))
                .body("paires[0].detection.forme", equalTo("four"))
                .body("paires[0].sensChoisi.sensId", equalTo(cuisson.toString()));
    }

    // --- Correction ---

    @Test
    void laCorrectionEnregistreLeMotEtRecalculeLaDetection() {
        MotVue loup = mot("loup");
        sensIllustre(loup, "animal", "nom", CLAIRE);
        sensIllustre(loup, "méchant", "nom", CLAIRE);
        Paire paire = paire(CLAIRE, "lou");

        corriger(paire, "  le   loup ")
                .statusCode(200)
                .body("id", equalTo(paire.paire().toString()))
                .body("motPropose", equalTo("le loup"))
                .body("detection.forme", equalTo("loup"))
                .body("detection.motId", equalTo(loup.id().toString()))
                .body("sensAChoisir", equalTo(true));
        lirePaire(paire).body("motPropose", equalTo("le loup"));
    }

    @Test
    void laCorrectionEffaceLeSensChoisiPuisReprendLeSensUnique() {
        UUID cuisson = sensIllustre(mot("four"), "cuisson", "nom", CLAIRE);
        Paire paire = paire(CLAIRE, "four");
        choisirNouveauSens(paire, "boulangerie", "nom").statusCode(200)
                .body("sensChoisi.nouveauSens.libelle", equalTo("boulangerie"));

        corriger(paire, "le four")
                .statusCode(200)
                .body("sensChoisi.sensId", equalTo(cuisson.toString()))
                .body("sensChoisi.nouveauSens", nullValue());
        corriger(paire, "gnou")
                .statusCode(200)
                .body("detection.motId", nullValue())
                .body("sensChoisi", nullValue());
    }

    @Test
    void unMotVideEstUnMotManquant() {
        Paire paire = paire(CLAIRE, "loup");

        corriger(paire, "").statusCode(200)
                .body("motPropose", equalTo(""))
                .body("motManquant", equalTo(true))
                .body("detection", nullValue())
                .body("sensChoisi", nullValue())
                .body("sensAChoisir", equalTo(false));
        corriger(paire, "  ").statusCode(200).body("motManquant", equalTo(true));
        lirePaire(paire).body("motManquant", equalTo(true)).body("detection", nullValue());
    }

    @Test
    void unMotTropLongEstRefuse() {
        Paire paire = paire(CLAIRE, "loup");

        refus(corriger(paire, "le " + "a".repeat(101)), 400, "importation.mot_invalide");
        corriger(paire, "le " + "a".repeat(100)).statusCode(200);
        refus(given().contentType(ContentType.JSON).body(new HashMap<>())
                .when().patch(adresse(paire)).then(), 400, "requete.invalide");
    }

    // --- Choix du Sens ---

    @Test
    void leChoixDUnSensVisibleLeRetient() {
        MotVue loup = mot("loup");
        sensIllustre(loup, "animal", "nom", CLAIRE);
        UUID mechant = sensIllustre(loup, "méchant", "nom", CLAIRE);
        Paire paire = paire(CLAIRE, "loup");

        choisirSens(paire, mechant)
                .statusCode(200)
                .body("sensChoisi.sensId", equalTo(mechant.toString()))
                .body("sensChoisi.nouveauSens", nullValue())
                .body("sensAChoisir", equalTo(false));
        lirePaire(paire).body("sensChoisi.sensId", equalTo(mechant.toString()));
    }

    @Test
    void unSensInvisibleOuDUnAutreMotEstRefuse() {
        MotVue loup = mot("loup");
        sensIllustre(loup, "animal", "nom", CLAIRE);
        UUID prive = sensIllustre(loup, "méchant", "nom", ZOE, "privee");
        UUID chevre = sensIllustre(mot("chèvre"), "animal", "nom", CLAIRE);
        Paire paire = paire(CLAIRE, "loup");

        refus(choisirSens(paire, prive), 400, "importation.sens_invalide");
        refus(choisirSens(paire, chevre), 400, "importation.sens_invalide");
        refus(choisirSens(paire, UUID.randomUUID()), 400, "importation.sens_invalide");
        refus(choisirSens(paire(CLAIRE, "gnou"), chevre), 400, "importation.sens_invalide");
    }

    @Test
    void unNouveauSensEstRetenuSansEtreCree() {
        MotVue loup = mot("loup");
        sensIllustre(loup, "animal", "nom", CLAIRE);
        sensIllustre(loup, "méchant", "nom", CLAIRE);
        long sens = nombre("select count(*) from sens");

        choisirNouveauSens(paire(CLAIRE, "loup"), "  personnage ", "nom")
                .statusCode(200)
                .body("sensChoisi.sensId", nullValue())
                .body("sensChoisi.nouveauSens.libelle", equalTo("personnage"))
                .body("sensChoisi.nouveauSens.categorie", equalTo("nom"))
                .body("sensAChoisir", equalTo(false));
        choisirNouveauSens(paire(CLAIRE, "gnou"), "animal", "nom")
                .statusCode(200)
                .body("sensChoisi.nouveauSens.libelle", equalTo("animal"));
        assertEquals(sens, nombre("select count(*) from sens"));
    }

    @Test
    void unLibelleRefuseEstSignale() {
        Paire paire = paire(CLAIRE, "gnou");

        refus(choisirNouveauSens(paire, "à compléter", "nom"), 400, "sens.libelle_invalide");
        refus(choisirNouveauSens(paire, "a".repeat(41), "nom"), 400, "sens.libelle_invalide");
        refus(choisirNouveauSens(paire, " ", "nom"), 400, "sens.libelle_invalide");
        refus(choisirNouveauSens(paire, "animal", "pronom"), 400, "requete.invalide");
        choisirNouveauSens(paire, "a".repeat(40), "nom").statusCode(200);
    }

    @Test
    void unSensExistantEtUnNouveauSensEnsembleSontRefuses() {
        UUID cuisson = sensIllustre(mot("four"), "cuisson", "nom", CLAIRE);
        Paire paire = paire(CLAIRE, "four");

        refus(given().contentType(ContentType.JSON)
                .body(Map.of("sensId", cuisson.toString(), "nouveauSens", Map.of("libelle", "a", "categorie", "nom")))
                .when().put(adresse(paire) + "/sens").then(), 400, "requete.invalide");
        refus(given().contentType(ContentType.JSON).body(new HashMap<>())
                .when().put(adresse(paire) + "/sens").then(), 400, "requete.invalide");
    }

    @Test
    void unePaireSansMotNePrendPasDeSens() {
        refus(choisirNouveauSens(paire(CLAIRE, ""), "animal", "nom"), 400, "importation.mot_manquant");
    }

    // --- Écart ---

    @Test
    void ecarterEtRetablirSontIdempotents() {
        Paire paire = paire(CLAIRE, "loup");

        ecarter(paire).statusCode(204);
        ecarter(paire).statusCode(204);
        lirePaire(paire).body("ecartee", equalTo(true));
        retablir(paire).statusCode(204);
        retablir(paire).statusCode(204);
        lirePaire(paire).body("ecartee", equalTo(false));
    }

    @Test
    void unePaireEcarteeNEstPasASensAChoisir() {
        MotVue loup = mot("loup");
        sensIllustre(loup, "animal", "nom", CLAIRE);
        sensIllustre(loup, "méchant", "nom", CLAIRE);
        Paire paire = paire(CLAIRE, "loup");

        ecarter(paire).statusCode(204);
        lirePaire(paire).body("ecartee", equalTo(true)).body("sensAChoisir", equalTo(false));
        retablir(paire).statusCode(204);
        lirePaire(paire).body("sensAChoisir", equalTo(true));
    }

    // --- Accès ---

    @Test
    void laPaireDUneCollegueOuDUnAutreBrouillonEstIntrouvable() {
        Paire deZoe = paire(ZOE, "loup");
        Paire autre = paire(CLAIRE, "loup");
        Paire melangee = new Paire(paire(CLAIRE, "chèvre").brouillon(), autre.paire());

        for (Paire paire : new Paire[] { deZoe, melangee }) {
            refus(corriger(paire, "chat"), 404, "ressource.introuvable");
            refus(choisirNouveauSens(paire, "animal", "nom"), 404, "ressource.introuvable");
            refus(ecarter(paire), 404, "ressource.introuvable");
            refus(retablir(paire), 404, "ressource.introuvable");
        }
        lirePaire(autre).body("motPropose", equalTo("loup")).body("ecartee", equalTo(false));
    }

    @Test
    void unBrouillonClosRefuseChaqueEcriture() {
        Paire paire = paire(CLAIRE, "loup");
        QuarkusTransaction.requiringNew().run(() -> entityManager
                .createNativeQuery("update import_brouillon set etat = 'valide' where id = :id")
                .setParameter("id", paire.brouillon()).executeUpdate());

        refus(corriger(paire, "chat"), 409, "importation.brouillon_clos");
        refus(choisirNouveauSens(paire, "animal", "nom"), 409, "importation.brouillon_clos");
        refus(ecarter(paire), 409, "importation.brouillon_clos");
        refus(retablir(paire), 409, "importation.brouillon_clos");
    }

    // --- Critères d'acceptation ---

    @Test
    void laVerificationNeCreeNiMotNiSens() {
        MotVue loup = mot("loup");
        sensIllustre(loup, "animal", "nom", CLAIRE);
        UUID mechant = sensIllustre(loup, "méchant", "nom", CLAIRE);
        long mots = nombre("select count(*) from mot");
        long sens = nombre("select count(*) from sens");
        Paire paire = paire(CLAIRE, "chat");

        corriger(paire, "un ours tout neuf").statusCode(200);
        choisirNouveauSens(paire, "animal", "nom").statusCode(200);
        corriger(paire, "loup").statusCode(200);
        choisirSens(paire, mechant).statusCode(200);
        ecarter(paire).statusCode(204);
        retablir(paire).statusCode(204);

        assertEquals(mots, nombre("select count(*) from mot"));
        assertEquals(sens, nombre("select count(*) from sens"));
    }

    // --- Outils ---

    /** Paire d'un brouillon : identifiants du brouillon et de la paire. */
    record Paire(UUID brouillon, UUID paire) {
    }

    /** Brouillon en cours de {@code proprietaire} avec un fichier et une seule paire de ce Mot proposé. */
    private Paire paire(String proprietaire, String motPropose) {
        return paires(proprietaire, motPropose).get(0);
    }

    /** Brouillon en cours de {@code proprietaire} avec un fichier et une paire par Mot proposé, dans cet ordre. */
    private List<Paire> paires(String proprietaire, String... motsProposes) {
        return QuarkusTransaction.requiringNew().call(() -> {
            // Un seul brouillon en cours par enseignant (story 5.5) : le précédent est abandonné.
            entityManager.createNativeQuery("update import_brouillon set etat = 'abandonne', clos_le = now()"
                    + " where proprietaire_id = :proprietaire and etat = 'en_cours'")
                    .setParameter("proprietaire", UUID.fromString(proprietaire)).executeUpdate();
            UUID brouillon = (UUID) entityManager.createNativeQuery("insert into import_brouillon (proprietaire_id)"
                    + " values (:proprietaire) returning id")
                    .setParameter("proprietaire", UUID.fromString(proprietaire)).getSingleResult();
            UUID fichier = (UUID) entityManager.createNativeQuery("insert into import_fichier (brouillon_id, nom, ordre,"
                    + " statut) values (:brouillon, 'a.docx', 1, 'extrait') returning id")
                    .setParameter("brouillon", brouillon).getSingleResult();
            List<Paire> paires = new ArrayList<>();
            for (String motPropose : motsProposes) {
                UUID paire = (UUID) entityManager.createNativeQuery("insert into import_paire (fichier_id, ordre,"
                        + " mot_propose, octets, miniature, type_mime, largeur, hauteur, empreinte) values (:fichier,"
                        + " :ordre, :mot, '\\x01', '\\x02', 'image/png', 1, 1, repeat('a', 64)) returning id")
                        .setParameter("fichier", fichier).setParameter("ordre", paires.size() + 1)
                        .setParameter("mot", motPropose).getSingleResult();
                paires.add(new Paire(brouillon, paire));
            }
            return paires;
        });
    }

    private MotVue mot(String forme) {
        return QuarkusTransaction.requiringNew().call(() -> lexique.obtenirOuCreerMot(forme));
    }

    private UUID sensIllustre(MotVue mot, String libelle, String categorie, String proprietaire) {
        return sensIllustre(mot, libelle, categorie, proprietaire, "privee");
    }

    /** Sens de ce Mot, illustré par une Image de {@code proprietaire} à cet état. */
    private UUID sensIllustre(MotVue mot, String libelle, String categorie, String proprietaire, String etat) {
        UUID sens = QuarkusTransaction.requiringNew()
                .call(() -> lexique.obtenirOuCreerSens(mot.id(), libelle, categorie)).id();
        images.image(UUID.fromString(proprietaire), sens, etat, "image_libre", "cc0_domaine_public", "site web", null,
                null);
        return sens;
    }

    private static String adresse(Paire paire) {
        return "/api/imports/" + paire.brouillon() + "/paires/" + paire.paire();
    }

    private static ValidatableResponse lirePaire(Paire paire) {
        return given().when().get("/api/imports/" + paire.brouillon())
                .then()
                .statusCode(200)
                .rootPath("fichiers[0].paires[0]")
                .body("id", equalTo(paire.paire().toString()));
    }

    private static ValidatableResponse corriger(Paire paire, String motPropose) {
        return given().contentType(ContentType.JSON).body(Map.of("motPropose", motPropose))
                .when().patch(adresse(paire)).then();
    }

    private static ValidatableResponse choisirSens(Paire paire, UUID sensId) {
        return given().contentType(ContentType.JSON).body(Map.of("sensId", sensId.toString()))
                .when().put(adresse(paire) + "/sens").then();
    }

    private static ValidatableResponse choisirNouveauSens(Paire paire, String libelle, String categorie) {
        return given().contentType(ContentType.JSON)
                .body(Map.of("nouveauSens", Map.of("libelle", libelle, "categorie", categorie)))
                .when().put(adresse(paire) + "/sens").then();
    }

    private static ValidatableResponse ecarter(Paire paire) {
        return given().when().put(adresse(paire) + "/ecart").then();
    }

    private static ValidatableResponse retablir(Paire paire) {
        return given().when().delete(adresse(paire) + "/ecart").then();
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
}
