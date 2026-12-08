package fr.corpusmots.importation.api;

import fr.corpusmots.importation.service.ImportBrouillonVue;
import java.util.List;
import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** Brouillon d'Import de l'enseignant connecté : son état et ses fichiers, dans l'ordre de dépôt. */
public record ImportBrouillonDto(
        @Schema(required = true) UUID id,
        @Schema(required = true, enumeration = { ImportBrouillonVue.EN_COURS, ImportBrouillonVue.VALIDE,
                ImportBrouillonVue.ABANDONNE }) String etat,
        @Schema(required = true, description = "Fichiers déposés, dans l'ordre de dépôt") List<ImportFichierDto> fichiers) {

    static ImportBrouillonDto de(ImportBrouillonVue vue) {
        return new ImportBrouillonDto(vue.id(), vue.etat(), vue.fichiers().stream().map(ImportFichierDto::de).toList());
    }
}
