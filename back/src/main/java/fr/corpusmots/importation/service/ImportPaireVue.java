package fr.corpusmots.importation.service;

import java.util.UUID;

/**
 * Paire image + mot d'un fichier d'Import, sans ses octets : le Mot proposé (vide si aucun texte n'était voisin de
 * l'image), son rang dans le document et les dimensions de l'image réduite.
 */
public record ImportPaireVue(UUID id, String motPropose, int ordre, int largeur, int hauteur) {
}
