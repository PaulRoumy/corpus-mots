package fr.corpusmots.importation.api;

import fr.corpusmots.importation.service.ImportFichierVue;
import java.util.List;
import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * Fichier déposé dans un brouillon d'Import : extrait, avec ses paires dans l'ordre du document, ou en problème, sans
 * paire, avec le code du problème à traduire sur sa carte.
 */
public record ImportFichierDto(
        @Schema(required = true) UUID id,
        @Schema(required = true, description = "Nom du fichier déposé") String nom,
        @Schema(required = true, description = "Rang de dépôt dans le brouillon, à partir de 1") int ordre,
        @Schema(required = true, enumeration = { ImportFichierVue.EXTRAIT, ImportFichierVue.PROBLEME }) String statut,
        @Schema(description = "Code du problème, présent seulement si statut = probleme",
                enumeration = { "importation.format_ancien", "importation.fichier_illisible" }) String codeProbleme,
        @Schema(required = true, description = "Images du fichier non reprises, d'un format refusé (EMF, WMF, TIFF,"
                + " SVG…) ou absentes du fichier") int imagesIgnorees,
        @Schema(required = true, description = "Paires extraites, dans l'ordre du document ; vide pour un fichier en"
                + " problème. Une image déjà gardée dans le brouillon n'en donne pas une seconde")
        List<ImportPaireDto> paires) {

    static ImportFichierDto de(ImportFichierVue vue) {
        return new ImportFichierDto(vue.id(), vue.nom(), vue.ordre(), vue.statut(), vue.codeProbleme(),
                vue.imagesIgnorees(), vue.paires().stream().map(ImportPaireDto::de).toList());
    }
}
