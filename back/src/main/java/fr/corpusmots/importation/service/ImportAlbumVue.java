package fr.corpusmots.importation.service;

import java.util.UUID;

/** Album d'origine d'une paire d'Import (story 5.3) : son identifiant et son titre, lus dans {@code referentiels}. */
public record ImportAlbumVue(UUID id, String titre) {
}
