package fr.corpusmots.fiches.api;

import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * Schéma OpenAPI d'une Écriture dans la liste des Écritures d'un export de Fiche : une annotation {@code @Schema} ne peut
 * pas porter l'énumération des éléments d'une liste de chaînes. Jamais instancié ; {@link ExportFicheDto} garde une
 * {@code List<String>}, validée par la ressource.
 */
@Schema(type = SchemaType.STRING, enumeration = { "capitales", "script", "cursive", "arial" },
        description = "Écriture d'une ligne sous l'Image : capitales, script, cursive ou arial")
public final class EcritureFicheDto {

    private EcritureFicheDto() {
    }
}
