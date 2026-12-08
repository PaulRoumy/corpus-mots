package fr.corpusmots.importation.api;

import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** Choix du Sens d'une paire d'Import : un Sens visible de son Mot, ou un nouveau Sens ; l'un ou l'autre. */
public record ImportChoixSensDto(
        @Schema(description = "Sens visible du Mot de la paire ; absent si nouveauSens est donné") UUID sensId,
        @Schema(description = "Nouveau Sens, créé seulement à la validation ; absent si sensId est donné")
        ImportNouveauSensDto nouveauSens) {
}
