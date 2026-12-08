package fr.corpusmots.importation.api;

import fr.corpusmots.importation.service.ImportSensChoisiVue;
import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** Sens choisi d'une paire d'Import : un Sens existant du Mot, ou un nouveau Sens créé à la validation ; l'un ou l'autre. */
public record ImportSensChoisiDto(
        @Schema(description = "Sens existant choisi ; absent si un nouveau Sens est choisi") UUID sensId,
        @Schema(description = "Nouveau Sens, créé à la validation ; absent si un Sens existant est choisi")
        ImportNouveauSensDto nouveauSens) {

    static ImportSensChoisiDto de(ImportSensChoisiVue vue) {
        return new ImportSensChoisiDto(vue.sensId(), vue.nouveauSensLibelle() == null ? null
                : new ImportNouveauSensDto(vue.nouveauSensLibelle(), vue.nouveauSensCategorie()));
    }
}
