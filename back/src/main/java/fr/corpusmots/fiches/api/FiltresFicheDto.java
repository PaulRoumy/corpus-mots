package fr.corpusmots.fiches.api;

import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * Filtres d'une Fiche thématique (story 4.6), mêmes valeurs et même sens que les paramètres de {@code GET /images} :
 * Images proposables de l'enseignant connecté, tous Albums confondus. Au plus 100 Images : les premières dans l'ordre
 * de la Banque (forme du Mot, puis Sens, puis la plus récente), quel que soit le tri de la Fiche.
 */
public record FiltresFicheDto(
        @Schema(required = true, enumeration = { "mes-mots", "banque", "tout" },
                description = "mes-mots : mes Images, versées ou non ; banque : les Images versées de l'école ; tout :"
                        + " l'union des deux")
        String provenance,
        @Schema(nullable = true, description = "Thème de l'Image ; son nom préremplit le titre. Un Thème inconnu est"
                + " refusé") UUID themeId,
        @Schema(nullable = true, enumeration = { "ps", "ms", "gs" }, description = "Section cochée sur l'Image ; avec"
                + " mes-mots, aussi la Section d'une de mes Préparations qui utilise l'Image") String section,
        @Schema(nullable = true, enumeration = { "nom", "verbe", "adjectif", "adverbe", "autre" },
                description = "Catégorie grammaticale du Sens de l'Image") String categorie) {
}
