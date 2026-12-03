package fr.corpusmots.fiches.service;

import java.util.List;
import java.util.UUID;

/**
 * Export d'une Fiche de cartes : les réglages de l'Aperçu ({@link ApercuFicheCommande}), le titre écrit en tête de la
 * première page ({@code null} ou vide : aucun titre, fichier {@code fiche.docx} ; 200 caractères au plus), les
 * Écritures (vide : « Sans texte » ; ordre et doublons sans effet) et l'affichage de l'article, tous deux
 * obligatoires.
 */
public record ExportFicheCommande(ApercuFicheCommande reglages, String titre, List<EcritureFiche> ecritures,
        Boolean afficherArticle) {
}
