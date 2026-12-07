package fr.corpusmots.fiches.service;

import java.util.List;

/**
 * Export d'une Fiche :
 * <ul>
 * <li>les réglages de l'Aperçu ({@link ApercuFicheCommande}) ;</li>
 * <li>le titre écrit en tête de la première page ({@code null} ou vide : aucun titre, fichier {@code fiche.docx} ; 200
 * caractères au plus) ;</li>
 * <li>les Écritures, obligatoires (vide : « Sans texte » ; ordre et doublons sans effet) ;</li>
 * <li>l'affichage de l'article, obligatoire ;</li>
 * <li>la consigne de la fiche d'activité ({@code null} ou vide : bandeau vide) : 200 caractères au plus, longueur
 * vérifiée pour tout Modèle, mais seule la fiche d'activité l'écrit.</li>
 * </ul>
 */
public record ExportFicheCommande(ApercuFicheCommande reglages, String titre, List<EcritureFiche> ecritures,
        Boolean afficherArticle, String consigne) {
}
