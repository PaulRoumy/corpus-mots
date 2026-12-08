package fr.corpusmots.importation.service;

import java.util.List;
import java.util.UUID;

/**
 * Détection du Mot d'une paire d'Import, calculée par {@code vocabulaire.service.DetectionMots} (AD-2) : la forme
 * normalisée, le Mot existant ({@code motId}, {@code null} pour un Mot nouveau) et ses Sens visibles, par libellé,
 * « à compléter » en dernier.
 */
public record ImportDetectionVue(String forme, UUID motId, List<ImportSensDetecteVue> sens) {
}
