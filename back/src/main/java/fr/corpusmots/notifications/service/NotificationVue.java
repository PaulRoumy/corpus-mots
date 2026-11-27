package fr.corpusmots.notifications.service;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Notification d'un enseignant, lue par lui seul (AD-16) ; {@code lueLe} est nul si elle n'est pas encore lue. */
public record NotificationVue(UUID id, TypeNotification type, UUID imageId, String motForme, String sensLibelle,
        OffsetDateTime creeLe, OffsetDateTime lueLe) {
}
