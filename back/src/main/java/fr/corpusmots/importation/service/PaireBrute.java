package fr.corpusmots.importation.service;

/**
 * Image extraite d'un document, telle quelle ({@code octets} d'origine, vides si l'image est liée et non incluse), et
 * texte brut proposé pour son Mot, déjà nettoyé par {@link TextePropose} (vide s'il n'y en a pas).
 */
record PaireBrute(byte[] octets, String texte) {
}
