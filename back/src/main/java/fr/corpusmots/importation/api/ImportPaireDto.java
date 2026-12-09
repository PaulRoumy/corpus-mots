package fr.corpusmots.importation.api;

import fr.corpusmots.commun.service.Section;
import fr.corpusmots.importation.service.ImportPaireVue;
import java.util.List;
import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * Paire image + mot extraite d'un fichier d'Import, sans ses octets (l'image se lit par
 * {@code GET /imports/{id}/paires/{paireId}/fichier}), avec sa vérification (écart, type d'Image, Mot manquant,
 * détection du Mot et Sens choisi) et son classement, complété en lot (Album, Module, Thèmes, Sections, source,
 * licence, Album d'origine requis), et l'Image créée par sa validation.
 */
public record ImportPaireDto(
        @Schema(required = true) UUID id,
        @Schema(required = true, description = "Mot de la paire : texte brut voisin de l'image (espaces réduites, rogné,"
                + " 200 caractères au plus), ou correction de l'enseignant ; vide si aucun texte n'était voisin")
        String motPropose,
        @Schema(required = true, description = "Rang dans le document, à partir de 1") int ordre,
        @Schema(required = true, description = "Largeur de l'image réduite, en pixels") int largeur,
        @Schema(required = true, description = "Hauteur de l'image réduite, en pixels") int hauteur,
        @Schema(required = true, description = "Vrai si l'enseignant a écarté la paire : elle ne sera pas importée")
        boolean ecartee,
        @Schema(required = true, description = "Type de l'Image à créer, inconnu par défaut",
                enumeration = { "image_album", "image_libre", "photo_personnelle", "inconnu" }) String typeImage,
        @Schema(required = true, description = "Vrai si le Mot est vide une fois normalisé : la paire est bloquante"
                + " jusqu'à correction ou écart") boolean motManquant,
        @Schema(description = "Détection du Mot, absente si le Mot manque") ImportDetectionDto detection,
        @Schema(description = "Sens choisi, absent si aucun ; le Sens unique d'un Mot existant est choisi d'office")
        ImportSensChoisiDto sensChoisi,
        @Schema(required = true, description = "Vrai pour une paire non écartée dont le Mot existant a plusieurs Sens"
                + " visibles, sans Sens choisi : la validation refusera la paire dans cet état") boolean sensAChoisir,
        @Schema(nullable = true, description = "Album d'origine ; null si aucun (ou s'il n'existe plus)")
        ImportAlbumDto album,
        @Schema(nullable = true, description = "Module, de n'importe quel Album ; null si aucun (ou s'il n'existe plus)")
        ImportModuleDto module,
        @Schema(required = true, description = "Thèmes de la paire, par nom") List<ImportThemeDto> themes,
        @Schema(required = true, type = SchemaType.ARRAY, implementation = ImportSectionDto.class,
                description = "Sections de la paire, dans l'ordre PS, MS, GS")
        List<String> sections,
        @Schema(nullable = true, description = "Source, null si elle n'est pas renseignée") String source,
        @Schema(nullable = true, description = "Licence choisie dans le Sélecteur de licence, null si aucune",
                enumeration = { "arasaac_cc_by_nc_sa", "sclera_cc_by_nc", "mulberry_cc_by_sa", "cc0_domaine_public",
                        "pixabay", "autre_inconnue" })
        String licence,
        @Schema(required = true, description = "Vrai pour une paire non écartée de type image d'album sans Album"
                + " (Album d'origine requis) : la validation refusera la paire dans cet état") boolean albumRequis,
        @Schema(nullable = true, description = "Image créée par la validation de la paire, dans Mes mots ; null tant"
                + " que la paire n'est pas validée") UUID imageId) {

    static ImportPaireDto de(ImportPaireVue vue) {
        return new ImportPaireDto(vue.id(), vue.motPropose(), vue.ordre(), vue.largeur(), vue.hauteur(), vue.ecartee(),
                vue.typeImage(), vue.motManquant(),
                vue.detection() == null ? null : ImportDetectionDto.de(vue.detection()),
                vue.sensChoisi() == null ? null : ImportSensChoisiDto.de(vue.sensChoisi()), vue.sensAChoisir(),
                vue.album() == null ? null : new ImportAlbumDto(vue.album().id(), vue.album().titre()),
                vue.module() == null ? null : new ImportModuleDto(vue.module().id(), vue.module().nom()),
                vue.themes().stream().map(theme -> new ImportThemeDto(theme.id(), theme.nom())).toList(),
                vue.sections().stream().map(Section::valeur).toList(), vue.source(), vue.licence(),
                vue.albumRequis(), vue.imageId());
    }
}
