package fr.corpusmots.importation.service;

import java.util.UUID;

/**
 * Module d'une paire d'Import (story 5.3), de n'importe quel Album : son identifiant et son nom, lus dans
 * {@code referentiels}.
 */
public record ImportModuleVue(UUID id, String nom) {
}
