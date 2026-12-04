package fr.corpusmots.fiches.service;

import java.util.List;
import java.util.UUID;

/**
 * Réglages d'un Aperçu de Fiche : Préparation source de l'enseignant courant, tri, Modèle ({@code null} : cartes),
 * nombre de cartes par page (1, 2, 4, 6 ou 8, validé pour tout Modèle mais sans effet sur la liste illustrée) et Mots
 * de Préparation retirés de la Fiche ({@code null} ou vide : aucun ; un identifiant inconnu est ignoré).
 */
public record ApercuFicheCommande(UUID preparationId, TriFiche tri, ModeleFiche modele, Integer cartesParPage,
        List<UUID> motsExclus) {

    public ApercuFicheCommande {
        modele = modele == null ? ModeleFiche.CARTES : modele;
    }
}
