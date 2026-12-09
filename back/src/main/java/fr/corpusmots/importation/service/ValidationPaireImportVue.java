package fr.corpusmots.importation.service;

import java.util.UUID;

/**
 * Validation d'une paire d'Import (story 5.4) : l'Image créée dans Mes mots ({@code imageId}), son Mot et son Sens,
 * {@code motExistant} (le Mot existait déjà au moment de la validation), le sort de l'Image dans la Préparation choisie
 * ({@value #LIEE}, {@value #NON_LIEE} ou {@value #AUCUNE} sans Préparation) et {@code brouillonValide} (le brouillon est
 * {@code valide} : plus aucune paire à valider). Au rejeu d'une paire déjà validée, {@code motId} et {@code sensId}
 * sont {@code null} si l'Image a été supprimée depuis.
 */
public record ValidationPaireImportVue(UUID imageId, UUID motId, UUID sensId, boolean motExistant, String preparation,
        boolean brouillonValide) {

    public static final String LIEE = "liee";
    public static final String NON_LIEE = "non_liee";
    public static final String AUCUNE = "aucune";
}
