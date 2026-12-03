package fr.corpusmots.fiches.service;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * Écriture d'une ligne sous l'Image d'une carte (story 4.2, FR-28), dans l'ordre fixe des lignes : {@code capitales}
 * (Andika en majuscules), {@code script} (Andika), {@code cursive} (Playwrite FR Moderne) et {@code arial} (Arial).
 * Aucune Écriture : « Sans texte ». Même valeur dans l'API et dans le front ({@code ecritures-fiche.ts}).
 */
public enum EcritureFiche {
    CAPITALES,
    SCRIPT,
    CURSIVE,
    ARIAL;

    public String valeur() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Écriture de valeur {@code valeur}, vide pour toute autre chaîne ou {@code null}. */
    public static Optional<EcritureFiche> deValeur(String valeur) {
        return Arrays.stream(values()).filter(ecriture -> ecriture.valeur().equals(valeur)).findFirst();
    }
}
