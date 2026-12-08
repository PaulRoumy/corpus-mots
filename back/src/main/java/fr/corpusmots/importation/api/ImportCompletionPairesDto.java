package fr.corpusmots.importation.api;

import java.util.List;
import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * Valeurs de classement à appliquer en lot à des paires d'un brouillon d'Import : un champ absent n'est touché sur
 * aucune paire. Les Thèmes et les Sections s'ajoutent à ceux de chaque paire, ou s'en retirent ; une même valeur ne
 * peut pas être ajoutée et retirée. Au moins un champ est donné en plus des paires.
 */
public record ImportCompletionPairesDto(
        @Schema(required = true, minItems = 1,
                description = "Paires du brouillon, 1000 distinctes au plus ; un doublon compte une fois")
        List<UUID> paireIds,
        @Schema(description = "Album d'origine donné à chaque paire ; exclut retirerAlbum") UUID albumId,
        @Schema(description = "Vrai pour retirer l'Album de chaque paire") Boolean retirerAlbum,
        @Schema(description = "Module, de n'importe quel Album, donné à chaque paire ; exclut retirerModule")
        UUID moduleId,
        @Schema(description = "Vrai pour retirer le Module de chaque paire") Boolean retirerModule,
        @Schema(maxItems = 100, description = "Thèmes ajoutés à ceux de chaque paire, 100 au plus")
        List<UUID> themeIds,
        @Schema(maxItems = 100, description = "Thèmes retirés de chaque paire, là où ils sont, 100 au plus")
        List<UUID> retirerThemeIds,
        @Schema(type = SchemaType.ARRAY, implementation = ImportSectionDto.class,
                description = "Sections ajoutées à celles de chaque paire") List<String> sections,
        @Schema(type = SchemaType.ARRAY, implementation = ImportSectionDto.class,
                description = "Sections retirées de chaque paire, là où elles sont") List<String> retirerSections,
        @Schema(description = "Type d'Image donné à chaque paire",
                enumeration = { "image_album", "image_libre", "photo_personnelle", "inconnu" }) String typeImage,
        @Schema(description = "Source donnée à chaque paire : rognée, 500 caractères au plus ; vide pour la retirer")
        String source,
        @Schema(description = "Licence du Sélecteur de licence donnée à chaque paire",
                enumeration = { "arasaac_cc_by_nc_sa", "sclera_cc_by_nc", "mulberry_cc_by_sa", "cc0_domaine_public",
                        "pixabay", "autre_inconnue" })
        String licence) {
}
