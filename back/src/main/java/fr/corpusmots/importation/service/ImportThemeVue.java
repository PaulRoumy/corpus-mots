package fr.corpusmots.importation.service;

import java.util.UUID;

/** Thème d'une paire d'Import (story 5.3) : son identifiant et son nom, lus dans {@code referentiels}. */
public record ImportThemeVue(UUID id, String nom) {
}
