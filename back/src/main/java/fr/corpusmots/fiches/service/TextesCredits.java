package fr.corpusmots.fiches.service;

import java.util.List;

/**
 * Textes des crédits d'une Fiche, regroupés par licence (FR-29, AD-20). <strong>Textes provisoires</strong> (décision de
 * Paul du 2026-12-03, choix 1a) en attendant Q-2 : c'est le seul endroit à corriger quand Q-2 sera tranchée.
 * {@link CreditsFiche} décide de l'ordre, du regroupement et du dédoublonnage ; cette classe ne fait que le texte.
 */
final class TextesCredits {

    /** Remplace un auteur non renseigné dans une liste d'auteurs. */
    static final String AUTEUR_NON_RENSEIGNE = "auteur non renseigné";

    static final String ARASAAC = "Pictogrammes : Sergio Palao. Origine : ARASAAC (https://arasaac.org)."
            + " Propriété : Gobierno de Aragón (Espagne). Licence : CC BY-NC-SA 4.0.";

    /** Dernière mention dès qu'une Image ARASAAC ou Mulberry figure sur la Fiche (partage à l'identique). */
    static final String PARTAGE_IDENTIQUE =
            "Cette fiche est partagée sous la même licence (CC BY-SA ou CC BY-NC-SA).";

    private static final String SEPARATEUR_AUTEURS = ", ";

    private static final String SEPARATEUR_AUTRES = " ; ";

    private TextesCredits() {
    }

    static String mulberry(List<String> auteurs) {
        return phrase("Symboles Mulberry (mulberrysymbols.org) : " + String.join(SEPARATEUR_AUTEURS, auteurs))
                + " Licence : CC BY-SA 4.0.";
    }

    static String sclera(List<String> auteurs) {
        return phrase("Pictogrammes Sclera (sclera.be) : " + String.join(SEPARATEUR_AUTEURS, auteurs))
                + " Licence : CC BY-NC 4.0.";
    }

    static String photos(List<String> auteurs) {
        return phrase("Photos : " + String.join(SEPARATEUR_AUTEURS, auteurs));
    }

    static String pixabay(List<String> auteurs) {
        return phrase("Images Pixabay : " + String.join(SEPARATEUR_AUTEURS, auteurs));
    }

    /** Une image de licence autre ou inconnue : « auteur (source) », ou l'auteur seul sans source. */
    static String autreImage(String auteur, String source) {
        return source == null ? auteur : auteur + " (" + source + ")";
    }

    static String autres(List<String> images) {
        return phrase("Autres images : " + String.join(SEPARATEUR_AUTRES, images));
    }

    /** Une mention par Album ; l'éditeur est omis s'il est vide (l'auteur aussi, en filet de sécurité). */
    static String album(String titre, String auteur, String editeur) {
        return phrase("Illustrations extraites de « " + titre + " »" + (auteur == null ? "" : ", " + auteur)
                + (editeur == null ? "" : ", " + editeur)) + " Usage pédagogique.";
    }

    /** Termine la phrase par un point, sauf si elle en a déjà un (auteur « Claire M. ») : jamais « M.. ». */
    private static String phrase(String texte) {
        return texte.endsWith(".") ? texte : texte + ".";
    }
}
