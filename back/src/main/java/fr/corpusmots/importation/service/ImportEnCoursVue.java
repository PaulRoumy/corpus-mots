package fr.corpusmots.importation.service;

import java.util.List;
import java.util.UUID;

/**
 * Brouillon d'Import en cours de l'enseignant (story 5.5), pour la carte « Import en cours » de l'accueil : les noms de
 * ses fichiers dans l'ordre de dépôt et le nombre de paires à vérifier (ni écartées ni validées).
 */
public record ImportEnCoursVue(UUID id, List<String> fichiers, long pairesAVerifier) {
}
