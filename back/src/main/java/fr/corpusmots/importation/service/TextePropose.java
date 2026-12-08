package fr.corpusmots.importation.service;

import java.util.regex.Pattern;

/** Texte brut proposé pour le Mot d'une paire : espaces réduites, rogné, {@value #LONGUEUR_MAX} caractères au plus. */
final class TextePropose {

    static final int LONGUEUR_MAX = 200;

    /** Caractères de format invisibles (trait d'union conditionnel, LRM/RLM, U+200B, U+FEFF…), retirés. */
    private static final Pattern FORMAT = Pattern.compile("\\p{Cf}+");

    /** Blancs, espaces insécables comprises, réduits à une espace. */
    private static final Pattern BLANCS = Pattern.compile("[\\s\\p{Z}]+");

    private TextePropose() {
    }

    /** Texte nettoyé ; vide pour {@code null}. */
    static String nettoyer(String texte) {
        if (texte == null) {
            return "";
        }
        String propre = BLANCS.matcher(FORMAT.matcher(texte).replaceAll("")).replaceAll(" ").strip();
        return tronquer(propre, LONGUEUR_MAX).strip();
    }

    /** Les {@code longueur} premiers caractères de {@code texte}, sans couper un caractère hors du plan de base. */
    static String tronquer(String texte, int longueur) {
        if (texte.length() <= longueur) {
            return texte;
        }
        int fin = Character.isHighSurrogate(texte.charAt(longueur - 1)) ? longueur - 1 : longueur;
        return texte.substring(0, fin);
    }
}
