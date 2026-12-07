package fr.corpusmots.fiches.service;

import java.util.List;
import java.util.UUID;

/**
 * Réglages d'un Aperçu de Fiche. Exactement une source parmi trois (story 4.6) :
 * <ul>
 * <li>{@code preparationId} : Préparation de l'enseignant courant ;</li>
 * <li>{@code filtres} : Fiche thématique, Images {@code proposable} de la Banque qui répondent aux filtres, tous Albums
 * confondus, {@value Fiches#IMAGES_MAX_SOURCE} au plus dans l'ordre de la Banque ;</li>
 * <li>{@code imageIds} : sélection d'Images de la Banque ({@value Fiches#IMAGES_MAX_SOURCE} au plus), dans l'ordre
 * reçu ; une Image non proposable est écartée sans erreur ; une liste vide ou faite de seuls nuls ne compte pas comme
 * source.</li>
 * </ul>
 * Puis le tri, le Modèle ({@code null} : cartes), le nombre de cartes par page (1, 2, 4, 6 ou 8, validé pour tout
 * Modèle mais sans effet sur la liste illustrée) et les éléments retirés de la Fiche ({@code null} ou vide : aucun ; un
 * identifiant inconnu est ignoré) : Mots de la Préparation, ou Images pour les deux autres sources.
 */
public record ApercuFicheCommande(UUID preparationId, FiltresFiche filtres, List<UUID> imageIds, TriFiche tri,
        ModeleFiche modele, Integer cartesParPage, List<UUID> motsExclus) {

    public ApercuFicheCommande {
        modele = modele == null ? ModeleFiche.CARTES : modele;
    }

    /** Réglages d'une Fiche de Préparation. */
    public ApercuFicheCommande(UUID preparationId, TriFiche tri, ModeleFiche modele, Integer cartesParPage,
            List<UUID> motsExclus) {
        this(preparationId, null, null, tri, modele, cartesParPage, motsExclus);
    }
}
