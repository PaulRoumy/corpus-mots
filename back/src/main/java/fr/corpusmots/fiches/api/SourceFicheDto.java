package fr.corpusmots.fiches.api;

import fr.corpusmots.fiches.service.FiltresFiche;
import fr.corpusmots.fiches.service.SourceFicheVue;
import java.util.List;
import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * Source d'une Fiche de l'historique (story 4.7), de quoi rouvrir la même Fiche : une Préparation, des filtres de
 * Banque (Fiche thématique) ou une sélection d'Images, et son libellé pris à l'export.
 */
public record SourceFicheDto(
        @Schema(required = true, enumeration = { "preparation", "filtres", "selection" },
                description = "Type de la source ; seul le champ correspondant est renseigné") String type,
        @Schema(nullable = true, description = "Préparation source, pour le type preparation") UUID preparationId,
        @Schema(nullable = true, description = "Filtres de la Fiche thématique, pour le type filtres")
        FiltresFicheDto filtres,
        @Schema(nullable = true, description = "Images de la sélection, dans l'ordre de la sélection, pour le type"
                + " selection") List<UUID> imageIds,
        @Schema(nullable = true, description = "Libellé de la source pris à l'export et figé : le nom de la"
                + " Préparation (le titre de son Album si elle n'a pas de nom), le nom du Thème filtré ; null pour une"
                + " sélection ou des filtres sans Thème") String libelle) {

    static SourceFicheDto de(SourceFicheVue vue) {
        FiltresFiche filtres = vue.filtres();
        return new SourceFicheDto(vue.type().valeur(), vue.preparationId(),
                filtres == null ? null : new FiltresFicheDto(filtres.provenance().valeur(), filtres.themeId(),
                        filtres.section() == null ? null : filtres.section().valeur(),
                        filtres.categorie() == null ? null : filtres.categorie().valeur()),
                vue.imageIds(), vue.libelle());
    }
}
