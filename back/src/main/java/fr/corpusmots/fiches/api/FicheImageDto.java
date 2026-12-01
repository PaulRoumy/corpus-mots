package fr.corpusmots.fiches.api;

import fr.corpusmots.vocabulaire.service.ImageVue;
import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** Image d'une carte de Fiche, telle que vocabulaire la montre à l'enseignant connecté (AD-16). */
public record FicheImageDto(
        @Schema(required = true) UUID id,
        @Schema(required = true) UUID proprietaireId,
        @Schema(required = true, enumeration = { "privee", "versee", "abandonnee", "supprimee" }) String etat,
        @Schema(nullable = true, enumeration = { "retiree", "supprimee" },
                description = "État « à remplacer », calculé à la lecture ; null tant que l'Image reste disponible."
                        + " Une Image retirée de la Banque figure normalement sur la Fiche")
        String aRemplacer,
        @Schema(required = true, description = "Vrai si l'enseignant connecté peut réutiliser cette Image")
        boolean reutilisable) {

    static FicheImageDto de(ImageVue vue) {
        return vue == null ? null
                : new FicheImageDto(vue.id(), vue.proprietaireId(), vue.etat().valeur(), vue.aRemplacer(),
                        vue.reutilisable());
    }
}
