package fr.corpusmots.fiches.api;

import fr.corpusmots.fiches.service.CarteFicheVue;
import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** Carte d'une Fiche : le Mot, et son Image ou un cadre vide. */
public record CarteFicheDto(
        @Schema(required = true, description = "Identifiant du Mot dans la Préparation") UUID motPreparationId,
        @Schema(required = true, description = "Mot affiché sous l'Image ou sous le cadre vide") String forme,
        @Schema(nullable = true, description = "Article du Mot, toujours en minuscules (le, la, l', les, un, une,"
                + " des), null s'il n'est pas connu. Affiché devant la forme : l' accolé sans espace, les autres suivis"
                + " d'une espace") String article,
        @Schema(nullable = true, description = "Image de la carte, null pour un cadre vide") FicheImageDto image,
        @Schema(nullable = true, enumeration = { "a_illustrer", "image_supprimee" },
                description = "Raison du cadre vide, null si la carte porte une Image")
        String cadreVide) {

    static CarteFicheDto de(CarteFicheVue vue) {
        return new CarteFicheDto(vue.motPreparationId(), vue.forme(), vue.article(), FicheImageDto.de(vue.image()),
                vue.cadreVide() == null ? null : vue.cadreVide().valeur());
    }
}
