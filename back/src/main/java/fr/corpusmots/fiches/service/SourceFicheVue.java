package fr.corpusmots.fiches.service;

import java.util.List;
import java.util.UUID;

/**
 * Source d'une Fiche de l'historique (story 4.7), de quoi la rouvrir : son type, puis la Préparation, les filtres ou les
 * Images de la sélection (dans l'ordre de la sélection) selon ce type, les autres étant nuls ; et son libellé pris à
 * l'export : nom de la Préparation (titre de son Album si elle n'a pas de nom), nom du Thème filtré, sinon nul.
 */
public record SourceFicheVue(TypeSourceFiche type, UUID preparationId, FiltresFiche filtres, List<UUID> imageIds,
        String libelle) {
}
