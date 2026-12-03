package fr.corpusmots.fiches.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import fr.corpusmots.referentiels.service.AlbumVue;
import fr.corpusmots.vocabulaire.service.CarteIdentiteImageVue;
import fr.corpusmots.vocabulaire.service.Licence;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Crédits d'une Fiche, sans base : groupes, ordre, dédoublonnage, clause de partage à l'identique (story 4.3). */
class CreditsFicheTest {

    private static final String ARASAAC = "Pictogrammes : Sergio Palao. Origine : ARASAAC (https://arasaac.org)."
            + " Propriété : Gobierno de Aragón (Espagne). Licence : CC BY-NC-SA 4.0.";
    private static final String SA = "Cette fiche est partagée sous la même licence (CC BY-SA ou CC BY-NC-SA).";

    @Test
    void deuxPictogrammesArasaacEtUnMulberryDonnentUneMentionChacunPuisLaClauseSa() {
        List<String> mentions = CreditsFiche.mentions(List.of(
                carte(Licence.ARASAAC_CC_BY_NC_SA, "Sergio Palao, propriété du Gouvernement d'Aragon", "ARASAAC n° 1"),
                carte(Licence.MULBERRY_CC_BY_SA, "Steve Lee", null),
                carte(Licence.ARASAAC_CC_BY_NC_SA, "Sergio Palao, propriété du Gouvernement d'Aragon", "ARASAAC n° 2")));

        assertEquals(List.of(ARASAAC,
                "Symboles Mulberry (mulberrysymbols.org) : Steve Lee. Licence : CC BY-SA 4.0.",
                SA), mentions);
    }

    @Test
    void lesGroupesSuiventLOrdreFixeEtLesAuteursSontDedoublonnesEtTries() {
        AlbumVue galette = album("Roule galette", "Natha Caputo", "Flammarion");
        AlbumVue ours = album("Bon appétit Monsieur Lapin", "Claude Boujon", "");
        List<String> mentions = CreditsFiche.mentions(List.of(
                carte(Licence.USAGE_PEDAGOGIQUE_ALBUM, "x", null, galette),
                carte(Licence.CC0_DOMAINE_PUBLIC, "Domaine", "openclipart"),
                carte(Licence.PIXABAY, "Zébulon", "pixabay.com"),
                carte(Licence.DROITS_AUTEUR_ENSEIGNANT, "Claire M.", null),
                carte(Licence.DROITS_AUTEUR_ENSEIGNANT, "Élodie", null),
                carte(Licence.DROITS_AUTEUR_ENSEIGNANT, "Claire M.", null),
                carte(Licence.SCLERA_CC_BY_NC, "Sclera vzw", "sclera.be"),
                carte(Licence.AUTRE_INCONNUE, "Paul", "dessin"),
                carte(null, null, "internet"),
                carte(Licence.USAGE_PEDAGOGIQUE_ALBUM, "x", null, ours),
                carte(Licence.USAGE_PEDAGOGIQUE_ALBUM, "y", null, galette),
                carte(Licence.PIXABAY, "anne", null)));

        assertEquals(List.of(
                "Pictogrammes Sclera (sclera.be) : Sclera vzw. Licence : CC BY-NC 4.0.",
                "Photos : Claire M., Élodie.",
                "Images Pixabay : anne, Zébulon.",
                "Autres images : auteur non renseigné (internet) ; Paul (dessin).",
                "Illustrations extraites de « Bon appétit Monsieur Lapin », Claude Boujon. Usage pédagogique.",
                "Illustrations extraites de « Roule galette », Natha Caputo, Flammarion. Usage pédagogique."),
                mentions);
    }

    @Test
    void cc0SeulNeDonneRienEtAucuneImageNonPlus() {
        assertEquals(List.of(), CreditsFiche.mentions(List.of(carte(Licence.CC0_DOMAINE_PUBLIC, "a", "b"))));
        assertEquals(List.of(), CreditsFiche.mentions(List.of()));
    }

    @Test
    void unMulberrySeulDonneAussiLaClauseSaEnDernier() {
        assertEquals(List.of("Symboles Mulberry (mulberrysymbols.org) : A, B. Licence : CC BY-SA 4.0.", SA),
                CreditsFiche.mentions(List.of(carte(Licence.MULBERRY_CC_BY_SA, "B", null),
                        carte(Licence.MULBERRY_CC_BY_SA, " A ", null))));
    }

    @Test
    void uneImageDAlbumSansAlbumConnuGardeSaReference() {
        assertEquals(List.of("Autres images : Natha Caputo (album)."), CreditsFiche.mentions(
                List.of(carte(Licence.USAGE_PEDAGOGIQUE_ALBUM, "Natha Caputo", "album"))));
    }

    private static CarteIdentiteImageVue carte(Licence licence, String auteur, String source) {
        return carte(licence, auteur, source, null);
    }

    private static CarteIdentiteImageVue carte(Licence licence, String auteur, String source, AlbumVue album) {
        return new CarteIdentiteImageVue(null, null, null, false, album, licence, source, auteur, List.of(), null, null,
                List.of(), false);
    }

    private static AlbumVue album(String titre, String auteur, String editeur) {
        return new AlbumVue(UUID.randomUUID(), titre, auteur, editeur, UUID.randomUUID(), 0);
    }
}
