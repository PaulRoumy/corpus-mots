package fr.corpusmots.importation.api;

import fr.corpusmots.importation.service.ImportPaireVue;
import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * Paire image + mot extraite d'un fichier d'Import, sans ses octets (l'image se lit par
 * {@code GET /imports/{id}/paires/{paireId}/fichier}), avec sa vérification : écart, type d'Image, Mot manquant,
 * détection du Mot et Sens choisi.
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
                + " visibles, sans Sens choisi : la validation refusera la paire dans cet état") boolean sensAChoisir) {

    static ImportPaireDto de(ImportPaireVue vue) {
        return new ImportPaireDto(vue.id(), vue.motPropose(), vue.ordre(), vue.largeur(), vue.hauteur(), vue.ecartee(),
                vue.typeImage(), vue.motManquant(),
                vue.detection() == null ? null : ImportDetectionDto.de(vue.detection()),
                vue.sensChoisi() == null ? null : ImportSensChoisiDto.de(vue.sensChoisi()), vue.sensAChoisir());
    }
}
