package fr.corpusmots.fiches.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import fr.corpusmots.preparations.service.MotPreparationVue;
import fr.corpusmots.vocabulaire.service.EtatImage;
import fr.corpusmots.vocabulaire.service.ImageVue;
import fr.corpusmots.vocabulaire.service.TypeImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/**
 * Composition d'une Fiche, sans base : tri, grilles, exclusion et cadres vides (story 4.1, partie 1), pages et autres
 * Images de la planche de catégorisation (story 4.5, partie 5), sources d'Images et regroupement de leur planche
 * par Sens (story 4.6, partie 1).
 */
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
        assertEquals(Optional.of(ModeleFiche.PLANCHE), ModeleFiche.deValeur("planche"));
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

    // --- Story 4.5, partie 5 : planche de catégorisation ---

    @Test
    void laPlancheDecoupeEnPagesDeQuatreRangeesQuelQueSoitLeNombreDeCartesParPage() {
        List<MotPreparationVue> six = IntStream.rangeClosed(1, 6)
                .mapToObj(ordre -> mot("mot" + ordre, ordre, "nom", image())).toList();

        for (int parPage : List.of(1, 4, 8)) {
            ApercuFicheVue planche = Fiches.composer("t", six, TriFiche.SAISIE, ModeleFiche.PLANCHE, parPage,
                    List.of(), Map.of());
            assertEquals(List.of(4, 2), planche.pages().stream().map(page -> page.cartes().size()).toList());
        }
        assertEquals("planche", ModeleFiche.PLANCHE.valeur());
    }

    @Test
    void laRangeeGardeLImageLieePuisLesTroisPremieresAutresDansLOrdreRecu() {
        ImageVue liee = image();
        MotPreparationVue loup = mot("loup", 1, "nom", liee);
        List<ImageVue> cinq = List.of(image(), image(), image(), image(), image());

        CarteFicheVue carte = Fiches.composer("t", List.of(loup), TriFiche.SAISIE, ModeleFiche.PLANCHE, 4, List.of(),
                Map.of(loup.sensId(), cinq)).pages().get(0).cartes().get(0);

        assertSame(liee, carte.image());
        assertNull(carte.cadreVide());
        assertEquals(cinq.subList(0, 3), carte.autresImages());
        assertEquals(List.of(liee, cinq.get(0), cinq.get(1), cinq.get(2)), carte.imagesRangee());
    }

    @Test
    void lImageLieeNEstPasRepeteeParmiLesAutres() {
        ImageVue liee = image();
        MotPreparationVue loup = mot("loup", 1, "nom", liee);
        ImageVue une = image();
        ImageVue deux = image();
        ImageVue trois = image();
        ImageVue quatre = image();

        CarteFicheVue carte = Fiches.composer("t", List.of(loup), TriFiche.SAISIE, ModeleFiche.PLANCHE, 4, List.of(),
                Map.of(loup.sensId(), List.of(une, liee, deux, trois, quatre))).pages().get(0).cartes().get(0);

        assertEquals(List.of(une, deux, trois), carte.autresImages());
    }

    @Test
    void sansImageLieeLaRangeePrendJusquAQuatreProposablesEtGardeSonCadreVide() {
        MotPreparationVue four = mot("four", 1, "nom", null);
        MotPreparationVue chat = mot("chat", 2, "nom", image("supprimee"));
        MotPreparationVue ours = mot("ours", 3, "nom", null);
        List<ImageVue> deux = List.of(image(), image());
        List<ImageVue> cinq = List.of(image(), image(), image(), image(), image());

        List<CarteFicheVue> cartes = Fiches.composer("t", List.of(four, chat, ours), TriFiche.SAISIE,
                ModeleFiche.PLANCHE, 4, List.of(), Map.of(four.sensId(), deux, chat.sensId(), cinq))
                .pages().get(0).cartes();

        assertNull(cartes.get(0).image());
        assertEquals(CadreVideFiche.A_ILLUSTRER, cartes.get(0).cadreVide());
        assertEquals(deux, cartes.get(0).autresImages());
        assertEquals(CadreVideFiche.IMAGE_SUPPRIMEE, cartes.get(1).cadreVide());
        assertEquals(cinq.subList(0, 4), cartes.get(1).autresImages());
        assertEquals(List.of(), cartes.get(2).autresImages());
        assertEquals(CadreVideFiche.A_ILLUSTRER, cartes.get(2).cadreVide());
    }

    @Test
    void sansSensRetenuLaRangeeNeGardeQueSonImageLiee() {
        ImageVue liee = image();
        MotPreparationVue sansSens = new MotPreparationVue(UUID.randomUUID(), UUID.randomUUID(), "loup", null, 1,
                null, null, null, null, liee);
        Map<UUID, List<ImageVue>> autres = new HashMap<>();
        autres.put(UUID.randomUUID(), List.of(image()));

        CarteFicheVue carte = Fiches.composer("t", List.of(sansSens), TriFiche.SAISIE, ModeleFiche.PLANCHE, 4,
                List.of(), autres).pages().get(0).cartes().get(0);

        assertSame(liee, carte.image());
        assertEquals(List.of(), carte.autresImages());
    }

    @Test
    void horsPlancheLesAutresImagesSontIgnorees() {
        MotPreparationVue loup = mot("loup", 1, "nom", image());
        Map<UUID, List<ImageVue>> autres = Map.of(loup.sensId(), List.of(image(), image()));

        for (ModeleFiche modele : List.of(ModeleFiche.CARTES, ModeleFiche.LISTE, ModeleFiche.ACTIVITE)) {
            ApercuFicheVue avec = Fiches.composer("t", List.of(loup), TriFiche.SAISIE, modele, 4, List.of(), autres);
            assertEquals(List.of(), avec.pages().get(0).cartes().get(0).autresImages());
            assertEquals(Fiches.composer("t", List.of(loup), TriFiche.SAISIE, modele, 4, List.of()).pages(),
                    avec.pages());
        }
    }

    // --- Story 4.6, partie 1 : Fiche thématique et sélection ---

    @Test
    void uneSourceDImagesDonneUneCarteParImageDansLOrdreDeLaSourceEtExclutParIdentifiantDImage() {
        UUID sens = UUID.randomUUID();
        Fiches.ElementFiche b = elementImage("loup", 1, sens, "nom");
        Fiches.ElementFiche a = elementImage("âne", 2, UUID.randomUUID(), "nom");
        Fiches.ElementFiche c = elementImage("loup", 3, sens, "nom");

        ApercuFicheVue fiche = Fiches.composerImages("", List.of(b, a, c), TriFiche.SAISIE, ModeleFiche.CARTES, 4,
                List.of(c.id()));

        List<CarteFicheVue> cartes = fiche.pages().get(0).cartes();
        assertEquals(List.of(b.id(), a.id()), cartes.stream().map(CarteFicheVue::motPreparationId).toList());
        assertSame(b.image(), cartes.get(0).image());
        assertNull(cartes.get(0).cadreVide());
        assertEquals(List.of(), cartes.get(0).autresImages());
        assertEquals(List.of(true, true, false), fiche.mots().stream().map(MotFicheVue::selectionne).toList());
        assertEquals(c.id(), fiche.mots().get(2).motPreparationId());
        assertEquals("", fiche.titre());
        assertEquals(false, fiche.tronquee());
        assertEquals(List.of("âne", "loup"), formes(Fiches.composerImages("", List.of(b, a), TriFiche.ALPHABETIQUE,
                ModeleFiche.CARTES, 4, List.of())));
    }

    @Test
    void laPlancheDUneSourceDImagesRegroupeParSensQuatreAuPlusParRangee() {
        UUID loup = UUID.randomUUID();
        UUID four = UUID.randomUUID();
        List<Fiches.ElementFiche> elements = new ArrayList<>();
        for (int rang = 1; rang <= 5; rang++) {
            elements.add(elementImage("loup", rang, loup, "nom"));
        }
        Fiches.ElementFiche premierFour = elementImage("four", 6, four, "nom");
        elements.add(premierFour);
        // Une Image du Sens « loup » plus loin dans la source rejoint les rangées de son Sens.
        Fiches.ElementFiche sixiemeLoup = elementImage("loup", 7, loup, "nom");
        elements.add(sixiemeLoup);

        List<CarteFicheVue> rangees = Fiches.composerImages("", elements, TriFiche.SAISIE, ModeleFiche.PLANCHE, 4,
                List.of()).pages().stream().flatMap(page -> page.cartes().stream()).toList();

        assertEquals(3, rangees.size());
        assertEquals(elements.get(0).id(), rangees.get(0).motPreparationId());
        assertSame(elements.get(0).image(), rangees.get(0).image());
        assertEquals(List.of(elements.get(1).image(), elements.get(2).image(), elements.get(3).image()),
                rangees.get(0).autresImages());
        assertSame(elements.get(4).image(), rangees.get(1).image());
        assertEquals(List.of(sixiemeLoup.image()), rangees.get(1).autresImages());
        assertSame(premierFour.image(), rangees.get(2).image());
        assertEquals(List.of(), rangees.get(2).autresImages());
    }

    @Test
    void laPlancheDUneSourceDImagesRegroupeApresExclusionEtDecoupeEnPagesDeQuatreRangees() {
        List<Fiches.ElementFiche> elements = IntStream.rangeClosed(1, 6)
                .mapToObj(rang -> elementImage("mot" + rang, rang, UUID.randomUUID(), "nom")).toList();
        UUID sens = UUID.randomUUID();
        Fiches.ElementFiche un = elementImage("zèbre", 7, sens, "nom");
        Fiches.ElementFiche deux = elementImage("zèbre", 8, sens, "nom");
        List<Fiches.ElementFiche> tous = new ArrayList<>(elements);
        tous.add(un);
        tous.add(deux);

        ApercuFicheVue planche = Fiches.composerImages("", tous, TriFiche.SAISIE, ModeleFiche.PLANCHE, 1,
                List.of(un.id()));

        assertEquals(List.of(4, 3), planche.pages().stream().map(page -> page.cartes().size()).toList());
        CarteFicheVue zebre = planche.pages().get(1).cartes().get(2);
        assertSame(deux.image(), zebre.image());
        assertEquals(List.of(), zebre.autresImages());
    }

    @Test
    void leTriParCategorieDUneSourceDImagesSuitLaCategorieDuSens() {
        List<Fiches.ElementFiche> elements = List.of(
                elementImage("rouler", 1, UUID.randomUUID(), "verbe"),
                elementImage("galette", 2, UUID.randomUUID(), null),
                elementImage("four", 3, UUID.randomUUID(), "nom"));

        assertEquals(List.of("four", "rouler", "galette"), formes(Fiches.composerImages("", elements,
                TriFiche.CATEGORIE, ModeleFiche.LISTE, 4, List.of())));
    }

    @Test
    void laCommandeDePreparationNAQueCetteSource() {
        UUID preparation = UUID.randomUUID();
        ApercuFicheCommande commande = new ApercuFicheCommande(preparation, TriFiche.SAISIE, null, 4, null);

        assertEquals(preparation, commande.preparationId());
        assertNull(commande.filtres());
        assertNull(commande.imageIds());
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

    private static Fiches.ElementFiche elementImage(String forme, int ordre, UUID sens, String categorie) {
        ImageVue image = image();
        return new Fiches.ElementFiche(image.id(), forme, null, ordre, sens, categorie, image);
    }

    private static ImageVue image() {
        return image(null);
    }

    private static ImageVue image(String aRemplacer) {
        return new ImageVue(UUID.randomUUID(), ZOE, EtatImage.VERSEE, aRemplacer, aRemplacer == null,
                TypeImage.IMAGE_LIBRE, false, null);
    }
}
