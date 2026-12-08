package fr.corpusmots.importation.service;

import java.util.List;
import java.util.UUID;

/** Brouillon d'Import : son état ({@value #EN_COURS}, {@value #VALIDE} ou {@value #ABANDONNE}) et ses fichiers, dans l'ordre de dépôt. */
public record ImportBrouillonVue(UUID id, String etat, List<ImportFichierVue> fichiers) {

    public static final String EN_COURS = "en_cours";
    public static final String VALIDE = "valide";
    public static final String ABANDONNE = "abandonne";
}
