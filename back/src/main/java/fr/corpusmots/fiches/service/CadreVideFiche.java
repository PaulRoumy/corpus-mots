package fr.corpusmots.fiches.service;

import java.util.Locale;

/**
 * Raison du cadre vide d'une carte, à la place de l'Image : {@code a_illustrer} pour un Mot sans Image liée,
 * {@code image_supprimee} pour une Image que {@code vocabulaire} signale {@code supprimee}. Le Mot reste affiché dessous.
 */
public enum CadreVideFiche {
    A_ILLUSTRER,
    IMAGE_SUPPRIMEE;

    public String valeur() {
        return name().toLowerCase(Locale.ROOT);
    }
}
