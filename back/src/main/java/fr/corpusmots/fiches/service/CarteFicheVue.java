package fr.corpusmots.fiches.service;

import fr.corpusmots.vocabulaire.service.ImageVue;
import java.util.UUID;

/**
 * Carte d'une Fiche : le Mot ({@code forme}) et soit son Image, telle que {@code vocabulaire} l'a calculée pour
 * l'enseignant courant (AD-2, AD-16), soit un cadre vide ({@code image} nul) dont {@code cadreVide} donne la raison.
 */
public record CarteFicheVue(UUID motPreparationId, String forme, ImageVue image, CadreVideFiche cadreVide) {
}
