package fr.corpusmots.notifications.service;

import java.util.Collection;
import java.util.UUID;

/**
 * Notifications à créer, une par destinataire, avec l'instantané de l'Image concernée : forme du Mot et libellé de son
 * Sens à cet instant (AD-16).
 */
public record NotificationCommande(TypeNotification type, UUID imageId, String motForme, String sensLibelle,
        Collection<UUID> destinataires) {
}
