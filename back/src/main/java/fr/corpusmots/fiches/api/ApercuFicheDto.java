package fr.corpusmots.fiches.api;

import java.util.List;
import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** Réglages d'un Aperçu de Fiche (cartes ou liste illustrée), depuis une Préparation de l'enseignant connecté. */
public record ApercuFicheDto(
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
        List<UUID> motsExclus) {
}
