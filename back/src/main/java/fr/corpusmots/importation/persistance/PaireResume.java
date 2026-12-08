package fr.corpusmots.importation.persistance;

import java.util.UUID;

/** Paire d'un fichier d'Import sans ses octets, pour les listes. */
public record PaireResume(UUID id, UUID fichierId, int ordre, String motPropose, int largeur, int hauteur) {
}
