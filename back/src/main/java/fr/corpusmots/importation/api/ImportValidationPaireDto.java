package fr.corpusmots.importation.api;

import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** Validation d'une paire d'Import : la Préparation facultative où lier l'Image, la même pour toutes les paires. */
public record ImportValidationPaireDto(
        @Schema(nullable = true, description = "Préparation de l'enseignant où lier l'Image créée ; absente : aucune")
        UUID preparationId) {
}
