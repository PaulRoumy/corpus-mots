package fr.corpusmots.fiches.api;

import java.util.List;
import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * Export d'une Fiche (cartes, liste illustrée, fiche d'activité ou planche de catégorisation) : les réglages de
 * l'Aperçu, le titre, les Écritures, l'affichage de l'article et la consigne de la fiche d'activité. Source : une
 * Préparation, des filtres de Banque (Fiche thématique) ou une sélection d'Images. Le fichier n'est jamais
 * stocké ; la source et les réglages d'un export réussi entrent dans l'historique (story 4.7).
 */
public record ExportFicheDto(
        @Schema(nullable = true, description = "Préparation source ; exactement une source parmi preparationId,"
                + " filtres et imageIds") UUID preparationId,
        @Schema(nullable = true, description = "Fiche thématique : Images proposables de la Banque qui répondent aux"
                + " filtres, tous Albums confondus, une carte par Image. Au plus 100 : les premières dans l'ordre de la"
                + " Banque (forme du Mot, puis Sens, puis la plus récente), quel que soit le tri ; une liste tronquée"
                + " perd donc la fin de l'alphabet")
        FiltresFicheDto filtres,
        @Schema(nullable = true, maxItems = 100, description = "Sélection d'Images de la Banque, une carte par Image"
                + " dans l'ordre reçu ; 100 identifiants distincts au plus. Une Image qui n'est pas ou plus proposable"
                + " est écartée sans erreur ; vide ou faite de seuls null, la sélection ne compte pas comme source")
        List<UUID> imageIds,
        @Schema(required = true, enumeration = { "saisie", "alphabetique", "categorie" },
                description = "Ordre de saisie, ordre alphabétique, ou catégorie grammaticale puis ordre alphabétique")
        String tri,
        @Schema(enumeration = { "cartes", "liste", "activite", "planche" }, defaultValue = "cartes",
                description = "Modèle : cartes (une Image grande par carte, le Mot dessous), liste illustrée (une ligne"
                        + " par Mot, 8 par page, Image à gauche et Écritures à droite) ou fiche d'activité (sur"
                        + " chaque page, un bandeau encadré qui porte la consigne, puis les cartes en grille) ou"
                        + " planche de catégorisation (une rangée par Mot, 4 par page : le Mot dans les Écritures, puis"
                        + " 4 Images au plus, la liée puis d'autres Images proposables du Sens retenu, sans texte sous"
                        + " les Images) ; absent : cartes")
        String modele,
        @Schema(required = true, description = "Nombre de cartes par page : 1, 2, 4, 6 ou 8 ; sans effet sur la liste"
                + " illustrée et la planche de catégorisation") Integer cartesParPage,
        @Schema(description = "Éléments retirés de la Fiche : Mots de la Préparation, ou identifiants d'Images pour"
                + " une Fiche thématique ou une sélection (pour une rangée de planche, tous ceux de la rangée) ; un"
                + " identifiant inconnu est ignoré")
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
        Boolean afficherArticle,
        @Schema(nullable = true, maxLength = 200,
                description = "Consigne écrite dans le bandeau encadré en tête de chaque page de la fiche d'activité,"
                        + " caractères de contrôle, de format et sauts de ligne remplacés par des espaces, espaces"
                        + " consécutives réduites ; vide ou null : bandeau vide. 200 caractères au plus, vérifié pour"
                        + " tout Modèle ; les autres Modèles ne l'écrivent pas")
        String consigne) {
}
