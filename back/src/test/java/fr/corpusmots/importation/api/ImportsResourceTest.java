package fr.corpusmots.importation.api;

import static fr.corpusmots.importation.service.DocumentsDeTest.docx;
import static fr.corpusmots.importation.service.DocumentsDeTest.image;
import static fr.corpusmots.importation.service.DocumentsDeTest.pptx;
import static fr.corpusmots.importation.service.DocumentsDeTest.texte;
import static fr.corpusmots.importation.service.DocumentsDeTest.zone;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.corpusmots.commun.api.EnseignantsDeTest;
import fr.corpusmots.commun.api.ProblemeDto;
import fr.corpusmots.importation.service.DepotsImport;
import fr.corpusmots.importation.service.DocumentsDeTest;
import fr.corpusmots.importation.service.ImportFichierVue;
import fr.corpusmots.importation.service.PaireReduite;
import fr.corpusmots.vocabulaire.service.FichiersDeTest;
import fr.corpusmots.vocabulaire.service.ImageReduiteVue;
import fr.corpusmots.vocabulaire.service.ReductionImages;
import fr.corpusmots.vocabulaire.service.TypeImage;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.response.ValidatableResponse;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Status;
import jakarta.transaction.SystemException;
import jakarta.transaction.TransactionManager;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.apache.poi.common.usermodel.PictureType;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Dépôt de fichiers et extraction des paires (story 5.1, partie 1) : une ligne de test par ligne de la matrice de la
 * spec, avec une collègue (Zoé). Aucune Image, aucun Mot, aucun Sens n'est créé dans {@code vocabulaire}.
 */
@QuarkusTest
@TestSecurity(user = ImportsResourceTest.CLAIRE)
@OidcSecurity(claims = @Claim(key = "sub", value = ImportsResourceTest.CLAIRE))
class ImportsResourceTest {

    static final String CLAIRE = "0190f0a0-0000-7000-8000-000000000a51";
    static final String ZOE = "0190f0a0-0000-7000-8000-000000000a52";

    private static final byte[] A = FichiersDeTest.png(400, 300);
    private static final byte[] B = FichiersDeTest.png(401, 300);
    private static final byte[] C = FichiersDeTest.png(402, 300);
    private static final byte[] D = FichiersDeTest.png(403, 300);
    private static final byte[] LOGO = FichiersDeTest.pngTransparent(64, 64);

    @Inject
    EnseignantsDeTest enseignants;

    @Inject
    EntityManager entityManager;

    @Inject
    TransactionManager transactions;

    @Inject
    DepotsImport depots;

    @BeforeEach
    void donnees() {
        enseignants.seulsActifs(CLAIRE, ZOE);
        QuarkusTransaction.requiringNew().run(
                () -> entityManager.createNativeQuery("delete from import_brouillon").executeUpdate());
    }

    // --- Création et dépôt ---

    @Test
    void creerRendUnBrouillonEnCoursVide() {
        given().when().post("/api/imports")
                .then()
                .statusCode(201)
                .body("id", notNullValue())
                .body("etat", equalTo("en_cours"))
                .body("fichiers", empty());
    }

    @Test
    void unImagierWordEnTableauDonneUnePaireParImageAvecLeMotDuDessous() {
        byte[] fichier = docx(document -> {
            XWPFTable tableau = document.createTable(2, 3);
            byte[][] images = { A, B, C };
            String[] mots = { "le loup", "la chèvre", "le chou" };
            for (int colonne = 0; colonne < 3; colonne++) {
                image(tableau.getRow(0).getCell(colonne).getParagraphs().get(0), images[colonne]);
                tableau.getRow(1).getCell(colonne).setText(mots[colonne]);
            }
        });

        deposer(creer(), fichier, "imagier.docx")
                .statusCode(201)
                .body("id", notNullValue())
                .body("nom", equalTo("imagier.docx"))
                .body("ordre", equalTo(1))
                .body("statut", equalTo("extrait"))
                .body("codeProbleme", nullValue())
                .body("imagesIgnorees", equalTo(0))
                .body("paires.motPropose", contains("le loup", "la chèvre", "le chou"))
                .body("paires.ordre", contains(1, 2, 3))
                .body("paires[0].id", notNullValue())
                .body("paires[0].largeur", equalTo(400))
                .body("paires[0].hauteur", equalTo(300));
    }

    @Test
    void unWordEnParagraphesAssocieLImageAuParagrapheSuivant() {
        byte[] fichier = docx(document -> {
            image(document.createParagraph(), A);
            texte(document.createParagraph(), "  le   loup ");
        });

        deposer(creer(), fichier, "loup.docx").statusCode(201).body("paires.motPropose", contains("le loup"));
    }

    @Test
    void uneImageEtSonTexteDansLaMemeCelluleVontEnsemble() {
        byte[] fichier = docx(document -> {
            XWPFParagraph paragraphe = document.createTable(1, 1).getRow(0).getCell(0).getParagraphs().get(0);
            image(paragraphe, A);
            texte(paragraphe, " chat");
        });

        deposer(creer(), fichier, "chat.docx").statusCode(201).body("paires.motPropose", contains("chat"));
    }

    @Test
    void unImagierPowerPointAssocieChaqueImageALaZoneLaPlusProche() {
        byte[] fichier = pptx(presentation -> {
            XSLFSlide diapositive = presentation.createSlide();
            byte[][] images = { A, B, C, D };
            String[] mots = { "loup", "chèvre", "chou", "passeur" };
            for (int rang = 0; rang < 4; rang++) {
                image(presentation, diapositive, images[rang], 20 + rang * 170, 40, 150, 150);
                zone(diapositive, mots[rang], 20 + rang * 170, 200, 150, 40);
            }
        });

        deposer(creer(), fichier, "imagier.pptx")
                .statusCode(201)
                .body("statut", equalTo("extrait"))
                .body("paires.motPropose", contains("loup", "chèvre", "chou", "passeur"));
    }

    @Test
    void uneImageSansTexteVoisinALeMotProposeVide() {
        byte[] fichier = pptx(presentation -> {
            XSLFSlide diapositive = presentation.createSlide();
            image(presentation, diapositive, A, 20, 40, 150, 150);
            image(presentation, diapositive, B, 400, 40, 150, 150);
            zone(diapositive, "chèvre", 400, 200, 150, 40);
        });

        deposer(creer(), fichier, "deux.pptx").statusCode(201).body("paires.motPropose", contains("", "chèvre"));
    }

    @Test
    void uneImageEmfEstIgnoreeEtComptee() {
        byte[] fichier = docx(document -> {
            image(document.createParagraph(), A);
            texte(document.createParagraph(), "loup");
            image(document.createParagraph(), DocumentsDeTest.EMF, PictureType.EMF);
            texte(document.createParagraph(), "dessin");
            image(document.createParagraph(), B);
            texte(document.createParagraph(), "chèvre");
        });

        deposer(creer(), fichier, "emf.docx")
                .statusCode(201)
                .body("statut", equalTo("extrait"))
                .body("imagesIgnorees", equalTo(1))
                .body("paires.motPropose", contains("loup", "chèvre"))
                .body("paires.ordre", contains(1, 2));
    }

    @Test
    void chaqueOccurrenceDUneImageRefuseeEstComptee() {
        byte[] fichier = docx(document -> {
            image(document.createParagraph(), DocumentsDeTest.EMF, PictureType.EMF);
            image(document.createParagraph(), A);
            image(document.createParagraph(), DocumentsDeTest.EMF, PictureType.EMF);
        });

        deposer(creer(), fichier, "emf.docx").statusCode(201).body("imagesIgnorees", equalTo(2))
                .body("paires", hasSize(1));
    }

    @Test
    void lEcritureSousVerrouEcarteUneImageGardeeEntreTemps() throws Exception {
        String brouillon = creer();
        deposer(brouillon, docx(document -> image(document.createParagraph(), A)), "a.docx").statusCode(201);
        long avant = nombre("select count(*) from import_paire");
        ImageReduiteVue image = new ImageReduiteVue(new byte[] { 1 }, new byte[] { 2 }, "image/png", 1, 1);

        ImportFichierVue fichier = depots.enregistrer(UUID.fromString(brouillon), UUID.fromString(CLAIRE), "b.docx",
                ImportFichierVue.EXTRAIT, null, 0, List.of(new PaireReduite("doublon", image, empreinte(A)),
                        new PaireReduite("nouvelle", image, empreinte(B))));

        assertEquals(1, fichier.paires().size());
        assertEquals("nouvelle", fichier.paires().getFirst().motPropose());
        assertEquals(1, fichier.paires().getFirst().ordre());
        assertEquals(avant + 1, nombre("select count(*) from import_paire"));
    }

    @Test
    void uneImageRepeteeNEstGardeeQuUneFoisDansLeBrouillon() {
        byte[] premier = pptx(presentation -> {
            for (int rang = 0; rang < 3; rang++) {
                XSLFSlide diapositive = presentation.createSlide();
                image(presentation, diapositive, LOGO, 600, 10, 50, 50);
            }
            image(presentation, presentation.getSlides().get(1), A, 20, 40, 150, 150);
            zone(presentation.getSlides().get(1), "loup", 20, 200, 150, 40);
        });
        byte[] second = docx(document -> {
            image(document.createParagraph(), LOGO);
            image(document.createParagraph(), B);
            texte(document.createParagraph(), "chèvre");
        });
        String brouillon = creer();

        deposer(brouillon, premier, "logos.pptx").statusCode(201).body("paires", hasSize(2))
                .body("paires.motPropose", contains("", "loup"));
        deposer(brouillon, second, "logo.docx").statusCode(201).body("paires.motPropose", contains("chèvre"))
                .body("paires.ordre", contains(1));
        assertEquals(3L, nombre("select count(*) from import_paire"));
    }

    @Test
    void unFormatAncienEstGardeEnProblemeSansPaire() {
        String brouillon = creer();
        for (String nom : List.of("vieux.doc", "vieux.ppt")) {
            deposer(brouillon, new byte[] { 1, 2, 3 }, nom)
                    .statusCode(201)
                    .body("nom", equalTo(nom))
                    .body("statut", equalTo("probleme"))
                    .body("codeProbleme", equalTo("importation.format_ancien"))
                    .body("paires", empty());
        }
        // Un .doc renommé en .docx (en-tête OLE2).
        byte[] ole2 = { (byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1, 0, 0 };
        deposer(brouillon, ole2, "renomme.docx").statusCode(201)
                .body("codeProbleme", equalTo("importation.format_ancien"));
    }

    @Test
    void unFichierIllisibleOuDUneAutreExtensionEstGardeEnProbleme() {
        String brouillon = creer();
        byte[] docx = docx(document -> image(document.createParagraph(), A));
        byte[] corrompu = java.util.Arrays.copyOf(docx, docx.length / 2);
        deposer(brouillon, corrompu, "corrompu.docx").statusCode(201)
                .body("statut", equalTo("probleme"))
                .body("codeProbleme", equalTo("importation.fichier_illisible"))
                .body("paires", empty());
        deposer(brouillon, "pas un pptx".getBytes(StandardCharsets.UTF_8), "faux.pptx").statusCode(201)
                .body("codeProbleme", equalTo("importation.fichier_illisible"));
        deposer(brouillon, docx, "imagier.pdf").statusCode(201)
                .body("codeProbleme", equalTo("importation.fichier_illisible"));
        deposer(brouillon, docx, "sans-extension").statusCode(201)
                .body("codeProbleme", equalTo("importation.fichier_illisible"));
    }

    @Test
    void unFichierTropLourdEstRefuse() {
        String brouillon = creer();
        refus(deposer(brouillon, new byte[21 * 1024 * 1024], "gros.docx"), 413, "requete.trop_volumineuse");
        assertEquals(0L, nombre("select count(*) from import_fichier"));
    }

    @Test
    void unDepotSansFichierEstRefuse() {
        refus(given().multiPart("autre", "valeur").when().post("/api/imports/" + creer() + "/fichiers").then(), 400,
                "requete.invalide");
    }

    @Test
    void unBrouillonClosRefuseLeDepot() {
        String brouillon = creer();
        QuarkusTransaction.requiringNew().run(() -> entityManager
                .createNativeQuery("update import_brouillon set etat = 'valide' where id = cast(:id as uuid)")
                .setParameter("id", brouillon).executeUpdate());

        refus(deposer(brouillon, docx(document -> image(document.createParagraph(), A)), "a.docx"), 409,
                "importation.brouillon_clos");
        assertEquals(0L, nombre("select count(*) from import_fichier"));
    }

    // --- Lecture ---

    @Test
    void laLectureRendLesFichiersDansLOrdreDeDepotEtLesPairesDansLOrdreDuDocument() {
        String brouillon = creer();
        deposer(brouillon, docx(document -> {
            image(document.createParagraph(), A);
            texte(document.createParagraph(), "loup");
            image(document.createParagraph(), DocumentsDeTest.EMF, PictureType.EMF);
            image(document.createParagraph(), B);
            texte(document.createParagraph(), "chèvre");
        }), "premier.docx").statusCode(201);
        deposer(brouillon, new byte[] { 1 }, "second.ppt").statusCode(201);
        deposer(brouillon, docx(document -> {
            image(document.createParagraph(), C);
            texte(document.createParagraph(), "chou");
        }), "troisieme.docx").statusCode(201);

        given().when().get("/api/imports/" + brouillon)
                .then()
                .statusCode(200)
                .body("id", equalTo(brouillon))
                .body("etat", equalTo("en_cours"))
                .body("fichiers.nom", contains("premier.docx", "second.ppt", "troisieme.docx"))
                .body("fichiers.ordre", contains(1, 2, 3))
                .body("fichiers.statut", contains("extrait", "probleme", "extrait"))
                .body("fichiers[0].codeProbleme", nullValue())
                .body("fichiers[1].codeProbleme", equalTo("importation.format_ancien"))
                .body("fichiers.imagesIgnorees", contains(1, 0, 0))
                .body("fichiers[0].paires.motPropose", contains("loup", "chèvre"))
                .body("fichiers[0].paires.ordre", contains(1, 2))
                .body("fichiers[0].paires.largeur", contains(400, 401))
                .body("fichiers[0].paires.hauteur", contains(300, 300))
                .body("fichiers[1].paires", empty())
                .body("fichiers[2].paires.motPropose", contains("chou"));
    }

    @Test
    void lesOctetsDUnePaireSontServisALaTailleDemandee() {
        String brouillon = creer();
        byte[] grand = FichiersDeTest.png(2400, 1200);
        String paire = deposer(brouillon, docx(document -> image(document.createParagraph(), grand)), "a.docx")
                .statusCode(201).extract().path("paires[0].id");
        String adresse = "/api/imports/" + brouillon + "/paires/" + paire + "/fichier";

        byte[] miniature = given().when().get(adresse + "?taille=miniature")
                .then().statusCode(200).contentType("image/jpeg")
                .header("Cache-Control", "private, max-age=86400").extract().asByteArray();
        assertEquals(256, FichiersDeTest.lire(miniature).getWidth());
        byte[] image = given().when().get(adresse)
                .then().statusCode(200).contentType("image/jpeg")
                .header("Cache-Control", "private, max-age=86400").extract().asByteArray();
        assertEquals(ReductionImages.COTE_MAX, FichiersDeTest.lire(image).getWidth());
        refus(given().when().get(adresse + "?taille=enorme").then(), 400, "requete.invalide");
        // La paire existe, mais pas dans ce brouillon.
        String autre = QuarkusTransaction.requiringNew().call(() -> entityManager
                .createNativeQuery("insert into import_brouillon (proprietaire_id, etat, clos_le)"
                        + " values (cast(:claire as uuid), 'valide', now()) returning cast(id as text)")
                .setParameter("claire", CLAIRE).getSingleResult().toString());
        refus(given().when().get("/api/imports/" + autre + "/paires/" + paire + "/fichier").then(), 404,
                "ressource.introuvable");
    }

    @Test
    void unBrouillonInconnuEstIntrouvable() {
        String inconnu = UUID.randomUUID().toString();
        refus(given().when().get("/api/imports/" + inconnu).then(), 404, "ressource.introuvable");
        refus(deposer(inconnu, new byte[] { 1 }, "a.doc"), 404, "ressource.introuvable");
        refus(given().when().get("/api/imports/" + inconnu + "/paires/" + UUID.randomUUID() + "/fichier").then(), 404,
                "ressource.introuvable");
    }

    @Test
    void leBrouillonDUneCollegueEstIntrouvable() {
        String deZoe = QuarkusTransaction.requiringNew().call(() -> entityManager
                .createNativeQuery("insert into import_brouillon (proprietaire_id) values (cast(:zoe as uuid))"
                        + " returning cast(id as text)")
                .setParameter("zoe", ZOE).getSingleResult().toString());

        refus(given().when().get("/api/imports/" + deZoe).then(), 404, "ressource.introuvable");
        refus(deposer(deZoe, docx(document -> image(document.createParagraph(), A)), "a.docx"), 404,
                "ressource.introuvable");
        assertEquals(0L, nombre("select count(*) from import_fichier"));
    }

    @Test
    @TestSecurity(user = ZOE)
    @OidcSecurity(claims = @Claim(key = "sub", value = ZOE))
    void uneCollegueNeLitPasLesOctetsDUnePaireDeClaire() {
        UUID brouillon = QuarkusTransaction.requiringNew().call(() -> (UUID) entityManager
                .createNativeQuery("insert into import_brouillon (proprietaire_id) values (cast(:claire as uuid))"
                        + " returning id")
                .setParameter("claire", CLAIRE).getSingleResult());
        UUID paire = QuarkusTransaction.requiringNew().call(() -> {
            UUID fichier = (UUID) entityManager.createNativeQuery("insert into import_fichier (brouillon_id, nom, ordre,"
                    + " statut) values (:brouillon, 'a.docx', 1, 'extrait') returning id")
                    .setParameter("brouillon", brouillon).getSingleResult();
            return (UUID) entityManager.createNativeQuery("insert into import_paire (fichier_id, ordre, octets,"
                    + " miniature, type_mime, largeur, hauteur, empreinte) values (:fichier, 1, '\\x01', '\\x02',"
                    + " 'image/png', 1, 1, repeat('a', 64)) returning id")
                    .setParameter("fichier", fichier).getSingleResult();
        });

        refus(given().when().get("/api/imports/" + brouillon + "/paires/" + paire + "/fichier?taille=miniature")
                .then(), 404, "ressource.introuvable");
    }

    // --- Critères d'acceptation ---

    @Test
    void unDepotNeCreeNiImageNiMotNiSens() {
        long images = nombre("select count(*) from image");
        long mots = nombre("select count(*) from mot");
        long sens = nombre("select count(*) from sens");

        deposer(creer(), docx(document -> {
            image(document.createParagraph(), A);
            texte(document.createParagraph(), "un mot tout neuf");
        }), "a.docx").statusCode(201).body("paires", hasSize(1));

        assertEquals(images, nombre("select count(*) from image"));
        assertEquals(mots, nombre("select count(*) from mot"));
        assertEquals(sens, nombre("select count(*) from sens"));
    }

    @Test
    void lExtractionEtLaReductionSontFiniesAvantQueLaTransactionDEcritureNeSOuvre() {
        ReductionEspion espion = new ReductionEspion(transactions);
        QuarkusMock.installMockForType(espion, ReductionImages.class);

        deposer(creer(), docx(document -> {
            image(document.createParagraph(), A);
            image(document.createParagraph(), B);
        }), "a.docx").statusCode(201).body("paires", hasSize(2));

        assertFalse(espion.statuts.isEmpty());
        assertTrue(espion.statuts.stream().allMatch(statut -> statut == Status.STATUS_NO_TRANSACTION),
                "statuts de transaction pendant la réduction : " + espion.statuts);
        assertEquals(2L, nombre("select count(*) from import_paire"));
    }

    /** Réduction réelle qui relève l'état de la transaction du fil à chaque appel. */
    static class ReductionEspion extends ReductionImages {

        final List<Integer> statuts = new ArrayList<>();
        private final TransactionManager transactions;

        ReductionEspion(TransactionManager transactions) {
            this.transactions = transactions;
        }

        @Override
        public void verifierTaille(long taille) {
            relever();
        }

        @Override
        public ImageReduiteVue reduire(byte[] octets, TypeImage type) {
            relever();
            return super.reduire(octets, type);
        }

        private void relever() {
            try {
                synchronized (statuts) {
                    statuts.add(transactions.getStatus());
                }
            } catch (SystemException erreur) {
                throw new IllegalStateException(erreur);
            }
        }
    }

    // --- Outils ---

    private static String empreinte(byte[] octets) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(octets));
    }

    private static String creer() {
        return given().when().post("/api/imports").then().statusCode(201).extract().path("id");
    }

    private static ValidatableResponse deposer(String brouillon, byte[] octets, String nom) {
        return given().multiPart("fichier", nom, octets, "application/octet-stream")
                .when().post("/api/imports/" + brouillon + "/fichiers").then();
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
