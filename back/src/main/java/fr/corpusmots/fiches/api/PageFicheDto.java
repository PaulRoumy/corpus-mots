package fr.corpusmots.fiches.api;

import fr.corpusmots.fiches.service.PageFicheVue;
import java.util.List;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** Page d'une Fiche, avec ses cartes dans l'ordre du tri ; dans une liste illustrée, une carte par ligne (8 au plus). */
public record PageFicheDto(
        @Schema(required = true, description = "Numéro de la page, à partir de 1") int numero,
        @Schema(required = true, description = "Cartes de la page dans l'ordre du tri ; liste illustrée : une carte par"
                + " ligne") List<CarteFicheDto> cartes) {

    static PageFicheDto de(PageFicheVue vue) {
        return new PageFicheDto(vue.numero(), vue.cartes().stream().map(CarteFicheDto::de).toList());
    }
}
