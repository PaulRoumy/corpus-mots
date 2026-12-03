package fr.corpusmots.vocabulaire.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.corpusmots.commun.api.EnseignantsDeTest;
import fr.corpusmots.referentiels.api.ReferentielsDeTest;
import fr.corpusmots.vocabulaire.service.CarteIdentiteImageVue;
import fr.corpusmots.vocabulaire.service.Images;
import fr.corpusmots.vocabulaire.service.Lexique;
import fr.corpusmots.vocabulaire.service.Licence;
import fr.corpusmots.vocabulaire.service.MotVue;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import jakarta.inject.Inject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@code Images.cartesIdentite} (story 4.3, partie 1) : Cartes d'identité par lot, limitées aux Images consultables par
 * l'enseignant courant (AD-2), sans requête par Image.
 */
@QuarkusTest
@TestSecurity(user = CartesIdentiteImagesTest.CLAIRE)
@OidcSecurity(claims = @Claim(key = "sub", value = CartesIdentiteImagesTest.CLAIRE))
class CartesIdentiteImagesTest {

    static final String CLAIRE = "0190f0a0-0000-7000-8000-000000000951";
    static final String ZOE = "0190f0a0-0000-7000-8000-000000000952";

    @Inject
    EnseignantsDeTest enseignants;

    @Inject
    ReferentielsDeTest referentiels;

    @Inject
    ImagesDeTest images;

    @Inject
    Images service;

    @Inject
    Lexique lexique;

    @Inject
    SessionFactory sessionFactory;

    UUID sens;
    UUID album;

    @BeforeEach
    void donnees() {
        enseignants.seulsActifs(CLAIRE, ZOE);
        images.effacer();
        referentiels.effacer();
        album = referentiels.album("Roule galette", "Natha Caputo");
        MotVue mot = QuarkusTransaction.requiringNew().call(() -> lexique.obtenirOuCreerMot("hérisson"));
        sens = QuarkusTransaction.requiringNew().call(() -> lexique.obtenirOuCreerSens(mot.id(), "hérisson", "nom"))
                .id();
    }

    @Test
    void seulesLesImagesConsultablesSontRenduesAvecLeurCarte() {
        UUID privee = images.image(id(CLAIRE), sens, "privee", "photo_personnelle", "droits_auteur_enseignant", null,
                "Claire M.", null);
        UUID versee = images.image(id(ZOE), sens, "versee", "image_album", "usage_pedagogique_album", null, "Natha",
                album);
        UUID lieeRetiree = images.image(id(ZOE), sens, "privee", "image_libre", "arasaac_cc_by_nc_sa", "ARASAAC",
                "Sergio Palao", null);
        images.lien(lieeRetiree, id(CLAIRE), album);
        UUID priveeDeZoe = images.image(id(ZOE), sens, "privee", "image_libre", "cc0_domaine_public", "x", "Zoé",
                null);
        UUID abandonnee = images.image(id(ZOE), sens, "abandonnee", "image_libre", "cc0_domaine_public", "x", "Zoé",
                null);

        Map<UUID, CarteIdentiteImageVue> cartes = service.cartesIdentite(Arrays.asList(privee, versee, lieeRetiree,
                priveeDeZoe, abandonnee, UUID.randomUUID(), null));

        assertEquals(Set.of(privee, versee, lieeRetiree), cartes.keySet());
        assertEquals(Licence.DROITS_AUTEUR_ENSEIGNANT, cartes.get(privee).licence());
        assertEquals("Claire M.", cartes.get(privee).auteur());
        assertNull(cartes.get(privee).albumOrigine());
        assertEquals("Roule galette", cartes.get(versee).albumOrigine().titre());
        assertEquals(Licence.ARASAAC_CC_BY_NC_SA, cartes.get(lieeRetiree).licence());
        assertEquals("ARASAAC", cartes.get(lieeRetiree).source());
        assertEquals("retiree", cartes.get(lieeRetiree).image().aRemplacer());
        assertEquals("hérisson", cartes.get(privee).mot().forme());
        assertTrue(cartes.get(privee).sensModifiable());
        assertFalse(cartes.get(versee).sensModifiable());
    }

    @Test
    void laMemeCarteQuEnLectureUnitaire() {
        UUID theme = referentiels.theme("Animaux");
        UUID module = referentiels.module(album, "La forêt", 1);
        UUID image = images.image(id(CLAIRE), sens, "privee", "image_album", "usage_pedagogique_album", null, "Natha",
                album);
        images.classer(image, module, List.of(theme), List.of("ms", "ps"));

        assertEquals(service.carteIdentite(image).orElseThrow(), service.cartesIdentite(List.of(image)).get(image));
    }

    @Test
    void aucuneImageDemandeeNeRendRien() {
        assertEquals(Map.of(), service.cartesIdentite(List.of()));
        assertEquals(Map.of(), service.cartesIdentite(null));
    }

    /** Aucune requête par Image : dix Cartes d'identité coûtent autant de requêtes SQL qu'une seule. */
    @Test
    void dixCartesNeCoutentPasPlusDeRequetesQuUne() {
        // Chaque Image a ses propres Mot, Sens, Album, Module et Thème : une lecture par identifiant se verrait.
        List<UUID> ids = new ArrayList<>();
        for (int numero = 0; numero < 10; numero++) {
            String forme = "lynx" + numero;
            MotVue mot = QuarkusTransaction.requiringNew().call(() -> lexique.obtenirOuCreerMot(forme));
            UUID sensPropre = QuarkusTransaction.requiringNew()
                    .call(() -> lexique.obtenirOuCreerSens(mot.id(), forme, "nom")).id();
            UUID albumPropre = referentiels.album("Album " + numero, "Auteur " + numero);
            UUID module = referentiels.module(albumPropre, "Module " + numero, 1);
            UUID theme = referentiels.theme("Thème " + numero);
            UUID image = images.image(id(numero % 2 == 0 ? CLAIRE : ZOE), sensPropre, "versee", "image_album",
                    "usage_pedagogique_album", null, "Auteur " + numero, albumPropre);
            images.classer(image, module, List.of(theme), List.of("ms"));
            images.lien(image, id(CLAIRE), albumPropre);
            ids.add(image);
        }
        service.cartesIdentite(ids); // échauffement

        Statistics statistiques = sessionFactory.getStatistics();
        statistiques.clear();
        assertEquals(1, service.cartesIdentite(ids.subList(0, 1)).size());
        long pourUne = statistiques.getPrepareStatementCount();
        statistiques.clear();
        assertEquals(10, service.cartesIdentite(ids).size());
        long pourDix = statistiques.getPrepareStatementCount();

        assertEquals(pourUne, pourDix);
    }

    private static UUID id(String enseignant) {
        return UUID.fromString(enseignant);
    }
}
