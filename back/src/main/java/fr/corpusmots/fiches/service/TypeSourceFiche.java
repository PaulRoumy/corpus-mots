package fr.corpusmots.fiches.service;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * Type de la source d'une Fiche de l'historique (story 4.7) : {@code preparation}, {@code filtres} (Fiche thématique)
 * ou {@code selection} (sélection d'Images de la Banque). Même valeur dans l'API et en base.
 */
public enum TypeSourceFiche {
    PREPARATION,
    FILTRES,
    SELECTION;

    public String valeur() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Type de valeur {@code valeur}, vide pour toute autre chaîne ou {@code null}. */
    public static Optional<TypeSourceFiche> deValeur(String valeur) {
        return Arrays.stream(values()).filter(type -> type.valeur().equals(valeur)).findFirst();
    }
}
