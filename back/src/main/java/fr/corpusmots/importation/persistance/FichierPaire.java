package fr.corpusmots.importation.persistance;

/** Octets d'une paire d'Import à une taille (image ou miniature) et leur format. */
public record FichierPaire(byte[] octets, String typeMime) {
}
