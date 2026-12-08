package fr.corpusmots.importation.api;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** Correction du Mot d'une paire d'Import. */
public record ImportCorrectionPaireDto(
        @Schema(required = true, description = "Mot corrigé : espaces réduites et rogné ; 100 caractères au plus une"
                + " fois normalisé ; vide accepté (mot manquant)") String motPropose) {
}
