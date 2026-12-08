package fr.corpusmots.importation.service;

import java.util.UUID;

/** Sens visible du Mot détecté d'une paire d'Import ; {@code aCompleter} pour le Sens par défaut, sans catégorie. */
public record ImportSensDetecteVue(UUID id, String libelle, String categorie, boolean aCompleter) {
}
