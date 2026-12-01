package fr.corpusmots.fiches.service;

import java.util.UUID;

/** Mot de la Préparation source, dans l'ordre de saisie ; {@code selectionne} est faux s'il est retiré de la Fiche. */
public record MotFicheVue(UUID motPreparationId, String forme, boolean selectionne) {
}
