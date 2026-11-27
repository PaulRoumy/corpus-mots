package fr.corpusmots.notifications.api;

import java.util.List;
import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** Notifications affichées à l'enseignant connecté, à marquer lues : au plus 50 identifiants. */
public record NotificationsLuesDto(
        @Schema(required = true, maxItems = 50,
                description = "Notifications affichées ; celles d'un autre enseignant ou déjà lues sont ignorées")
        List<UUID> ids) {
}
