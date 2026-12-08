package fr.corpusmots.importation.service;

import fr.corpusmots.vocabulaire.service.CategorieGrammaticale;

/** Nouveau Sens choisi pour une paire d'Import : libellé tapé dans la Création de Sens et catégorie grammaticale. */
public record NouveauSensImportCommande(String libelle, CategorieGrammaticale categorie) {
}
