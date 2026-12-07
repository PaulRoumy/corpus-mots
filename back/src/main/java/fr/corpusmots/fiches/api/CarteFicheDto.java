package fr.corpusmots.fiches.api;

import fr.corpusmots.fiches.service.CarteFicheVue;
import java.util.List;
import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** Carte d'une Fiche : le Mot, et son Image ou un cadre vide ; pour une planche, d'autres Images du Sens. */
public record CarteFicheDto(
        @Schema(required = true, description = "Identifiant du Mot dans la Préparation ; pour une Fiche"
                + " thématique ou une sélection, identifiant de l'Image (de la première Image de la rangée pour une"
                + " planche)") UUID motPreparationId,
        @Schema(required = true, description = "Mot affiché sous l'Image ou sous le cadre vide ; dans une planche,"
                + " dans une colonne à gauche des Images, et rien sous les Images") String forme,
        @Schema(nullable = true, description = "Article du Mot, toujours en minuscules (le, la, l', les, un, une,"
                + " des), null s'il n'est pas connu. Affiché devant la forme : l' accolé sans espace, les autres suivis"
                + " d'une espace") String article,
        @Schema(nullable = true, description = "Image de la carte, null pour un cadre vide") FicheImageDto image,
        @Schema(nullable = true, enumeration = { "a_illustrer", "image_supprimee" },
                description = "Raison du cadre vide, null si la carte porte une Image")
        String cadreVide,
        @Schema(required = true, description = "Planche de catégorisation seulement : autres Images proposables du"
                + " Sens retenu, dans le classement de la détection, sans l'Image liée ; 3 au plus avec une Image liée,"
                + " 4 au plus sans. Pour une Fiche thématique ou une sélection : les Images suivantes du même Sens"
                + " prises dans la source, 3 au plus. Toujours présent, vide pour les autres Modèles. Une rangée qui en"
                + " porte n'affiche pas de cadre vide")
        List<FicheImageDto> autresImages) {

    static CarteFicheDto de(CarteFicheVue vue) {
        return new CarteFicheDto(vue.motPreparationId(), vue.forme(), vue.article(), FicheImageDto.de(vue.image()),
                vue.cadreVide() == null ? null : vue.cadreVide().valeur(),
                vue.autresImages().stream().map(FicheImageDto::de).toList());
    }
}
