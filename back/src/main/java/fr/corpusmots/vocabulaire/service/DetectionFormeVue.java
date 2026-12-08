package fr.corpusmots.vocabulaire.service;

import java.util.List;

/**
 * Détection d'un Mot d'Import (FR-24, story 5.2) : {@code forme} est la saisie normalisée par
 * {@link Lexique#normaliser} ; {@code mot} le Mot existant exactement de cette forme ({@code forme_cle}, accents
 * comptés, AD-10) s'il est visible de l'enseignant courant (AD-2), {@code null} pour un Mot nouveau ; {@code sens} ses
 * Sens visibles, par libellé, « à compléter » en dernier, vide pour un Mot nouveau.
 */
public record DetectionFormeVue(String forme, MotVue mot, List<SensProposeVue> sens) {
}
