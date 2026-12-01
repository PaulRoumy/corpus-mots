package fr.corpusmots.fiches.service;

import java.util.List;

/**
 * Fiche de cartes calculée, sans rien stocker (AD-12) : titre prérempli (titre de l'Album), tous les Mots de la
 * Préparation avec leur sélection, pages découpées selon le nombre de cartes par page, et nombre de cartes dont l'Image
 * est supprimée. L'Aperçu et les exports reprennent ce même calcul.
 */
public record ApercuFicheVue(String titre, List<MotFicheVue> mots, List<PageFicheVue> pages,
        int nombreImagesSupprimees) {
}
