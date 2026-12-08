package fr.corpusmots.importation.api;

import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** Thème d'une paire d'Import : son identifiant et son nom. */
public record ImportThemeDto(@Schema(required = true) UUID id, @Schema(required = true) String nom) {
}
