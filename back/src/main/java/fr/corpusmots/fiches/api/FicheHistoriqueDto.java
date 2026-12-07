package fr.corpusmots.fiches.api;

import fr.corpusmots.fiches.service.EcritureFiche;
import fr.corpusmots.fiches.service.FicheHistoriqueVue;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * Fiche de l'historique de l'enseignant connecté (story 4.7) : les réglages et la source de son dernier export
 * identique, de quoi afficher une Ligne d'historique et rouvrir la même Fiche. Ni le fichier, ni le format, ni les Mots
 * retirés : « Refaire » repart de tous les Mots de la source.
 */
public record FicheHistoriqueDto(
        @Schema(required = true) UUID id,
        @Schema(required = true, description = "Titre de la Fiche, nettoyé ; vide si elle n'en avait pas") String titre,
        @Schema(required = true, enumeration = { "cartes", "liste", "activite", "planche" }) String modele,
        @Schema(required = true, type = SchemaType.ARRAY, implementation = EcritureFicheDto.class,
                description = "Écritures, dans l'ordre capitales, script, cursive, arial ; vide : « Sans texte »")
        List<String> ecritures,
        @Schema(required = true) boolean afficherArticle,
        @Schema(required = true, enumeration = { "saisie", "alphabetique", "categorie" }) String tri,
        @Schema(required = true, description = "1, 2, 4, 6 ou 8") int cartesParPage,
        @Schema(required = true, description = "Consigne de la fiche d'activité, nettoyée ; vide si absente")
        String consigne,
        @Schema(required = true) SourceFicheDto source,
        @Schema(required = true, description = "Faux si la Préparation source ou le Thème filtré a été supprimé :"
                + " la Fiche ne peut plus être refaite telle quelle. Une sélection reste toujours disponible : à"
                + " « Refaire », les Images qui ne sont plus proposables sont écartées") boolean sourceDisponible,
        @Schema(required = true, description = "Date du dernier export identique (même source, mêmes réglages)")
        OffsetDateTime exporteeLe) {

    static FicheHistoriqueDto de(FicheHistoriqueVue vue) {
        return new FicheHistoriqueDto(vue.id(), vue.titre(), vue.modele().valeur(),
                vue.ecritures().stream().map(EcritureFiche::valeur).toList(), vue.afficherArticle(),
                vue.tri().valeur(), vue.cartesParPage(), vue.consigne(), SourceFicheDto.de(vue.source()),
                vue.sourceDisponible(), vue.exporteeLe());
    }
}
