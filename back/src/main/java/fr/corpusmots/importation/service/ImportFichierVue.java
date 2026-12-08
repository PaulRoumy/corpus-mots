package fr.corpusmots.importation.service;

import java.util.List;
import java.util.UUID;

/**
 * Fichier déposé dans un brouillon d'Import, à son rang de dépôt : {@code extrait}, avec ses paires dans l'ordre du
 * document et le nombre d'images non reprises, ou {@code probleme}, sans paire, avec le code du problème
 * ({@link Imports#CODE_FORMAT_ANCIEN} ou {@link Imports#CODE_FICHIER_ILLISIBLE}).
 */
public record ImportFichierVue(UUID id, String nom, int ordre, String statut, String codeProbleme, int imagesIgnorees,
        List<ImportPaireVue> paires) {

    public static final String EXTRAIT = "extrait";
    public static final String PROBLEME = "probleme";
}
