package fr.corpusmots.fiches.api;

import fr.corpusmots.fiches.service.MotFicheVue;
import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * Élément de la source, avec sa sélection dans la Fiche : Mot de la Préparation dans l'ordre de saisie, ou Image d'une
 * Fiche thématique ou d'une sélection dans l'ordre de la source.
 */
public record MotFicheDto(
        @Schema(required = true, description = "Identifiant du Mot dans la Préparation ; pour une Fiche"
                + " thématique ou une sélection, identifiant de l'Image") UUID motPreparationId,
        @Schema(required = true) String forme,
        @Schema(required = true, description = "Faux si le Mot est retiré de la Fiche") boolean selectionne) {

    static MotFicheDto de(MotFicheVue vue) {
        return new MotFicheDto(vue.motPreparationId(), vue.forme(), vue.selectionne());
    }
}
