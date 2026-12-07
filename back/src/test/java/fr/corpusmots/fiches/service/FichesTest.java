package fr.corpusmots.fiches.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import fr.corpusmots.preparations.service.MotPreparationVue;
import fr.corpusmots.vocabulaire.service.EtatImage;
import fr.corpusmots.vocabulaire.service.ImageVue;
import fr.corpusmots.vocabulaire.service.TypeImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** Composition d'une Fiche de cartes, sans base : tri, grilles, exclusion et cadres vides (story 4.1, partie 1). */
class FichesTest {

    private static final UUID ZOE = UUID.randomUUID();

    @Test
    void leTriParCategorieRangeNomVerbeAdjectifAdverbeAutrePuisSansCategorie() {
        List<MotPreparationVue> mots = List.of(
                mot("vite", 1, "adverbe", image()),
                mot("rouler", 2, "verbe", image()),
                mot("galette", 3, null, image()),
                mot("four", 4, "nom", image()),
                mot("chaud", 5, "adjectif", image()),
                mot("ouf", 6, "autre", image()),
                mot("âne", 7, "nom", image()));

        ApercuFicheVue fiche = Fiches.composer("Roule galette", mots, TriFiche.CATEGORIE, ModeleFiche.CARTES, 8,
                List.of());

        assertEquals(List.of("âne", "four", "rouler", "chaud", "vite", "ouf", "galette"), formes(fiche));
    }

    @Test
    void leTriAlphabetiqueSuitLOrdreFrancaisPuisLOrdreDeSaisie() {
        MotPreparationVue loup = mot("loup", 1, "nom", image());
        MotPreparationVue ane = mot("âne", 2, "nom", image());
        MotPreparationVue four = mot("four", 3, "nom", image());
        MotPreparationVue loupBis = mot("loup", 4, "verbe", image());

        ApercuFicheVue fiche = Fiches.composer("Roule galette", List.of(loup, ane, four, loupBis),
                TriFiche.ALPHABETIQUE, ModeleFiche.CARTES, 8, List.of());

        assertEquals(List.of(ane.id(), four.id(), loup.id(), loupBis.id()),
                fiche.pages().get(0).cartes().stream().map(CarteFicheVue::motPreparationId).toList());
    }

    @Test
    void lesCinqGrillesDecoupentSeptMotsEnPagesNumerotees() {
        List<MotPreparationVue> sept = IntStream.rangeClosed(1, 7)
                .mapToObj(ordre -> mot("mot" + ordre, ordre, "nom", image())).toList();

        assertEquals(List.of(7, 4, 2, 2, 1), List.of(1, 2, 4, 6, 8).stream()
                .map(parPage -> Fiches.composer("t", sept, TriFiche.SAISIE, ModeleFiche.CARTES, parPage, List.of())
                        .pages().size())
                .toList());
        ApercuFicheVue parQuatre = Fiches.composer("t", sept, TriFiche.SAISIE, ModeleFiche.CARTES, 4, List.of());
        assertEquals(List.of(1, 2), parQuatre.pages().stream().map(PageFicheVue::numero).toList());
        assertEquals(List.of(4, 3), parQuatre.pages().stream().map(page -> page.cartes().size()).toList());
        assertEquals(List.of("mot1", "mot2", "mot3", "mot4", "mot5", "mot6", "mot7"), formes(parQuatre));
    }

    @Test
    void uneImageSupprimeeDevientUnCadreVideCompteSeulementSiLaCarteEstRetenue() {
        MotPreparationVue four = mot("four", 1, "nom", image("supprimee"));
        MotPreparationVue loup = mot("loup", 2, "nom", image("supprimee"));
        ImageVue retiree = image("retiree");
        MotPreparationVue renard = mot("renard", 3, "nom", retiree);

        ApercuFicheVue fiche = Fiches.composer("t", List.of(four, loup, renard), TriFiche.SAISIE,
                ModeleFiche.CARTES, 4,
                List.of(loup.id()));

        List<CarteFicheVue> cartes = fiche.pages().get(0).cartes();
        assertEquals(2, cartes.size());
        assertNull(cartes.get(0).image());
        assertEquals(CadreVideFiche.IMAGE_SUPPRIMEE, cartes.get(0).cadreVide());
        assertEquals("four", cartes.get(0).forme());
        assertSame(retiree, cartes.get(1).image());
        assertNull(cartes.get(1).cadreVide());
        assertEquals(1, fiche.nombreImagesSupprimees());
    }

    @Test
    void unMotAIllustrerEstRetenuAvecUnCadreVide() {
        ApercuFicheVue fiche = Fiches.composer("t", List.of(mot("four", 1, "nom", null)), TriFiche.SAISIE,
                ModeleFiche.CARTES, 4,
                List.of());

        CarteFicheVue carte = fiche.pages().get(0).cartes().get(0);
        assertNull(carte.image());
        assertEquals(CadreVideFiche.A_ILLUSTRER, carte.cadreVide());
        assertEquals("four", carte.forme());
        assertEquals(0, fiche.nombreImagesSupprimees());
    }

    @Test
    void chaqueCarteGardeLArticleDuMotQuelQueSoitSonCadre() {
        List<MotPreparationVue> mots = List.of(
                mot("loup", "le", 1, image()),
                mot("arbre", "l'", 2, image("supprimee")),
                mot("galette", "une", 3, null),
                mot("four", null, 4, image()));

        List<CarteFicheVue> cartes = Fiches.composer("t", mots, TriFiche.SAISIE, ModeleFiche.CARTES, 4, List.of())
                .pages().get(0)
                .cartes();

        assertNull(cartes.get(0).cadreVide());
        assertEquals("le", cartes.get(0).article());
        assertEquals(CadreVideFiche.IMAGE_SUPPRIMEE, cartes.get(1).cadreVide());
        assertEquals("l'", cartes.get(1).article());
        assertEquals(CadreVideFiche.A_ILLUSTRER, cartes.get(2).cadreVide());
        assertEquals("une", cartes.get(2).article());
        assertNull(cartes.get(3).article());
    }

    @Test
    void lesMotsExclusQuittentLesPagesMaisRestentDansLaListe() {
        MotPreparationVue four = mot("four", 1, "nom", image());
        MotPreparationVue loup = mot("loup", 2, "nom", image());
        List<UUID> exclus = new ArrayList<>(List.of(four.id(), UUID.randomUUID()));

        ApercuFicheVue fiche = Fiches.composer("t", List.of(four, loup), TriFiche.SAISIE, ModeleFiche.CARTES, 4, exclus);

        assertEquals(List.of("loup"), formes(fiche));
        assertEquals(List.of(new MotFicheVue(four.id(), "four", false), new MotFicheVue(loup.id(), "loup", true)),
                fiche.mots());
        assertEquals(List.of(), Fiches.composer("t", List.of(four), TriFiche.SAISIE, ModeleFiche.CARTES, 4,
                List.of(four.id())).pages());
    }

    @Test
    void laListeIllustreeDecoupeEnPagesDeHuitDansLOrdreDuTriQuelQueSoitLeNombreDeCartesParPage() {
        List<MotPreparationVue> dix = IntStream.rangeClosed(1, 10)
                .mapToObj(ordre -> mot("mot" + (char) ('a' + 10 - ordre), ordre, "nom", image())).toList();

        for (int parPage : List.of(1, 4, 8)) {
            ApercuFicheVue liste = Fiches.composer("t", dix, TriFiche.ALPHABETIQUE, ModeleFiche.LISTE, parPage,
                    List.of());
            assertEquals(List.of(1, 2), liste.pages().stream().map(PageFicheVue::numero).toList());
            assertEquals(List.of(8, 2), liste.pages().stream().map(page -> page.cartes().size()).toList());
            assertEquals(List.of("mota", "motb", "motc", "motd", "mote", "motf", "motg", "moth", "moti", "motj"),
                    formes(liste));
        }
        ApercuFicheVue cartes = Fiches.composer("t", dix, TriFiche.ALPHABETIQUE, ModeleFiche.CARTES, 4, List.of());
        assertEquals(3, cartes.pages().size());
        assertEquals(formes(cartes), formes(Fiches.composer("t", dix, TriFiche.ALPHABETIQUE, ModeleFiche.LISTE, 4,
                List.of())));
    }

    @Test
    void uneListeDeHuitMotsTientSurUnePageEtSansMotRetenuNAAucunePage() {
        List<MotPreparationVue> huit = IntStream.rangeClosed(1, 8)
                .mapToObj(ordre -> mot("mot" + ordre, ordre, "nom", image())).toList();

        ApercuFicheVue liste = Fiches.composer("t", huit, TriFiche.SAISIE, ModeleFiche.LISTE, 1, List.of());
        assertEquals(1, liste.pages().size());
        assertEquals(8, liste.pages().get(0).cartes().size());
        List<UUID> tous = huit.stream().map(MotPreparationVue::id).toList();
        assertEquals(List.of(), Fiches.composer("t", huit, TriFiche.SAISIE, ModeleFiche.LISTE, 4, tous).pages());
    }

    @Test
    void sansModeleLaCommandeDonneLesCartes() {
        assertEquals(ModeleFiche.CARTES,
                new ApercuFicheCommande(UUID.randomUUID(), TriFiche.SAISIE, null, 4, List.of()).modele());
        assertEquals(Optional.empty(), ModeleFiche.deValeur("planche"));
        assertEquals(Optional.of(ModeleFiche.LISTE), ModeleFiche.deValeur("liste"));
    }

    @Test
    void laFicheDActiviteALesPagesDesCartes() {
        List<MotPreparationVue> six = IntStream.rangeClosed(1, 6)
                .mapToObj(ordre -> mot("mot" + ordre, ordre, "nom", image())).toList();

        ApercuFicheVue activite = Fiches.composer("t", six, TriFiche.SAISIE, ModeleFiche.ACTIVITE, 4, List.of());

        assertEquals(List.of(4, 2), activite.pages().stream().map(page -> page.cartes().size()).toList());
        for (int parPage : List.of(1, 2, 4, 6, 8)) {
            ApercuFicheVue cartes = Fiches.composer("t", six, TriFiche.SAISIE, ModeleFiche.CARTES, parPage, List.of());
            ApercuFicheVue fiche = Fiches.composer("t", six, TriFiche.SAISIE, ModeleFiche.ACTIVITE, parPage,
                    List.of());
            assertEquals(cartes.pages(), fiche.pages());
        }
        assertEquals(Optional.of(ModeleFiche.ACTIVITE), ModeleFiche.deValeur("activite"));
        assertEquals("activite", ModeleFiche.ACTIVITE.valeur());
        assertEquals(Optional.empty(), ModeleFiche.deValeur("activité"));
    }

    @Test
    void laConsigneNettoyeeTientSurUneLigneSansControleNiFormat() {
        assertEquals("Colorie les fruits rouges.",
                Fiches.nettoyerConsigne("​Colorie\r\n\tles  fruits‮\u0007  rouges.\u0085"));
        assertEquals("", Fiches.nettoyerConsigne(" \t​ "));
        assertEquals("Colorie les fruits.", Fiches.nettoyerConsigne("Colorie les fruits."));
    }

    // --- Outils ---

    private static List<String> formes(ApercuFicheVue fiche) {
        return fiche.pages().stream().flatMap(page -> page.cartes().stream()).map(CarteFicheVue::forme).toList();
    }

    private static MotPreparationVue mot(String forme, int ordre, String categorie, ImageVue image) {
        return mot(forme, null, ordre, categorie, image);
    }

    private static MotPreparationVue mot(String forme, String article, int ordre, ImageVue image) {
        return mot(forme, article, ordre, "nom", image);
    }

    private static MotPreparationVue mot(String forme, String article, int ordre, String categorie,
            ImageVue image) {
        return new MotPreparationVue(UUID.randomUUID(), UUID.randomUUID(), forme, article, ordre, UUID.randomUUID(),
                categorie == null ? "à compléter" : forme, categorie, null, image);
    }

    private static ImageVue image() {
        return image(null);
    }

    private static ImageVue image(String aRemplacer) {
        return new ImageVue(UUID.randomUUID(), ZOE, EtatImage.VERSEE, aRemplacer, aRemplacer == null,
                TypeImage.IMAGE_LIBRE, false, null);
    }
}
