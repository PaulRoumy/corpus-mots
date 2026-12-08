package fr.corpusmots.importation.api;

import fr.corpusmots.importation.service.ImportDetectionVue;
import java.util.List;
import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** Détection du Mot d'une paire d'Import : Mot existant visible de l'enseignant connecté et ses Sens, ou Mot nouveau. */
public record ImportDetectionDto(
        @Schema(required = true, description = "Mot normalisé (article initial retiré)") String forme,
        @Schema(description = "Mot existant de cette forme, accents compris ; absent pour un Mot nouveau") UUID motId,
        @Schema(required = true, description = "Sens visibles du Mot existant, par libellé, « à compléter » en dernier ;"
                + " vide pour un Mot nouveau") List<ImportSensDetecteDto> sens) {

    static ImportDetectionDto de(ImportDetectionVue vue) {
        return new ImportDetectionDto(vue.forme(), vue.motId(),
                vue.sens().stream().map(ImportSensDetecteDto::de).toList());
    }
}
