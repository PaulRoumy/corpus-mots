package fr.corpusmots.importation.service;

/**
 * Brouillon rendu par {@link Imports#ouvrir} : le brouillon en cours de l'enseignant, et s'il vient d'être créé
 * ({@code cree}) ou existait déjà.
 */
public record OuvertureImportVue(ImportBrouillonVue brouillon, boolean cree) {
}
