package fr.corpusmots.vocabulaire.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Jeu de tests partagé du Lexique (AD-10) : normalisation pure, clés des Mots, et idempotence de
 * {@code obtenirOuCreerMot} et {@code obtenirOuCreerSens} face à des appels simultanés (AD-19).
 */
@QuarkusTest
class LexiqueTest {

    @Inject
    Lexique lexique;

    @Inject
    EntityManager entityManager;

    @BeforeEach
    void viderLeLexique() {
        QuarkusTransaction.requiringNew().run(() -> {
            entityManager.createNativeQuery("delete from lien_image").executeUpdate();
            entityManager.createNativeQuery("delete from image_fichier").executeUpdate();
            entityManager.createNativeQuery("delete from image").executeUpdate();
            entityManager.createNativeQuery("delete from sens_retenu").executeUpdate();
            entityManager.createNativeQuery("delete from preparation_mot").executeUpdate();
            entityManager.createNativeQuery("delete from sens").executeUpdate();
            entityManager.createNativeQuery("delete from mot").executeUpdate();
        });
    }

    @ParameterizedTest(name = "« {0} » → « {1} »")
    @CsvSource(delimiter = '|', quoteCharacter = '"', value = {
            // Jeu partagé d'AD-10
            "côte|côte",
            "côté|côté",
            "l’arbre|arbre",
            "l'arbre|arbre",
            "Lapin|Lapin",
            "des|des",
            // Articles, espaces et apostrophes
            "\" La  citrouille \"|citrouille",
            "le loup|loup",
            "LES enfants|enfants",
            "un ours|ours",
            "une poule|poule",
            "des   galettes|galettes",
            "L’Écureuil|Écureuil",
            "l' âne|âne",
            "le|le",
            "l'|l'",
            "le l'ours|l'ours",
            "lexique|lexique",
            "laine|laine",
            "lesquels|lesquels",
            "aujourd’hui|aujourd'hui",
            "\"pomme de\tterre \"|pomme de terre",
            // « ſ » (s long) égale « s » sans casse Unicode : l'article est retiré, mais il ne sera pas gardé
            "leſ ours|ours",
    })
    void normaliserRetireArticleEspacesEtApostrophes(String saisie, String forme) {
        assertEquals(forme, Lexique.normaliser(saisie));
    }

    @ParameterizedTest(name = "« {0} » → article « {1} »")
    @CsvSource(delimiter = '|', quoteCharacter = '"', value = {
            "Le loup|le",
            "L’arbre|l'",
            "l'arbre|l'",
            "l' âne|l'",
            "une galette|une",
            "les ours|les",
            "LES enfants|les",
            "un ours|un",
            "\" La  citrouille \"|la",
            "des   galettes|des",
            "le l'ours|le",
            "four|",
            "la|",
            "l'|",
            "laine|",
            "lesquels|",
            "aujourd’hui|",
            "leſ ours|",
            "LEſ ours|",
            "|",
    })
    void lArticleEstCeluiQueNormaliserRetire(String saisie, String article) {
        assertEquals(Optional.ofNullable(article), Lexique.article(saisie));
    }

    @Test
    void uneSaisieBlancheOuNulleDonneUneFormeVide() {
        assertEquals("", Lexique.normaliser(null));
        assertEquals("", Lexique.normaliser(""));
        assertEquals("", Lexique.normaliser(" \t  "));
    }

    @Test
    void laFormeEstEnNfc() {
        // « é » décomposé (e + accent aigu combinant) et composé donnent la même forme.
        assertEquals("côté", Lexique.normaliser("côté"));
    }

    @Test
    void coteEtCoteSontDeuxMotsLapinEtLapinUnSeul() {
        MotVue cote = enTransaction("côte");
        MotVue coteAccent = enTransaction("côté");
        MotVue lapin = enTransaction("Lapin");
        MotVue lapinMinuscule = enTransaction("le lapin");
        MotVue arbre = enTransaction("l’arbre");
        MotVue des = enTransaction("des");

        assertNotEquals(cote.id(), coteAccent.id());
        assertEquals(lapin.id(), lapinMinuscule.id());
        assertEquals("Lapin", lapinMinuscule.forme(), "un Mot existant garde sa première forme");
        assertEquals("arbre", arbre.forme());
        assertEquals("des", des.forme());
        assertEquals("cote", formeRecherche("côte"));
        assertEquals("cote", formeRecherche("côté"));
        assertEquals(1L, nombre("select count(*) from mot where forme_cle = 'lapin'"));
    }

    @Test
    void lArticleSaisiEstEnregistreALaCreation() {
        MotVue loup = enTransaction("Le loup");
        MotVue arbre = enTransaction("L’arbre");
        MotVue galette = enTransaction("une galette");
        MotVue ours = enTransaction("les ours");
        MotVue four = enTransaction("four");
        MotVue la = enTransaction("la");

        assertEquals("loup", loup.forme());
        assertEquals("le", loup.article());
        assertEquals("arbre", arbre.forme());
        assertEquals("l'", arbre.article());
        assertEquals("une", galette.article());
        assertEquals("les", ours.article());
        assertNull(four.article());
        assertEquals("la", la.forme());
        assertNull(la.article(), "un article seul est un Mot sans article");
        assertEquals("le", motsEnBase().get(loup.id()).article(), "l'article est relu depuis la base");
        assertEquals("l'", articleEnBase("arbre"));
        assertNull(articleEnBase("four"));
    }

    @Test
    void unMotSansArticleEstCompleteParLaPremiereSaisieQuiEnPorteUn() {
        MotVue four = enTransaction("four");
        MotVue leFour = enTransaction("le four");
        MotVue unFour = enTransaction("un four");

        assertNull(four.article());
        assertEquals(four.id(), leFour.id());
        assertEquals("four", leFour.forme());
        assertEquals("le", leFour.article());
        assertEquals("le", unFour.article(), "l'article complété n'est plus remplacé");
        assertEquals("le", articleEnBase("four"));
    }

    @Test
    void lArticleCompleteEstVuDansLaMemeTransaction() {
        MotVue leFour = QuarkusTransaction.requiringNew().call(() -> {
            // « four » est lu, donc gardé dans le contexte de persistance, avant que son article soit complété.
            lexique.obtenirOuCreerMot("four");
            return lexique.obtenirOuCreerMot("le four");
        });

        assertEquals("le", leFour.article());
    }

    @Test
    void lArticleEnregistreNEstJamaisRemplace() {
        MotVue laGalette = enTransaction("la galette");
        MotVue uneGalette = enTransaction("une galette");
        MotVue galette = enTransaction("galette");

        assertEquals(laGalette.id(), uneGalette.id());
        assertEquals("la", uneGalette.article());
        assertEquals("la", galette.article());
        assertEquals("la", articleEnBase("galette"));
    }

    @Test
    void unMotCreeAvantLaMigrationCommenceSansArticlePuisEstComplete() {
        UUID ancien = QuarkusTransaction.requiringNew().call(() -> (UUID) entityManager.createNativeQuery(
                "insert into mot (forme, forme_cle, forme_recherche) values ('renard', 'renard', 'renard')"
                        + " returning id")
                .getSingleResult());

        assertNull(motsEnBase().get(ancien).article());
        assertNull(enTransaction("renard").article(), "une saisie sans article ne lui en donne pas");
        assertNull(articleEnBase("renard"));
        MotVue leRenard = enTransaction("le renard");
        assertEquals(ancien, leRenard.id());
        assertEquals("le", leRenard.article());
        assertEquals("le", articleEnBase("renard"));
    }

    @Test
    void unArticleHorsDesSeptValeursNEstPasGarde() {
        MotVue ours = enTransaction("leſ ours");

        assertEquals("ours", ours.forme());
        assertNull(ours.article());
        assertNull(articleEnBase("ours"));
    }

    @Test
    void completerArticleNeRemplitQueLArticleNulDuMemeMot() {
        MotVue four = enTransaction("four");
        MotVue arbre = enTransaction("arbre");
        MotVue galette = enTransaction("la galette");

        assertNull(QuarkusTransaction.requiringNew().call(() -> lexique.completerArticle(four.id(), "le loup"))
                .article(), "saisie d'un autre Mot");
        assertNull(QuarkusTransaction.requiringNew().call(() -> lexique.completerArticle(four.id(), "four"))
                .article(), "saisie sans article");
        assertNull(QuarkusTransaction.requiringNew().call(() -> lexique.completerArticle(four.id(), null))
                .article(), "sans saisie");
        assertEquals("le", QuarkusTransaction.requiringNew()
                .call(() -> lexique.completerArticle(four.id(), "Le Four")).article());
        assertEquals("le", articleEnBase("four"));
        assertEquals("l'", QuarkusTransaction.requiringNew()
                .call(() -> lexique.completerArticle(arbre.id(), "l’Arbre")).article());
        assertEquals("la", QuarkusTransaction.requiringNew()
                .call(() -> lexique.completerArticle(galette.id(), "une galette")).article(), "jamais remplacé");
        assertEquals("la", articleEnBase("galette"));
    }

    @Test
    void obtenirOuCreerNeRetireQuUnArticle() {
        MotVue ours = enTransaction("le l'ours");

        assertEquals("l'ours", ours.forme());
        assertEquals(ours.id(), enTransaction("Le l’ours").id());
    }

    @Test
    void unSensDeMemeLibelleNormaliseEstReutilise() {
        MotVue lapin = enTransaction("lapin");
        SensVue animal = QuarkusTransaction.requiringNew()
                .call(() -> lexique.obtenirOuCreerSens(lapin.id(), "animal", "nom"));
        SensVue memeSens = QuarkusTransaction.requiringNew()
                .call(() -> lexique.obtenirOuCreerSens(lapin.id(), "  Animal ", null));

        assertEquals(animal.id(), memeSens.id());
        assertEquals("animal", memeSens.libelle());
        assertEquals("nom", memeSens.categorie(), "un Sens existant garde sa catégorie");
    }

    @Test
    void deuxCreationsSimultaneesDuMemeMotNEnFontQuUn() throws Exception {
        CountDownLatch premierInsere = new CountDownLatch(1);
        CountDownLatch secondLance = new CountDownLatch(1);

        // Le premier insère « citrouille » sans valider, puis attend que le second soit bloqué sur la même clé.
        CompletableFuture<MotVue> premier = CompletableFuture.supplyAsync(() -> QuarkusTransaction.requiringNew()
                .call(() -> {
                    MotVue mot = lexique.obtenirOuCreerMot("la citrouille");
                    lexique.obtenirOuCreerSens(mot.id(), "à compléter", null);
                    premierInsere.countDown();
                    attendre(secondLance);
                    Thread.sleep(500);
                    return mot;
                }));
        CompletableFuture<MotVue> second = CompletableFuture.supplyAsync(() -> {
            attendre(premierInsere);
            return QuarkusTransaction.requiringNew().call(() -> {
                secondLance.countDown();
                MotVue mot = lexique.obtenirOuCreerMot("Citrouille");
                lexique.obtenirOuCreerSens(mot.id(), "à compléter", null);
                return mot;
            });
        });

        MotVue motPremier = premier.get(30, TimeUnit.SECONDS);
        MotVue motSecond = second.get(30, TimeUnit.SECONDS);

        assertEquals(motPremier.id(), motSecond.id());
        assertEquals("citrouille", motSecond.forme());
        assertEquals(1L, nombre("select count(*) from mot where forme_cle = 'citrouille'"));
        assertEquals(1L, nombre("select count(*) from sens"));
    }

    @Test
    void deuxCreationsSimultaneesAvecArticleNEnFontQuUnSansErreur() throws Exception {
        CountDownLatch premierInsere = new CountDownLatch(1);
        CountDownLatch secondLance = new CountDownLatch(1);

        CompletableFuture<MotVue> premier = CompletableFuture.supplyAsync(() -> QuarkusTransaction.requiringNew()
                .call(() -> {
                    MotVue mot = lexique.obtenirOuCreerMot("le loup");
                    premierInsere.countDown();
                    attendre(secondLance);
                    Thread.sleep(500);
                    return mot;
                }));
        CompletableFuture<MotVue> second = CompletableFuture.supplyAsync(() -> {
            attendre(premierInsere);
            return QuarkusTransaction.requiringNew().call(() -> {
                secondLance.countDown();
                return lexique.obtenirOuCreerMot("le loup");
            });
        });

        MotVue motPremier = premier.get(30, TimeUnit.SECONDS);
        MotVue motSecond = second.get(30, TimeUnit.SECONDS);

        assertEquals(motPremier.id(), motSecond.id());
        assertEquals("le", motPremier.article());
        assertEquals("le", motSecond.article());
        assertEquals(1L, nombre("select count(*) from mot where forme_cle = 'loup'"));
        assertEquals("le", articleEnBase("loup"));
    }

    @SuppressWarnings("unchecked")
    private Map<UUID, MotVue> motsEnBase() {
        return QuarkusTransaction.requiringNew().call(() -> lexique.mots(
                (List<UUID>) entityManager.createNativeQuery("select id from mot", UUID.class).getResultList()));
    }

    private String articleEnBase(String formeCle) {
        return QuarkusTransaction.requiringNew().call(() -> (String) entityManager
                .createNativeQuery("select article from mot where forme_cle = :cle")
                .setParameter("cle", formeCle)
                .getSingleResult());
    }

    private MotVue enTransaction(String saisie) {
        return QuarkusTransaction.requiringNew().call(() -> lexique.obtenirOuCreerMot(saisie));
    }

    private String formeRecherche(String formeCle) {
        return QuarkusTransaction.requiringNew().call(() -> (String) entityManager
                .createNativeQuery("select forme_recherche from mot where forme_cle = :cle")
                .setParameter("cle", formeCle)
                .getSingleResult());
    }

    private long nombre(String requete) {
        return QuarkusTransaction.requiringNew()
                .call(() -> ((Number) entityManager.createNativeQuery(requete).getSingleResult()).longValue());
    }

    private static void attendre(CountDownLatch signal) {
        try {
            assertTrue(signal.await(20, TimeUnit.SECONDS), "signal attendu");
        } catch (InterruptedException interruption) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(interruption);
        }
    }
}
