package fr.corpusmots.importation.api;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.corpusmots.commun.api.EnseignantsDeTest;
import fr.corpusmots.commun.api.ProblemeDto;
import fr.corpusmots.importation.service.PurgeImports;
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
import io.restassured.response.ValidatableResponse;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Validation des paires d'un brouillon d'Import (story 5.4, partie 1) : une Image {@code privee} par paire, idempotente,
 * lien facultatif à une Préparation, passage du brouillon à {@code valide} et purge. Une méthode par ligne de la
 * matrice de la spec, avec une collègue (Zoé).
 */
@QuarkusTest
@TestSecurity(user = ValidationImportResourceTest.CLAIRE)
@OidcSecurity(claims = @Claim(key = "sub", value = ValidationImportResourceTest.CLAIRE))
class ValidationImportResourceTest {

    static final String CLAIRE = "0190f0a0-0000-7000-8000-000000000b71";
    static final String ZOE = "0190f0a0-0000-7000-8000-000000000b72";

    @Inject
    EnseignantsDeTest enseignants;

    @Inject
    ReferentielsDeTest referentiels;

    @Inject
    ImagesDeTest images;

    @Inject
    Lexique lexique;

    @Inject
    PurgeImports purge;

    @Inject
    EntityManager entityManager;

    private UUID loupAlbum;
    private UUID chevreAlbum;
    private UUID moduleCouleurs;
    private UUID automne;
    private UUID loupTheme;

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
            entityManager.createNativeQuery("drop trigger if exists echec_validation on image").executeUpdate();
            entityManager.createNativeQuery("drop function if exists echec_validation()").executeUpdate();
        });
        referentiels.effacer();
        loupAlbum = referentiels.album("Le loup qui voulait changer de couleur", "Orianne Lallemand");
        chevreAlbum = referentiels.album("La chèvre biquette", "Françoise Bobe");
        moduleCouleurs = referentiels.module(chevreAlbum, "Les couleurs", 1);
        automne = referentiels.theme("Automne");
        loupTheme = referentiels.theme("loup");
    }

    // --- Paire simple, Mot et Sens ---

    @Test
    void unePaireSimpleDevientUneImagePriveeClasseeSurLeSensUnique() {
        UUID cuisson = sensIllustre(mot("four"), "cuisson", "nom", CLAIRE);
        Paire paire = paire(CLAIRE, "le four");
        completer(paire, Map.of("sections", List.of("ms", "gs"), "moduleId", moduleCouleurs,
                "themeIds", List.of(automne), "typeImage", "image_libre", "source", "ARASAAC",
                "licence", "arasaac_cc_by_nc_sa"));

        String imageId = valider(paire).statusCode(200)
                .body("motExistant", equalTo(true))
                .body("sensId", equalTo(cuisson.toString()))
                .body("preparation", equalTo("aucune"))
                .body("brouillonValide", equalTo(true))
                .extract().path("imageId");

        UUID image = UUID.fromString(imageId);
        assertEquals("privee", texte("select etat from image where id = '" + image + "'"));
        assertEquals(CLAIRE, texte("select cast(proprietaire_id as text) from image where id = '" + image + "'"));
        assertEquals(cuisson.toString(), texte("select cast(sens_id as text) from image where id = '" + image + "'"));
        assertEquals(paire.paire().toString(),
                texte("select cast(import_paire_id as text) from image where id = '" + image + "'"));
        given().when().get("/api/images/" + image).then().statusCode(200)
                .body("etat", equalTo("privee"))
                .body("typeImage", equalTo("image_libre"))
                .body("licence", equalTo("arasaac_cc_by_nc_sa"))
                .body("source", equalTo("ARASAAC"))
                .body("sections", contains("ms", "gs"))
                .body("module.id", equalTo(moduleCouleurs.toString()))
                .body("themes.id", contains(automne.toString()));
        assertEquals(0, nombre("select count(*) from image where etat = 'versee'"));
    }

    @Test
    void lesImagesImporteesSontFiltrablesDansMesMots() {
        List<Paire> deux = paires(CLAIRE, "loup", "chèvre");
        completer(deux.get(0), Map.of("typeImage", "image_album", "albumId", loupAlbum, "sections", List.of("ps"),
                "themeIds", List.of(loupTheme)));
        completer(deux.get(1), Map.of("sections", List.of("gs"), "themeIds", List.of(automne)));
        String imageAlbum = valider(deux.get(0)).statusCode(200).extract().path("imageId");
        String imageChevre = valider(deux.get(1)).statusCode(200).body("brouillonValide", equalTo(true))
                .extract().path("imageId");

        banque("section", "ps").body("elements.id", contains(imageAlbum));
        banque("section", "gs").body("elements.id", contains(imageChevre));
        banque("themeId", automne.toString()).body("elements.id", contains(imageChevre));
        banque("albumId", loupAlbum.toString()).body("elements.id", contains(imageAlbum))
                .body("elements[0].etat", equalTo("privee"));
    }

    @Test
    void unMotNouveauEstCreeAvecLeSensACompleter() {
        Paire paire = paire(CLAIRE, "citrouille");

        String sensId = valider(paire).statusCode(200)
                .body("motExistant", equalTo(false))
                .body("motId", notNullValue())
                .extract().path("sensId");

        assertEquals("citrouille", texte("select m.forme from mot m join sens s on s.mot_id = m.id where s.id = '"
                + sensId + "'"));
        assertEquals("à compléter", texte("select libelle from sens where id = '" + sensId + "'"));
        assertEquals(1, nombre("select count(*) from image"));
    }

    @Test
    void unNouveauSensChoisiEstCreeOuReutilise() {
        Paire paire = paire(CLAIRE, "souris");
        choisirNouveauSens(paire, "animal", "nom").statusCode(200);

        String sensId = valider(paire).statusCode(200).extract().path("sensId");
        assertEquals("animal", texte("select libelle from sens where id = '" + sensId + "'"));
        assertEquals("nom", texte("select categorie from sens where id = '" + sensId + "'"));

        // Le même libellé, choisi comme nouveau Sens sur une autre paire du même Mot, réutilise ce Sens.
        Paire autre = paire(CLAIRE, "souris");
        choisirNouveauSens(autre, "Animal", "verbe").statusCode(200);
        valider(autre).statusCode(200).body("sensId", equalTo(sensId));
        assertEquals(1, nombre("select count(*) from sens s join mot m on m.id = s.mot_id where m.forme = 'souris'"));
    }

    @Test
    void leMotCreeParUneCollegueEntreTempsEstRepris() {
        Paire paire = paire(CLAIRE, "zèbre");
        lirePaire(paire).body("detection.motId", nullValue());
        MotVue zebre = mot("zèbre");
        sensIllustre(zebre, "animal", "nom", ZOE, "privee");

        String sensId = valider(paire).statusCode(200)
                .body("motId", equalTo(zebre.id().toString()))
                .body("motExistant", equalTo(true))
                .extract().path("sensId");
        assertEquals(1, nombre("select count(*) from mot where forme = 'zèbre'"));
        // Le Sens de Zoé, invisible de Claire, n'est pas pris : Sens par défaut « à compléter ».
        assertEquals("à compléter", texte("select libelle from sens where id = '" + sensId + "'"));

        Paire gnou = paire(CLAIRE, "gnou");
        MotVue motGnou = mot("gnou");
        sensIllustre(motGnou, "animal", "nom", ZOE, "versee");
        sensIllustre(motGnou, "mot fléché", "nom", ZOE, "versee");
        bloquante(valider(gnou), "sens_a_choisir");
        assertEquals(1, nombre("select count(*) from image where proprietaire_id = '" + CLAIRE + "'"));
    }

    // --- Paires bloquantes ---

    @Test
    void unePaireBloquanteEstRefuseeAvecSaRaisonSansRienCreer() {
        MotVue loup = mot("loup");
        sensIllustre(loup, "animal", "nom", CLAIRE);
        sensIllustre(loup, "méchant", "nom", CLAIRE);
        long mots = nombre("select count(*) from mot");
        long sens = nombre("select count(*) from sens");
        List<Paire> paires = paires(CLAIRE, "", "x".repeat(101), "loup", "chat", "chien");
        completer(paires.get(3), Map.of("typeImage", "image_album"));
        ecarter(paires.get(4));

        bloquante(valider(paires.get(0)), "mot_manquant");
        bloquante(valider(paires.get(1)), "mot_invalide");
        bloquante(valider(paires.get(2)), "sens_a_choisir");
        bloquante(valider(paires.get(3)), "album_requis");
        bloquante(valider(paires.get(4)), "ecartee");

        assertEquals(2, nombre("select count(*) from image"));
        assertEquals(mots, nombre("select count(*) from mot"));
        assertEquals(sens, nombre("select count(*) from sens"));
        assertEquals(0, nombre("select count(*) from import_paire where image_id is not null"));
    }

    // --- Image d'album et référentiels ---

    @Test
    void uneImageDAlbumEstReduiteAvecLaLicenceImposeeEtSonAlbum() {
        Paire paire = paire(CLAIRE, "loup");
        grandeImage(paire);
        completer(paire, Map.of("typeImage", "image_album", "albumId", loupAlbum, "licence", "pixabay"));

        String imageId = valider(paire).statusCode(200).extract().path("imageId");

        assertTrue(nombre("select greatest(largeur, hauteur) from image_fichier where image_id = '" + imageId + "'")
                <= 400);
        given().when().get("/api/images/" + imageId).then().statusCode(200)
                .body("typeImage", equalTo("image_album"))
                .body("licence", equalTo("usage_pedagogique_album"))
                .body("albumOrigine.id", equalTo(loupAlbum.toString()));
    }

    @Test
    void uneImageDAlbumDontLAlbumAEteSupprimeEstBloquante() {
        Paire paire = paire(CLAIRE, "loup");
        completer(paire, Map.of("typeImage", "image_album", "albumId", loupAlbum));
        QuarkusTransaction.requiringNew().run(() -> entityManager
                .createNativeQuery("delete from album where id = :id").setParameter("id", loupAlbum).executeUpdate());

        bloquante(valider(paire), "album_requis");
        assertEquals(0, nombre("select count(*) from image"));
    }

    @Test
    void unModuleOuUnThemeSupprimeApresLeLotEstIgnore() {
        Paire paire = paire(CLAIRE, "loup");
        completer(paire, Map.of("moduleId", moduleCouleurs, "themeIds", List.of(automne, loupTheme)));
        QuarkusTransaction.requiringNew().run(() -> {
            entityManager.createNativeQuery("delete from module where id = :id").setParameter("id", moduleCouleurs)
                    .executeUpdate();
            entityManager.createNativeQuery("delete from theme where id = :id").setParameter("id", automne)
                    .executeUpdate();
        });

        String imageId = valider(paire).statusCode(200).extract().path("imageId");

        assertNull(texte("select cast(module_id as text) from image where id = '" + imageId + "'"));
        assertEquals(loupTheme.toString(),
                texte("select cast(theme_id as text) from image_theme where image_id = '" + imageId + "'"));
        assertEquals(1, nombre("select count(*) from image_theme where image_id = '" + imageId + "'"));
    }

    // --- Idempotence ---

    @Test
    void uneValidationRejoueeRendLaMemeImage() {
        List<Paire> paires = paires(CLAIRE, "loup", "chèvre");

        String premiere = valider(paires.get(0)).statusCode(200).body("brouillonValide", equalTo(false))
                .extract().path("imageId");
        valider(paires.get(0)).statusCode(200)
                .body("imageId", equalTo(premiere))
                .body("brouillonValide", equalTo(false));

        assertEquals(1, nombre("select count(*) from image"));
        lirePaire(paires.get(0)).body("imageId", equalTo(premiere));
        lirePaire(paires.get(1), 1).body("imageId", nullValue());
    }

    @Test
    void deuxValidationsSimultaneesNeCreentQuUneImage() throws Exception {
        List<Paire> paires = paires(CLAIRE, "loup", "chèvre");
        Paire paire = paires.get(0);
        CountDownLatch depart = new CountDownLatch(1);
        Callable<String> validation = () -> {
            depart.await();
            return valider(paire).statusCode(200).extract().path("imageId");
        };
        ExecutorService executeur = Executors.newFixedThreadPool(2);
        try {
            Future<String> une = executeur.submit(validation);
            Future<String> autre = executeur.submit(validation);
            depart.countDown();
            assertEquals(une.get(), autre.get());
        } finally {
            executeur.shutdownNow();
        }
        assertEquals(1, nombre("select count(*) from image"));
    }

    @Test
    void laDernierePaireValideLeBrouillon() {
        List<Paire> paires = paires(CLAIRE, "loup", "chèvre", "chat");
        ecarter(paires.get(2));

        valider(paires.get(0)).statusCode(200).body("brouillonValide", equalTo(false));
        lireBrouillon(paires.get(0)).body("etat", equalTo("en_cours"));
        assertNull(texte("select cast(clos_le as text) from import_brouillon where id = '"
                + paires.get(0).brouillon() + "'"));

        valider(paires.get(1)).statusCode(200).body("brouillonValide", equalTo(true));

        lireBrouillon(paires.get(0)).body("etat", equalTo("valide"))
                .body("fichiers[0].paires.imageId[2]", nullValue());
        assertNotNull(texte("select cast(clos_le as text) from import_brouillon where id = '"
                + paires.get(0).brouillon() + "'"));
        assertEquals(2, nombre("select count(*) from image"));
    }

    @Test
    void unRejeuApresLaValidationDuBrouillonRendLaMemeImage() {
        Paire paire = paire(CLAIRE, "loup");
        String imageId = valider(paire).statusCode(200).body("brouillonValide", equalTo(true))
                .extract().path("imageId");

        valider(paire).statusCode(200)
                .body("imageId", equalTo(imageId))
                .body("brouillonValide", equalTo(true));
        assertEquals(1, nombre("select count(*) from image"));
    }

    @Test
    void unePaireNonValideeDUnBrouillonClosEstRefusee() {
        List<Paire> paires = paires(CLAIRE, "loup", "chèvre");
        etat(paires.get(0).brouillon(), "valide");
        refus(valider(paires.get(0)), 409, "importation.brouillon_clos");

        List<Paire> abandonnees = paires(CLAIRE, "loup");
        etat(abandonnees.get(0).brouillon(), "abandonne");
        refus(valider(abandonnees.get(0)), 409, "importation.brouillon_clos");
        assertEquals(0, nombre("select count(*) from image"));
    }

    // --- Préparation ---

    @Test
    void leMotAbsentEstAjouteALaPreparationEtLImageLiee() {
        UUID preparation = preparation(CLAIRE);
        Paire paire = paire(CLAIRE, "citrouille");

        String sensId = valider(paire, preparation).statusCode(200)
                .body("preparation", equalTo("liee"))
                .extract().path("sensId");
        String imageId = texte("select cast(image_id as text) from import_paire where id = '" + paire.paire() + "'");

        assertEquals("nouvelle", texte("select origine from lien_image where image_id = '" + imageId + "'"));
        assertEquals(sensId, texte("select cast(sr.sens_id as text) from sens_retenu sr join preparation_mot pm"
                + " on pm.id = sr.preparation_mot_id where pm.preparation_id = '" + preparation + "'"));
        assertEquals(1, nombre("select count(*) from preparation_mot where preparation_id = '" + preparation + "'"));
    }

    @Test
    void laPreparationDUneCollegueOuInconnueEstIntrouvable() {
        Paire paire = paire(CLAIRE, "citrouille");
        refus(valider(paire, preparation(ZOE)), 404, "ressource.introuvable");
        refus(valider(paire, UUID.randomUUID()), 404, "ressource.introuvable");

        assertEquals(0, nombre("select count(*) from image"));
        assertEquals(0, nombre("select count(*) from mot"));
        lirePaire(paire).body("imageId", nullValue());
    }

    @Test
    void unMotDejaIllustreDansLaPreparationDonneUneImageNonLiee() {
        UUID cuisson = sensIllustre(mot("four"), "cuisson", "nom", CLAIRE);
        UUID illustration = UUID.fromString(texte("select cast(id as text) from image where sens_id = '" + cuisson
                + "'"));
        UUID preparation = preparation(CLAIRE);
        ajouterMot(preparation, Map.of("saisie", "four")).statusCode(201);
        assertEquals(1, images.nombreLiens(illustration, UUID.fromString(CLAIRE)));

        String imageId = valider(paire(CLAIRE, "four"), preparation).statusCode(200)
                .body("preparation", equalTo("non_liee"))
                .extract().path("imageId");

        assertEquals(0, nombre("select count(*) from lien_image where image_id = '" + imageId + "'"));
        assertEquals(1, images.nombreLiens(illustration, UUID.fromString(CLAIRE)));
        assertEquals("privee", texte("select etat from image where id = '" + imageId + "'"));
    }

    @Test
    void unMotQuiRetientUnAutreSensDansLaPreparationDonneUneImageNonLiee() {
        MotVue loup = mot("loup");
        UUID animal = sensIllustre(loup, "animal", "nom", CLAIRE);
        UUID preparation = preparation(CLAIRE);
        ajouterMot(preparation, Map.of("saisie", "loup", "motId", loup.id().toString(),
                "nouveauSens", Map.of("libelle", "méchant", "categorie", "nom"))).statusCode(201);
        Paire paire = paire(CLAIRE, "loup");
        choisirSens(paire, animal).statusCode(200);

        String imageId = valider(paire, preparation).statusCode(200)
                .body("preparation", equalTo("non_liee"))
                .body("sensId", equalTo(animal.toString()))
                .extract().path("imageId");

        assertEquals(0, nombre("select count(*) from lien_image where image_id = '" + imageId + "'"));
    }

    @Test
    void leMotDejaDansLaPreparationAvecLeMemeSensEtSansImageEstIllustre() {
        MotVue souris = mot("souris");
        UUID preparation = preparation(CLAIRE);
        ajouterMot(preparation, Map.of("saisie", "souris", "motId", souris.id().toString(),
                "nouveauSens", Map.of("libelle", "animal", "categorie", "nom"))).statusCode(201);
        Paire paire = paire(CLAIRE, "souris");

        String imageId = valider(paire, preparation).statusCode(200)
                .body("preparation", equalTo("liee"))
                .extract().path("imageId");

        assertEquals("animal", texte("select s.libelle from image i join sens s on s.id = i.sens_id where i.id = '"
                + imageId + "'"));
        assertEquals(1, nombre("select count(*) from preparation_mot where preparation_id = '" + preparation + "'"));
        assertEquals("nouvelle", texte("select origine from lien_image where image_id = '" + imageId + "'"));
    }

    @Test
    void unRejeuAvecPreparationRendLeMemeSort() {
        sensIllustre(mot("four"), "cuisson", "nom", CLAIRE);
        UUID preparation = preparation(CLAIRE);
        Paire liee = paire(CLAIRE, "citrouille");
        Map<String, Object> premiere = valider(liee, preparation).statusCode(200)
                .body("preparation", equalTo("liee")).extract().path("$");
        valider(liee, preparation).statusCode(200)
                .body("preparation", equalTo("liee"))
                .body("imageId", equalTo(premiere.get("imageId")))
                .body("motId", equalTo(premiere.get("motId")))
                .body("sensId", equalTo(premiere.get("sensId")))
                .body("motExistant", equalTo(false));

        ajouterMot(preparation, Map.of("saisie", "four")).statusCode(201);
        Paire nonLiee = paire(CLAIRE, "four");
        Map<String, Object> autre = valider(nonLiee, preparation).statusCode(200)
                .body("preparation", equalTo("non_liee")).extract().path("$");
        valider(nonLiee, preparation).statusCode(200)
                .body("preparation", equalTo("non_liee"))
                .body("motId", equalTo(autre.get("motId")))
                .body("sensId", equalTo(autre.get("sensId")))
                .body("motExistant", equalTo(true));
        assertEquals(1, nombre("select count(*) from lien_image where image_id = '" + premiere.get("imageId") + "'"));
    }

    @Test
    void unePreparationEnvoyeeSeulementAuRejeuEstLiee() {
        Paire paire = paire(CLAIRE, "citrouille");
        String imageId = valider(paire).statusCode(200).body("preparation", equalTo("aucune"))
                .extract().path("imageId");
        UUID preparation = preparation(CLAIRE);

        valider(paire, preparation).statusCode(200)
                .body("imageId", equalTo(imageId))
                .body("preparation", equalTo("liee"));
        assertEquals("nouvelle", texte("select origine from lien_image where image_id = '" + imageId + "'"));
        assertEquals(1, nombre("select count(*) from image"));
    }

    @Test
    void unRejeuAvecLaPreparationDUneCollegueEstIntrouvable() {
        Paire paire = paire(CLAIRE, "citrouille");
        valider(paire).statusCode(200);

        refus(valider(paire, preparation(ZOE)), 404, "ressource.introuvable");
        images.effacer();
        refus(valider(paire, preparation(ZOE)), 404, "ressource.introuvable");
    }

    @Test
    void unCorpsAbsentValideSansPreparationEtUnePreparationMalFormeeEstRefusee() {
        Paire paire = paire(CLAIRE, "citrouille");

        refus(given().contentType(ContentType.JSON).body(Map.of("preparationId", "pas-un-uuid"))
                .when().post(adresse(paire) + "/validation").then(), 400, "requete.invalide");
        given().contentType(ContentType.JSON).when().post(adresse(paire) + "/validation").then()
                .statusCode(200)
                .body("preparation", equalTo("aucune"));
    }

    @Test
    void unePhotoPersonnelleRecoitSaLicenceImposee() {
        Paire paire = paire(CLAIRE, "chat");
        completer(paire, Map.of("typeImage", "photo_personnelle", "licence", "pixabay"));

        String imageId = valider(paire).statusCode(200).extract().path("imageId");

        assertEquals("droits_auteur_enseignant", texte("select licence from image where id = '" + imageId + "'"));
        assertEquals("photo_personnelle", texte("select type_image from image where id = '" + imageId + "'"));
    }

    // --- Paire validée et écart ---

    @Test
    void unePaireValideeNeSeModifiePlus() {
        List<Paire> paires = paires(CLAIRE, "loup", "chèvre");
        Paire validee = paires.get(0);
        valider(validee).statusCode(200);

        refus(given().contentType(ContentType.JSON).body(Map.of("motPropose", "chat"))
                .when().patch(adresse(validee)).then(), 409, "importation.paire_validee");
        refus(choisirNouveauSens(validee, "animal", "nom"), 409, "importation.paire_validee");
        refus(given().when().put(adresse(validee) + "/ecart").then(), 409, "importation.paire_validee");
        refus(given().when().delete(adresse(validee) + "/ecart").then(), 409, "importation.paire_validee");
        List<String> ids = paires.stream().map(paire -> paire.paire().toString()).toList();
        refus(given().contentType(ContentType.JSON).body(Map.of("paireIds", ids, "sections", List.of("gs")))
                .when().patch("/api/imports/" + validee.brouillon() + "/paires").then(), 409,
                "importation.paire_validee");
        refus(given().contentType(ContentType.JSON).body(Map.of("paireIds", ids, "ecartee", true))
                .when().put("/api/imports/" + validee.brouillon() + "/paires/ecart").then(), 409,
                "importation.paire_validee");

        lirePaire(validee).body("motPropose", equalTo("loup")).body("ecartee", equalTo(false));
        lirePaire(paires.get(1), 1).body("sections", org.hamcrest.Matchers.empty())
                .body("ecartee", equalTo(false));
    }

    @Test
    void ecarterLaDernierePaireRestanteValideLeBrouillon() {
        List<Paire> paires = paires(CLAIRE, "loup", "chèvre", "chat");
        valider(paires.get(0)).statusCode(200).body("brouillonValide", equalTo(false));

        ecarter(paires.get(1));
        lireBrouillon(paires.get(0)).body("etat", equalTo("en_cours"));

        given().contentType(ContentType.JSON)
                .body(Map.of("paireIds", List.of(paires.get(2).paire().toString()), "ecartee", true))
                .when().put("/api/imports/" + paires.get(0).brouillon() + "/paires/ecart").then().statusCode(204);
        lireBrouillon(paires.get(0)).body("etat", equalTo("valide"));
        assertNotNull(texte("select cast(clos_le as text) from import_brouillon where id = '"
                + paires.get(0).brouillon() + "'"));

        Paire seule = paire(CLAIRE, "chien");
        ecarter(seule);
        lireBrouillon(seule).body("etat", equalTo("en_cours"));
    }

    // --- Échec partiel et accès ---

    @Test
    void uneValidationPartielleGardeLesImagesCreees() {
        List<Paire> paires = paires(CLAIRE, "loup", "chèvre");
        String premiere = valider(paires.get(0)).statusCode(200).extract().path("imageId");
        echecALaCreation(paires.get(1));

        valider(paires.get(1)).statusCode(500).contentType(ProblemeDto.MEDIA_TYPE);

        assertEquals(1, nombre("select count(*) from image"));
        lirePaire(paires.get(0)).body("imageId", equalTo(premiere));
        lirePaire(paires.get(1), 1).body("imageId", nullValue());
        lireBrouillon(paires.get(0)).body("etat", equalTo("en_cours"));

        QuarkusTransaction.requiringNew().run(() -> entityManager
                .createNativeQuery("drop trigger echec_validation on image").executeUpdate());
        String seconde = valider(paires.get(1)).statusCode(200).body("brouillonValide", equalTo(true))
                .extract().path("imageId");
        assertNotEquals(premiere, seconde);
    }

    @Test
    void laPaireDUneCollegueEstIntrouvable() {
        Paire deZoe = paire(ZOE, "loup");
        Paire deClaire = paire(CLAIRE, "chèvre");

        refus(valider(deZoe), 404, "ressource.introuvable");
        refus(valider(new Paire(deClaire.brouillon(), deZoe.paire())), 404, "ressource.introuvable");
        refus(valider(new Paire(UUID.randomUUID(), deClaire.paire())), 404, "ressource.introuvable");
        assertEquals(0, nombre("select count(*) from image"));
    }

    // --- Purge ---

    @Test
    void laPurgeEffaceLesBrouillonsClosDepuisPlusDeTrenteJoursSansToucherAuxImages() {
        Paire ancien = paire(CLAIRE, "loup");
        completer(ancien, Map.of("sections", List.of("ps"), "themeIds", List.of(automne)));
        String imageId = valider(ancien).statusCode(200).extract().path("imageId");
        Paire recent = paire(CLAIRE, "chèvre");
        valider(recent).statusCode(200);
        Paire abandonne = paire(CLAIRE, "chien");
        Paire enCours = paire(CLAIRE, "chat");
        QuarkusTransaction.requiringNew().run(() -> {
            closDepuis(ancien.brouillon(), 31);
            closDepuis(recent.brouillon(), 29);
            entityManager.createNativeQuery("update import_brouillon set cree_le = now() - interval '90 days',"
                    + " modifie_le = now() - interval '90 days' where id = :id")
                    .setParameter("id", enCours.brouillon()).executeUpdate();
            entityManager.createNativeQuery("update import_brouillon set etat = 'abandonne' where id = :id")
                    .setParameter("id", abandonne.brouillon()).executeUpdate();
            closDepuis(abandonne.brouillon(), 45);
        });

        purge.purger();

        assertEquals(0, nombre("select count(*) from import_brouillon where id in ('" + ancien.brouillon() + "', '"
                + abandonne.brouillon() + "')"));
        assertEquals(0, nombre("select count(*) from import_paire where id in ('" + ancien.paire() + "', '"
                + abandonne.paire() + "')"));
        assertEquals(0, nombre("select count(*) from import_fichier where brouillon_id = '" + ancien.brouillon()
                + "'"));
        assertEquals(0, nombre("select count(*) from import_paire_section where paire_id = '" + ancien.paire() + "'"));
        assertEquals(0, nombre("select count(*) from import_paire_theme where paire_id = '" + ancien.paire() + "'"));
        assertEquals(1, nombre("select count(*) from import_brouillon where id = '" + recent.brouillon() + "'"));
        assertEquals(1, nombre("select count(*) from import_brouillon where id = '" + enCours.brouillon() + "'"));
        assertEquals(1, nombre("select count(*) from image where id = '" + imageId + "'"));
        assertEquals(2, nombre("select count(*) from image"));
    }

    // --- Outils ---

    /** Paire d'un brouillon : identifiants du brouillon et de la paire. */
    record Paire(UUID brouillon, UUID paire) {
    }

    private Paire paire(String proprietaire, String motPropose) {
        return paires(proprietaire, motPropose).get(0);
    }

    /**
     * Brouillon en cours de {@code proprietaire} avec un fichier et une paire par Mot proposé, dans cet ordre ; chaque
     * paire porte une vraie image PNG de 10 × 10 px.
     */
    private List<Paire> paires(String proprietaire, String... motsProposes) {
        byte[] octets = FichiersDeTest.png(10, 10);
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
                        + " :ordre, :mot, :octets, :octets, 'image/png', 10, 10, repeat('a', 64)) returning id")
                        .setParameter("fichier", fichier).setParameter("ordre", paires.size() + 1)
                        .setParameter("mot", motPropose).setParameter("octets", octets).getSingleResult();
                paires.add(new Paire(brouillon, paire));
            }
            return paires;
        });
    }

    /** Remplace l'image de la paire par une image de 1000 × 800 px, réduite pour le type inconnu. */
    private void grandeImage(Paire paire) {
        byte[] octets = FichiersDeTest.png(1000, 800);
        QuarkusTransaction.requiringNew().run(() -> entityManager.createNativeQuery("update import_paire"
                + " set octets = :octets, largeur = 1000, hauteur = 800 where id = :id")
                .setParameter("octets", octets).setParameter("id", paire.paire()).executeUpdate());
    }

    /** Fait échouer en base la création de l'Image de cette paire, jusqu'à la suppression du déclencheur. */
    private void echecALaCreation(Paire paire) {
        QuarkusTransaction.requiringNew().run(() -> {
            entityManager.createNativeQuery("create function echec_validation() returns trigger language plpgsql as"
                    + " $$ begin if new.import_paire_id = '" + paire.paire() + "' then"
                    + " raise exception 'échec simulé'; end if; return new; end $$").executeUpdate();
            entityManager.createNativeQuery("create trigger echec_validation before insert on image"
                    + " for each row execute function echec_validation()").executeUpdate();
        });
    }

    private void etat(UUID brouillon, String etat) {
        QuarkusTransaction.requiringNew().run(() -> entityManager
                .createNativeQuery("update import_brouillon set etat = :etat, clos_le = now() where id = :id")
                .setParameter("etat", etat).setParameter("id", brouillon).executeUpdate());
    }

    private void closDepuis(UUID brouillon, int jours) {
        entityManager.createNativeQuery("update import_brouillon set clos_le = now() - make_interval(days => :jours)"
                + " where id = :id")
                .setParameter("jours", jours).setParameter("id", brouillon).executeUpdate();
    }

    private UUID preparation(String proprietaire) {
        return QuarkusTransaction.requiringNew().call(() -> (UUID) entityManager.createNativeQuery(
                "insert into preparation (proprietaire_id, album_id, section) values (:proprietaire, :album, 'ms')"
                        + " returning id")
                .setParameter("proprietaire", UUID.fromString(proprietaire))
                .setParameter("album", loupAlbum)
                .getSingleResult());
    }

    private MotVue mot(String forme) {
        return QuarkusTransaction.requiringNew().call(() -> lexique.obtenirOuCreerMot(forme));
    }

    private UUID sensIllustre(MotVue mot, String libelle, String categorie, String proprietaire) {
        return sensIllustre(mot, libelle, categorie, proprietaire, "privee");
    }

    /** Sens de ce Mot, illustré par une Image libre de {@code proprietaire} à cet état. */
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

    private static ValidatableResponse valider(Paire paire) {
        return given().contentType(ContentType.JSON).body(Map.of())
                .when().post(adresse(paire) + "/validation").then();
    }

    private static ValidatableResponse valider(Paire paire, UUID preparation) {
        return given().contentType(ContentType.JSON).body(Map.of("preparationId", preparation.toString()))
                .when().post(adresse(paire) + "/validation").then();
    }

    private static void completer(Paire paire, Map<String, Object> valeurs) {
        Map<String, Object> corps = new HashMap<>(valeurs);
        corps.put("paireIds", List.of(paire.paire().toString()));
        given().contentType(ContentType.JSON).body(corps)
                .when().patch("/api/imports/" + paire.brouillon() + "/paires").then().statusCode(200);
    }

    private static void ecarter(Paire paire) {
        given().when().put(adresse(paire) + "/ecart").then().statusCode(204);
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

    private static ValidatableResponse ajouterMot(UUID preparation, Map<String, Object> corps) {
        return given().contentType(ContentType.JSON).body(corps)
                .when().post("/api/preparations/" + preparation + "/mots").then();
    }

    private static ValidatableResponse lireBrouillon(Paire paire) {
        return given().when().get("/api/imports/" + paire.brouillon()).then().statusCode(200);
    }

    private static ValidatableResponse lirePaire(Paire paire) {
        return lirePaire(paire, 0);
    }

    /** Paire de rang {@code rang} (à partir de 0) du premier fichier, relue par {@code lireImport}. */
    private static ValidatableResponse lirePaire(Paire paire, int rang) {
        return lireBrouillon(paire)
                .rootPath("fichiers[0].paires[" + rang + "]")
                .body("id", equalTo(paire.paire().toString()));
    }

    private static ValidatableResponse banque(String filtre, String valeur) {
        return given().queryParam("provenance", "mes-mots").queryParam(filtre, valeur)
                .when().get("/api/images").then().statusCode(200);
    }

    private static void bloquante(ValidatableResponse reponse, String raison) {
        refus(reponse, 409, "importation.paire_bloquante");
        reponse.body("raison", equalTo(raison));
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
