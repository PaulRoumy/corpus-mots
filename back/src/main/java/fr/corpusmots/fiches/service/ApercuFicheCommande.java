package fr.corpusmots.fiches.service;

import java.util.List;
import java.util.UUID;

/**
 * Réglages d'un Aperçu de Fiche de cartes : Préparation source de l'enseignant courant, tri, nombre de cartes par page
 * (1, 2, 4, 6 ou 8) et Mots de Préparation retirés de la Fiche ({@code null} ou vide : aucun ; un identifiant inconnu
 * est ignoré).
 */
public record ApercuFicheCommande(UUID preparationId, TriFiche tri, Integer cartesParPage, List<UUID> motsExclus) {
}
