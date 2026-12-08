package fr.corpusmots.importation.api;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** Nouveau Sens d'une paire d'Import, tapé dans la Création de Sens ; il n'est créé qu'à la validation. */
public record ImportNouveauSensDto(
        @Schema(required = true, maxLength = 40, description = "Libellé court du Sens, autre que « à compléter »")
        String libelle,
        @Schema(required = true, description = "Catégorie grammaticale du Sens",
                enumeration = { "nom", "verbe", "adjectif", "adverbe", "autre" })
        String categorie) {
}
