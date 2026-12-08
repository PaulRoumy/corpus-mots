package fr.corpusmots.importation.api;

import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** Album d'origine d'une paire d'Import : son identifiant et son titre. */
public record ImportAlbumDto(@Schema(required = true) UUID id, @Schema(required = true) String titre) {
}
