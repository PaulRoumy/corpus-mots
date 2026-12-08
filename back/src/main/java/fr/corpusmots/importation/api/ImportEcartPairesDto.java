package fr.corpusmots.importation.api;

import java.util.List;
import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** Paires d'un brouillon d'Import à écarter ou à rétablir en une fois. */
public record ImportEcartPairesDto(
        @Schema(required = true, minItems = 1,
                description = "Paires du brouillon, 1000 distinctes au plus ; un doublon compte une fois")
        List<UUID> paireIds,
        @Schema(required = true, description = "Vrai pour écarter les paires, faux pour les rétablir") Boolean ecartee) {
}
