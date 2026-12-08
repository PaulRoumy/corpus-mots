package fr.corpusmots.importation.service;

/** Octets d'une paire d'Import, en miniature ou à sa taille réduite, et leur format ({@code image/jpeg|png}). */
public record FichierPaireImportVue(byte[] octets, String typeMime) {
}
