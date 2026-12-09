package fr.corpusmots.importation.persistance;

/** Image réduite d'une paire d'Import, lue pour sa validation : octets, miniature, format et dimensions. */
public record ImagePaire(byte[] octets, byte[] miniature, String typeMime, int largeur, int hauteur) {
}
