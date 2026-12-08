package fr.corpusmots.importation.api;

import fr.corpusmots.importation.service.ImportPaireVue;
import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * Paire image + mot extraite d'un fichier d'Import, sans ses octets : l'image se lit par
 * {@code GET /imports/{id}/paires/{paireId}/fichier}.
 */
public record ImportPaireDto(
        @Schema(required = true) UUID id,
        @Schema(required = true, description = "Texte brut voisin de l'image (espaces réduites, rogné, 200 caractères"
                + " au plus) ; vide si aucun texte n'était voisin") String motPropose,
        @Schema(required = true, description = "Rang dans le document, à partir de 1") int ordre,
        @Schema(required = true, description = "Largeur de l'image réduite, en pixels") int largeur,
        @Schema(required = true, description = "Hauteur de l'image réduite, en pixels") int hauteur) {

    static ImportPaireDto de(ImportPaireVue vue) {
        return new ImportPaireDto(vue.id(), vue.motPropose(), vue.ordre(), vue.largeur(), vue.hauteur());
    }
}
