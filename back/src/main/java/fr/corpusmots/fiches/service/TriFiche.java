package fr.corpusmots.fiches.service;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * Tri des cartes d'une Fiche : {@code saisie} (ordre de saisie de la Préparation), {@code alphabetique} (ordre
 * alphabétique français, puis ordre de saisie) ou {@code categorie} (catégorie grammaticale, puis ordre alphabétique).
 * Même valeur dans l'API et dans le front.
 */
public enum TriFiche {
    SAISIE,
    ALPHABETIQUE,
    CATEGORIE;

    public String valeur() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Tri de valeur {@code valeur}, vide pour toute autre chaîne ou {@code null}. */
    public static Optional<TriFiche> deValeur(String valeur) {
        return Arrays.stream(values()).filter(tri -> tri.valeur().equals(valeur)).findFirst();
    }
}
