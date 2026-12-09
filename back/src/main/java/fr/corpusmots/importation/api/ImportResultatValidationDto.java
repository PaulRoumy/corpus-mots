package fr.corpusmots.importation.api;

import fr.corpusmots.importation.service.ValidationPaireImportVue;
import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** Résultat de la validation d'une paire d'Import : l'Image créée dans Mes mots et ce qu'en dit la carte. */
public record ImportResultatValidationDto(
        @Schema(required = true, description = "Image créée (privee, dans Mes mots), la même au rejeu") UUID imageId,
        @Schema(nullable = true, description = "Mot de l'Image ; null au rejeu si l'Image a été supprimée depuis")
        UUID motId,
        @Schema(nullable = true, description = "Sens de l'Image ; null au rejeu si l'Image a été supprimée depuis")
        UUID sensId,
        @Schema(required = true, description = "Vrai si le Mot existait déjà au moment de la validation (créé par un"
                + " collègue depuis l'extraction compris) ; toujours vrai au rejeu") boolean motExistant,
        @Schema(required = true, description = "Sort de l'Image dans la Préparation : liee, non_liee (Mot déjà illustré"
                + " ou autre Sens retenu : Image dans Mes mots seulement) ou aucune (sans Préparation)",
                enumeration = { ValidationPaireImportVue.LIEE, ValidationPaireImportVue.NON_LIEE,
                        ValidationPaireImportVue.AUCUNE }) String preparation,
        @Schema(required = true, description = "Vrai si le brouillon est valide : plus aucune paire à valider")
        boolean brouillonValide) {

    static ImportResultatValidationDto de(ValidationPaireImportVue vue) {
        return new ImportResultatValidationDto(vue.imageId(), vue.motId(), vue.sensId(), vue.motExistant(),
                vue.preparation(), vue.brouillonValide());
    }
}
