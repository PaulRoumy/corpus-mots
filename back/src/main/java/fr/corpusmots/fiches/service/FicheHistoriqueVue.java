package fr.corpusmots.fiches.service;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Fiche de l'historique de l'enseignant courant (story 4.7, FR-29) : les réglages de son dernier export identique
 * (titre, Modèle, Écritures ordonnées, article, tri, cartes par page, consigne), sa source, si cette source existe
 * encore, et la date de ce dernier export. Ni le fichier, ni le format, ni les Mots retirés (AD-12).
 */
public record FicheHistoriqueVue(UUID id, String titre, ModeleFiche modele, List<EcritureFiche> ecritures,
        boolean afficherArticle, TriFiche tri, int cartesParPage, String consigne, SourceFicheVue source,
        boolean sourceDisponible, OffsetDateTime exporteeLe) {
}
