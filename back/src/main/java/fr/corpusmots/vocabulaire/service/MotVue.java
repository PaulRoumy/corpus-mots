package fr.corpusmots.vocabulaire.service;

import java.util.UUID;

/**
 * Mot du Lexique : {@code forme} est la première forme saisie dans l'école, normalisée par {@link Lexique#normaliser} ;
 * {@code article} est l'article initial retiré d'une saisie ({@code le}, {@code l'}…), {@code null} s'il n'est pas
 * connu.
 */
public record MotVue(UUID id, String forme, String article) {
}
