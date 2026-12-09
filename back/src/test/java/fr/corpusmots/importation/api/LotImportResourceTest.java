package fr.corpusmots.importation.api;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.corpusmots.commun.api.EnseignantsDeTest;
import fr.corpusmots.commun.api.ProblemeDto;
import fr.corpusmots.referentiels.api.ReferentielsDeTest;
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
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Lot sur les paires d'un brouillon d'Import (story 5.3, partie 1) : classement complété champ par champ et écart en
 * une fois. Une méthode par ligne de la matrice de la spec, avec une collègue (Zoé) ; toute la requête réussit ou
 * échoue.
 */
@QuarkusTest
@TestSecurity(user = LotImportResourceTest.CLAIRE)
@OidcSecurity(claims = @Claim(key = "sub", value = LotImportResourceTest.CLAIRE))
class LotImportResourceTest {

    static final String CLAIRE = "0190f0a0-0000-7000-8000-000000000b61";
    static final String ZOE = "0190f0a0-0000-7000-8000-000000000b62";

    @Inject
    EnseignantsDeTest enseignants;

    @Inject
    ReferentielsDeTest referentiels;

    @Inject
    EntityManager entityManager;

    @Inject
    SessionFactory sessionFactory;

    private UUID loupAlbum;
    private UUID chevreAlbum;
    private UUID moduleCouleurs;
    private UUID loup;
    private UUID automne;

    @BeforeEach
    void donnees() {
        enseignants.seulsActifs(CLAIRE, ZOE);
        QuarkusTransaction.requiringNew().run(() -> entityManager
                .createNativeQuery("delete from import_brouillon").executeUpdate());
        referentiels.effacer();
        loupAlbum = referentiels.album("Le loup qui voulait changer de couleur", "Orianne Lallemand");
        chevreAlbum = referentiels.album("La chèvre biquette", "Françoise Bobe");
        moduleCouleurs = referentiels.module(chevreAlbum, "Les couleurs", 1);
        loup = referentiels.theme("loup");
        automne = referentiels.theme("Automne");
    }

    // --- Classement en lot ---

    @Test
    void lAlbumEstDonneAChaquePaireSansToucherAuxAutresChamps() {
        List<Paire> paires = paires(CLAIRE, "loup", "chèvre", "lapin");

        completer(paires, Map.of("albumId", loupAlbum))
                .statusCode(200)
                .body("id", contains(ids(paires)))
                .body("album.id", contains(loupAlbum.toString(), loupAlbum.toString(), loupAlbum.toString()))
                .body("album.titre[0]", equalTo("Le loup qui voulait changer de couleur"))
                .body("motPropose", contains("loup", "chèvre", "lapin"));
        for (int rang = 0; rang < 3; rang++) {
            lirePaire(paires.get(rang), rang)
                    .body("album.id", equalTo(loupAlbum.toString()))
                    .body("album.titre", equalTo("Le loup qui voulait changer de couleur"))
                    .body("module", nullValue())
                    .body("themes", empty())
                    .body("sections", empty())
                    .body("typeImage", equalTo("inconnu"))
                    .body("source", nullValue())
                    .body("licence", nullValue())
                    .body("albumRequis", equalTo(false))
                    .body("ecartee", equalTo(false));
        }
    }

    @Test
    void unChampAbsentNEstToucheSurAucunePaire() {
        List<Paire> paires = paires(CLAIRE, "loup", "chèvre");
        completer(paires, Map.of("albumId", loupAlbum, "moduleId", moduleCouleurs, "themeIds", List.of(loup),
                "typeImage", "image_album", "source", "ARASAAC", "licence", "pixabay")).statusCode(200);

        completer(paires, Map.of("sections", List.of("gs"))).statusCode(200)
                .body("sections", contains(List.of("gs"), List.of("gs")));

        for (int rang = 0; rang < 2; rang++) {
            lirePaire(paires.get(rang), rang)
                    .body("album.id", equalTo(loupAlbum.toString()))
                    .body("module.id", equalTo(moduleCouleurs.toString()))
                    .body("module.nom", equalTo("Les couleurs"))
                    .body("themes.id", contains(loup.toString()))
                    .body("themes.nom", contains("loup"))
                    .body("typeImage", equalTo("image_album"))
                    .body("source", equalTo("ARASAAC"))
                    .body("licence", equalTo("pixabay"))
                    .body("sections", contains("gs"));
        }
    }

    @Test
    void lesThemesEtLesSectionsSAjoutentACeuxDeChaquePaire() {
        List<Paire> paires = paires(CLAIRE, "loup", "chèvre");
        Paire a = paires.get(0);
        Paire b = paires.get(1);
        completer(List.of(a), Map.of("themeIds", List.of(loup), "sections", List.of("ps"))).statusCode(200);

        completer(paires, Map.of("themeIds", List.of(automne, automne), "sections", List.of("ms"))).statusCode(200);

        lirePaire(a, 0)
                .body("themes.nom", contains("Automne", "loup"))
                .body("themes.id", contains(automne.toString(), loup.toString()))
                .body("sections", contains("ps", "ms"));
        lirePaire(b, 1)
                .body("themes.nom", contains("Automne"))
                .body("sections", contains("ms"));
    }

    @Test
    void lesThemesEtLesSectionsSeRetirentLaOuIlsSont() {
        List<Paire> paires = paires(CLAIRE, "loup", "chèvre");
        Paire a = paires.get(0);
        Paire b = paires.get(1);
        completer(List.of(a), Map.of("themeIds", List.of(loup, automne), "sections", List.of("ps", "gs")))
                .statusCode(200);
        completer(List.of(b), Map.of("themeIds", List.of(automne), "sections", List.of("ms"))).statusCode(200);

        completer(paires, Map.of("retirerThemeIds", List.of(loup), "retirerSections", List.of("ps"))).statusCode(200);

        lirePaire(a, 0).body("themes.nom", contains("Automne")).body("sections", contains("gs"));
        lirePaire(b, 1).body("themes.nom", contains("Automne")).body("sections", contains("ms"));

        refus(completer(paires, Map.of("themeIds", List.of(loup), "retirerThemeIds", List.of(loup))), 400,
                "requete.invalide");
        refus(completer(paires, Map.of("sections", List.of("gs", "ms"), "retirerSections", List.of("ms"))), 400,
                "requete.invalide");
        lirePaire(a, 0).body("themes.nom", contains("Automne")).body("sections", contains("gs"));
    }

    @Test
    void uneImageDAlbumSansAlbumEstAAlbumRequis() {
        List<Paire> paires = paires(CLAIRE, "loup");

        completer(paires, Map.of("typeImage", "image_album")).statusCode(200)
                .body("[0].typeImage", equalTo("image_album"))
                .body("[0].albumRequis", equalTo(true));
        lirePaire(paires.get(0), 0).body("albumRequis", equalTo(true));

        completer(paires, Map.of("albumId", loupAlbum)).statusCode(200).body("[0].albumRequis", equalTo(false));
        lirePaire(paires.get(0), 0).body("albumRequis", equalTo(false));
    }

    @Test
    void unTypeChangeGardeLAlbumSansLExiger() {
        List<Paire> paires = paires(CLAIRE, "loup");
        completer(paires, Map.of("typeImage", "image_album", "albumId", loupAlbum)).statusCode(200);

        completer(paires, Map.of("typeImage", "image_libre")).statusCode(200)
                .body("[0].typeImage", equalTo("image_libre"))
                .body("[0].albumRequis", equalTo(false))
                .body("[0].album.id", equalTo(loupAlbum.toString()));
        lirePaire(paires.get(0), 0).body("album.id", equalTo(loupAlbum.toString())).body("albumRequis", equalTo(false));
    }

    @Test
    void lAlbumEtLeModuleSeRetirent() {
        List<Paire> paires = paires(CLAIRE, "loup", "chèvre");
        completer(paires, Map.of("albumId", loupAlbum, "moduleId", moduleCouleurs)).statusCode(200);

        completer(paires, Map.of("retirerAlbum", true)).statusCode(200)
                .body("album", contains(nullValue(), nullValue()))
                .body("module.id", contains(moduleCouleurs.toString(), moduleCouleurs.toString()));
        completer(paires, Map.of("retirerModule", true, "retirerAlbum", false)).statusCode(200)
                .body("module", contains(nullValue(), nullValue()));

        refus(completer(paires, Map.of("albumId", loupAlbum, "retirerAlbum", true)), 400, "requete.invalide");
        refus(completer(paires, Map.of("moduleId", moduleCouleurs, "retirerModule", true)), 400,
                "requete.invalide");
        lirePaire(paires.get(0), 0).body("album", nullValue()).body("module", nullValue());
    }

    @Test
    void laSourceEstRogneeEtVideElleEstRetiree() {
        List<Paire> paires = paires(CLAIRE, "loup");

        completer(paires, Map.of("source", "  ARASAAC  ")).statusCode(200).body("[0].source", equalTo("ARASAAC"));
        lirePaire(paires.get(0), 0).body("source", equalTo("ARASAAC"));
        refus(completer(paires, Map.of("source", "a".repeat(501))), 400, "importation.source_invalide");
        lirePaire(paires.get(0), 0).body("source", equalTo("ARASAAC"));
        completer(paires, Map.of("source", "")).statusCode(200).body("[0].source", nullValue());
        lirePaire(paires.get(0), 0).body("source", nullValue());
        completer(paires, Map.of("source", " " + "a".repeat(500) + " ")).statusCode(200)
                .body("[0].source", equalTo("a".repeat(500)));
    }

    @Test
    void seuleUneLicenceDuSelecteurSeChoisit() {
        List<Paire> paires = paires(CLAIRE, "loup");

        refus(completer(paires, Map.of("licence", "usage_pedagogique_album")), 400, "requete.invalide");
        refus(completer(paires, Map.of("licence", "droits_auteur_enseignant")), 400, "requete.invalide");
        refus(completer(paires, Map.of("licence", "libre")), 400, "requete.invalide");
        refus(completer(paires, Map.of("typeImage", "dessin")), 400, "requete.invalide");
        refus(completer(paires, Map.of("sections", List.of("cp"))), 400, "requete.invalide");
        lirePaire(paires.get(0), 0).body("licence", nullValue());
        completer(paires, Map.of("licence", "cc0_domaine_public")).statusCode(200)
                .body("[0].licence", equalTo("cc0_domaine_public"));
    }

    @Test
    void unReferentielInconnuEstRefuseSansModifierAucunePaire() {
        List<Paire> paires = paires(CLAIRE, "loup", "chèvre");

        refus(completer(paires, Map.of("albumId", UUID.randomUUID(), "typeImage", "image_libre")), 400,
                "importation.album_introuvable");
        refus(completer(paires, Map.of("moduleId", UUID.randomUUID(), "typeImage", "image_libre")), 400,
                "importation.module_introuvable");
        refus(completer(paires, Map.of("themeIds", List.of(loup, UUID.randomUUID()), "sections", List.of("ps"),
                "typeImage", "image_libre")), 400, "importation.theme_introuvable");

        for (int rang = 0; rang < 2; rang++) {
            lirePaire(paires.get(rang), rang)
                    .body("typeImage", equalTo("inconnu"))
                    .body("album", nullValue())
                    .body("module", nullValue())
                    .body("themes", empty())
                    .body("sections", empty());
        }
    }

    @Test
    void uneListeVideEstRefuseeEtLesDoublonsComptentUneFois() {
        List<Paire> paires = paires(CLAIRE, "loup", "chèvre");
        Paire a = paires.get(0);
        Paire b = paires.get(1);

        refus(completer(List.of(), a.brouillon(), Map.of("typeImage", "image_libre")), 400, "requete.invalide");
        refus(given().contentType(ContentType.JSON).body(Map.of("typeImage", "image_libre"))
                .when().patch(adresse(a.brouillon())).then(), 400, "requete.invalide");
        Map<String, Object> avecNull = new HashMap<>();
        avecNull.put("paireIds", Arrays.asList(a.paire().toString(), null));
        avecNull.put("typeImage", "image_libre");
        refus(given().contentType(ContentType.JSON).body(avecNull)
                .when().patch(adresse(a.brouillon())).then(), 400, "requete.invalide");
        refus(completer(paires, Map.of("themeIds", Arrays.asList(loup, null))), 400, "requete.invalide");

        // Le plafond compte les paires distinctes : 1001 copies d'une paire passent ; 1000 identifiants distincts
        // passent le plafond (puis ne sont pas dans le brouillon), 1001 non.
        completer(Collections.nCopies(1001, a), Map.of("typeImage", "image_libre")).statusCode(200)
                .body("$", hasSize(1));
        refus(completer(autres(1000, a.brouillon()), Map.of("typeImage", "image_libre")), 404,
                "ressource.introuvable");
        refus(completer(autres(1001, a.brouillon()), Map.of("typeImage", "image_libre")), 400, "requete.invalide");

        completer(List.of(a, a, b, a),Map.of("themeIds", List.of(loup), "sections", List.of("ms"))).statusCode(200)
                .body("id", contains(a.paire().toString(), b.paire().toString()))
                .body("themes.nom", contains(List.of("loup"), List.of("loup")));
        assertEquals(2, nombre("select count(*) from import_paire_theme"));
        assertEquals(2, nombre("select count(*) from import_paire_section"));
    }

    @Test
    void unePaireDUnAutreBrouillonOuDUneCollegueEstIntrouvable() {
        Paire autre = paire(CLAIRE, "lapin");
        List<Paire> paires = paires(CLAIRE, "loup", "chèvre");
        Paire deZoe = paire(ZOE, "lapin");
        List<Paire> melangees = List.of(paires.get(0), new Paire(paires.get(0).brouillon(), autre.paire()));

        refus(completer(melangees, Map.of("typeImage", "image_libre")), 404, "ressource.introuvable");
        refus(ecarterEnLot(melangees, true), 404, "ressource.introuvable");
        refus(completer(List.of(deZoe), Map.of("typeImage", "image_libre")), 404, "ressource.introuvable");
        refus(ecarterEnLot(List.of(deZoe), true), 404, "ressource.introuvable");
        // 404, puis 409, puis 400 : une valeur refusée ne passe pas avant le brouillon d'une collègue.
        refus(completer(List.of(deZoe), Map.of("typeImage", "dessin")), 404, "ressource.introuvable");
        refus(completer(List.of(), deZoe.brouillon(), Map.of("licence", "libre")), 404, "ressource.introuvable");
        refus(completer(List.of(paires.get(0)), UUID.randomUUID(), Map.of("typeImage", "image_libre")), 404,
                "ressource.introuvable");

        lirePaire(paires.get(0), 0).body("typeImage", equalTo("inconnu")).body("ecartee", equalTo(false));
        lirePaire(autre, 0).body("typeImage", equalTo("inconnu")).body("ecartee", equalTo(false));
    }

    @Test
    void unLotSansAucuneValeurEstRefuse() {
        List<Paire> paires = paires(CLAIRE, "loup");

        refus(completer(paires, Map.of()), 400, "requete.invalide");
        refus(completer(paires, Map.of("retirerAlbum", false, "themeIds", List.of(), "sections", List.of())), 400,
                "requete.invalide");
    }

    // --- Écart en lot ---

    @Test
    void lEcartEnLotEstIdempotent() {
        List<Paire> paires = paires(CLAIRE, "loup", "chèvre", "lapin");

        ecarterEnLot(paires, true).statusCode(204);
        ecarterEnLot(paires, true).statusCode(204);
        lireBrouillon(paires.get(0)).body("fichiers[0].paires.ecartee", contains(true, true, true));
        ecarterEnLot(List.of(paires.get(0), paires.get(2), paires.get(0)), false).statusCode(204);
        lireBrouillon(paires.get(0)).body("fichiers[0].paires.ecartee", contains(false, true, false));
        ecarterEnLot(paires, false).statusCode(204);
        ecarterEnLot(paires, false).statusCode(204);
        lireBrouillon(paires.get(0)).body("fichiers[0].paires.ecartee", contains(false, false, false));

        refus(given().contentType(ContentType.JSON).body(Map.of("paireIds", List.of(), "ecartee", true))
                .when().put(adresse(paires.get(0).brouillon()) + "/ecart").then(), 400, "requete.invalide");
        Map<String, Object> sansEcart = new HashMap<>();
        sansEcart.put("paireIds", List.of(paires.get(0).paire()));
        refus(given().contentType(ContentType.JSON).body(sansEcart)
                .when().put(adresse(paires.get(0).brouillon()) + "/ecart").then(), 400, "requete.invalide");
        refus(given().contentType(ContentType.JSON).body(Map.of("ecartee", true))
                .when().put(adresse(paires.get(0).brouillon()) + "/ecart").then(), 400, "requete.invalide");
    }

    // --- Brouillon clos, paire écartée ---

    @Test
    void unBrouillonClosRefuseLeLotEtLEcartEnLot() {
        List<Paire> paires = paires(CLAIRE, "loup");
        QuarkusTransaction.requiringNew().run(() -> entityManager
                .createNativeQuery("update import_brouillon set etat = 'abandonne' where id = :id")
                .setParameter("id", paires.get(0).brouillon()).executeUpdate());

        refus(completer(paires, Map.of("typeImage", "image_libre")), 409, "importation.brouillon_clos");
        refus(ecarterEnLot(paires, true), 409, "importation.brouillon_clos");
        refus(completer(paires, Map.of("licence", "libre", "sections", List.of("cp"))), 409,
                "importation.brouillon_clos");
        refus(completer(List.of(), paires.get(0).brouillon(), Map.of("typeImage", "dessin")), 409,
                "importation.brouillon_clos");
    }

    @Test
    void auPlusCentThemesSAjoutentOuSeRetirent() {
        List<Paire> paires = paires(CLAIRE, "loup");
        List<UUID> cent = new ArrayList<>(Collections.nCopies(99, loup));
        cent.add(automne);
        List<UUID> centUn = new ArrayList<>(cent);
        centUn.add(loup);

        refus(completer(paires, Map.of("themeIds", centUn)), 400, "requete.invalide");
        refus(completer(paires, Map.of("retirerThemeIds", centUn)), 400, "requete.invalide");
        lirePaire(paires.get(0), 0).body("themes", empty());
        completer(paires, Map.of("themeIds", cent)).statusCode(200).body("[0].themes.nom", contains("Automne", "loup"));
    }

    @Test
    void lesThemesSeLisentDansLOrdreFrancais() {
        UUID ecureuil = referentiels.theme("Écureuil");
        UUID mesange = referentiels.theme("Mésange");
        List<Paire> paires = paires(CLAIRE, "loup");

        // Ordre binaire : Automne, Mésange, loup, Écureuil.
        completer(paires, Map.of("themeIds", List.of(mesange, loup, ecureuil, automne))).statusCode(200)
                .body("[0].themes.nom", contains("Automne", "Écureuil", "loup", "Mésange"));
        lirePaire(paires.get(0), 0).body("themes.nom", contains("Automne", "Écureuil", "loup", "Mésange"));
    }

    @Test
    void unReferentielSupprimeApresCoupNEstPlusLu() {
        List<Paire> paires = paires(CLAIRE, "loup");
        completer(paires, Map.of("typeImage", "image_album", "albumId", loupAlbum, "moduleId", moduleCouleurs,
                "themeIds", List.of(loup))).statusCode(200).body("[0].albumRequis", equalTo(false));

        QuarkusTransaction.requiringNew().run(() -> {
            entityManager.createNativeQuery("delete from module where id = :id").setParameter("id", moduleCouleurs)
                    .executeUpdate();
            entityManager.createNativeQuery("delete from album where id = :id").setParameter("id", loupAlbum)
                    .executeUpdate();
            entityManager.createNativeQuery("delete from theme where id = :id").setParameter("id", loup)
                    .executeUpdate();
        });

        lirePaire(paires.get(0), 0)
                .body("album", nullValue())
                .body("module", nullValue())
                .body("albumRequis", equalTo(true))
                .body("themes", empty());
    }

    @Test
    void unePaireEcarteeRecoitLesValeursDuLot() {
        List<Paire> paires = paires(CLAIRE, "loup", "chèvre");
        ecarterEnLot(List.of(paires.get(0)), true).statusCode(204);

        completer(paires, Map.of("typeImage", "image_album", "themeIds", List.of(automne))).statusCode(200)
                .body("ecartee", contains(true, false))
                .body("albumRequis", contains(false, true));
        lirePaire(paires.get(0), 0)
                .body("ecartee", equalTo(true))
                .body("typeImage", equalTo("image_album"))
                .body("themes.nom", contains("Automne"));
    }

    // --- Requêtes SQL ---

    @Test
    void unLotDeCinquantePairesFaitAutantDeRequetesQuUnLotDUnePaire() {
        Map<String, Object> lot = Map.of("albumId", loupAlbum, "moduleId", moduleCouleurs,
                "themeIds", List.of(loup, automne), "sections", List.of("ps", "ms"), "retirerSections", List.of("gs"),
                "typeImage", "image_libre", "source", "ARASAAC", "licence", "arasaac_cc_by_nc_sa");
        // Un seul brouillon en cours par enseignant : celui d'une paire est complété avant que celui de cinquante ne
        // le remplace (il reste lisible une fois abandonné).
        List<Paire> une = paires(CLAIRE, "loup");
        Statistics statistiques = sessionFactory.getStatistics();
        statistiques.clear();
        completer(une, lot).statusCode(200).body("$", hasSize(1));
        long pourUne = statistiques.getPrepareStatementCount();
        String[] cinquanteMots = Collections.nCopies(50, "loup").toArray(String[]::new);
        List<Paire> cinquante = paires(CLAIRE, cinquanteMots);
        statistiques.clear();
        completer(cinquante, lot).statusCode(200).body("$", hasSize(50))
                .body("themes.nom[49]", contains("Automne", "loup"));
        long pourCinquante = statistiques.getPrepareStatementCount();

        assertTrue(pourUne > 0);
        assertEquals(pourUne, pourCinquante);

        statistiques.clear();
        lireBrouillon(une.get(0)).body("fichiers[0].paires", hasSize(1));
        long lecturePourUne = statistiques.getPrepareStatementCount();
        statistiques.clear();
        lireBrouillon(cinquante.get(0)).body("fichiers[0].paires", hasSize(50))
                .body("fichiers[0].paires[49].module.nom", equalTo("Les couleurs"));
        long lecturePourCinquante = statistiques.getPrepareStatementCount();

        assertTrue(lecturePourUne > 0);
        assertEquals(lecturePourUne, lecturePourCinquante);
    }

    /** {@code nombre} paires inventées, toutes distinctes, désignées dans le brouillon {@code brouillon}. */
    private static List<Paire> autres(int nombre, UUID brouillon) {
        List<Paire> autres = new ArrayList<>();
        for (int rang = 0; rang < nombre; rang++) {
            autres.add(new Paire(brouillon, UUID.randomUUID()));
        }
        return autres;
    }

    // --- Outils ---

    /** Paire d'un brouillon : identifiants du brouillon et de la paire. */
    record Paire(UUID brouillon, UUID paire) {
    }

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

    private static String adresse(UUID brouillon) {
        return "/api/imports/" + brouillon + "/paires";
    }

    private static Object[] ids(List<Paire> paires) {
        return paires.stream().map(paire -> paire.paire().toString()).toArray();
    }

    private static ValidatableResponse lireBrouillon(Paire paire) {
        return given().when().get("/api/imports/" + paire.brouillon()).then().statusCode(200);
    }

    /** Paire de rang {@code rang} (à partir de 0) du premier fichier, relue par {@code lireImport}. */
    private static ValidatableResponse lirePaire(Paire paire, int rang) {
        return lireBrouillon(paire)
                .rootPath("fichiers[0].paires[" + rang + "]")
                .body("id", equalTo(paire.paire().toString()));
    }

    private static ValidatableResponse completer(List<Paire> paires, Map<String, Object> valeurs) {
        return completer(paires, paires.get(0).brouillon(), valeurs);
    }

    private static ValidatableResponse completer(List<Paire> paires, UUID brouillon, Map<String, Object> valeurs) {
        Map<String, Object> corps = new HashMap<>(valeurs);
        corps.put("paireIds", paires.stream().map(paire -> paire.paire().toString()).toList());
        return given().contentType(ContentType.JSON).body(corps).when().patch(adresse(brouillon)).then();
    }

    private static ValidatableResponse ecarterEnLot(List<Paire> paires, boolean ecartee) {
        UUID brouillon = paires.isEmpty() ? UUID.randomUUID() : paires.get(0).brouillon();
        return given().contentType(ContentType.JSON)
                .body(Map.of("paireIds", paires.stream().map(paire -> paire.paire().toString()).toList(),
                        "ecartee", ecartee))
                .when().put(adresse(brouillon) + "/ecart").then();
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
