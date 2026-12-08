package fr.corpusmots.importation.service;

import java.util.UUID;

/**
 * Sens choisi d'une paire d'Import (AD-11) : un Sens existant du Mot ({@code sensId}), ou un nouveau Sens, créé
 * seulement à la validation ({@code nouveauSensLibelle} et {@code nouveauSensCategorie}) ; l'un ou l'autre.
 */
public record ImportSensChoisiVue(UUID sensId, String nouveauSensLibelle, String nouveauSensCategorie) {
}
