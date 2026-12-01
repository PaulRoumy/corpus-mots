package fr.corpusmots.fiches.api;

import fr.corpusmots.fiches.service.MotFicheVue;
import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** Mot de la Préparation source, dans l'ordre de saisie, avec sa sélection dans la Fiche. */
public record MotFicheDto(
        @Schema(required = true, description = "Identifiant du Mot dans la Préparation") UUID motPreparationId,
        @Schema(required = true) String forme,
        @Schema(required = true, description = "Faux si le Mot est retiré de la Fiche") boolean selectionne) {

    static MotFicheDto de(MotFicheVue vue) {
        return new MotFicheDto(vue.motPreparationId(), vue.forme(), vue.selectionne());
    }
}
