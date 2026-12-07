package fr.corpusmots.fiches.service;

import java.util.List;

/**
 * Fiche calculée, sans rien stocker (AD-12) : titre prérempli (titre de l'Album, nom du Thème filtré, ou vide), tous
 * les éléments de la source avec leur sélection (Mots de la Préparation, ou Images d'une Fiche thématique ou d'une
 * sélection), pages découpées selon le Modèle, nombre de cartes dont l'Image est supprimée, mentions de crédits des
 * Images des cartes retenues ({@link CreditsFiche}) et {@code tronquee}, vrai si une Fiche thématique a laissé de côté
 * des Images au-delà de {@value Fiches#IMAGES_MAX_SOURCE}. L'Aperçu et les exports reprennent ce même calcul.
 */
public record ApercuFicheVue(String titre, List<MotFicheVue> mots, List<PageFicheVue> pages,
        int nombreImagesSupprimees, List<String> credits, boolean tronquee) {

    /** La même Fiche, avec ces crédits. */
    ApercuFicheVue avecCredits(List<String> nouveauxCredits) {
        return new ApercuFicheVue(titre, mots, pages, nombreImagesSupprimees, List.copyOf(nouveauxCredits), tronquee);
    }

    /** La même Fiche, tronquée ou non. */
    ApercuFicheVue avecTronquee(boolean nouvelleTronquee) {
        return new ApercuFicheVue(titre, mots, pages, nombreImagesSupprimees, credits, nouvelleTronquee);
    }
}
