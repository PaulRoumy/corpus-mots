package fr.corpusmots.importation.api;

import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** Module d'une paire d'Import, de n'importe quel Album : son identifiant et son nom. */
public record ImportModuleDto(@Schema(required = true) UUID id, @Schema(required = true) String nom) {
}
