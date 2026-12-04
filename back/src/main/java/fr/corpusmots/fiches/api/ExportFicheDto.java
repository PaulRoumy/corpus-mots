package fr.corpusmots.fiches.api;

import java.util.List;
import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * Export d'une Fiche (cartes ou liste illustrée) : les réglages de l'Aperçu, le titre, les Écritures et l'affichage de l'article. Rien
 * n'est stocké.
 */
public record ExportFicheDto(
        @Schema(required = true, description = "Préparation source") UUID preparationId,
        @Schema(required = true, enumeration = { "saisie", "alphabetique", "categorie" },
                description = "Ordre de saisie, ordre alphabétique, ou catégorie grammaticale puis ordre alphabétique")
        String tri,
        @Schema(enumeration = { "cartes", "liste" }, defaultValue = "cartes",
                description = "Modèle : cartes (une Image grande par carte, le Mot dessous) ou liste illustrée (une ligne"
                        + " par Mot, 8 par page, Image à gauche et Écritures à droite) ; absent : cartes")
        String modele,
        @Schema(required = true, description = "Nombre de cartes par page : 1, 2, 4, 6 ou 8 ; sans effet sur la liste"
                + " illustrée") Integer cartesParPage,
        @Schema(description = "Mots de la Préparation retirés de la Fiche ; un identifiant inconnu est ignoré")
        List<UUID> motsExclus,
        @Schema(nullable = true, maxLength = 200,
                description = "Titre en tête de la première page et nom du fichier ; vide ou null : aucun titre,"
                        + " fichier fiche.docx")
        String titre,
        @Schema(required = true, type = SchemaType.ARRAY, implementation = EcritureFicheDto.class,
                description = "Écritures, une ligne par Écriture sous chaque Image, dans l'ordre capitales, script,"
                        + " cursive, arial quel que soit l'ordre reçu ; vide : « Sans texte »")
        List<String> ecritures,
        @Schema(required = true, description = "Vrai pour écrire l'article connu du Mot devant sa forme")
        Boolean afficherArticle) {
}
