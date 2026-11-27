package fr.corpusmots.notifications.service;

import fr.corpusmots.commun.api.ErreurMetier;
import fr.corpusmots.notifications.persistance.Notification;
import fr.corpusmots.notifications.persistance.NotificationRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Notifications des enseignants (FR-33), uniquement dans l'application : créées par {@code vocabulaire.service} dans la
 * transaction de la transition d'Image (AD-3, AD-17), lues et marquées lues par leur seul destinataire.
 * L'enseignant ne les supprime pas ; leur purge avec le compte viendra avec la suppression de compte (AD-18).
 */
@ApplicationScoped
public class Notifications {

    /** Nombre de Notifications lues à la fois, et nombre maximal d'identifiants marqués lus par requête. */
    public static final int LIMITE = 50;

    static final String CODE_REQUETE_INVALIDE = "requete.invalide";

    @Inject
    NotificationRepository notifications;

    /**
     * Crée une Notification non lue par destinataire distinct, avec l'instantané de la commande. Rejoint la
     * transaction de l'appelant (AD-17).
     */
    @Transactional
    public void notifier(NotificationCommande commande) {
        Objects.requireNonNull(commande, "commande");
        Objects.requireNonNull(commande.type(), "type");
        Objects.requireNonNull(commande.imageId(), "imageId");
        for (UUID destinataire : new LinkedHashSet<>(commande.destinataires())) {
            notifications.persist(Notification.nouvelle(notifications.nouvelIdentifiant(), destinataire,
                    commande.type().valeur(), commande.imageId(), commande.motForme(), commande.sensLibelle()));
        }
        notifications.flush();
    }

    /** Les {@value #LIMITE} Notifications les plus récentes de l'enseignant, de la plus récente à la plus ancienne. */
    @Transactional
    public List<NotificationVue> lister(UUID enseignantId) {
        return notifications.recentes(enseignantId, LIMITE).stream()
                .map(notification -> new NotificationVue(notification.id(),
                        TypeNotification.de(notification.type()), notification.imageId(), notification.motForme(),
                        notification.sensLibelle(), notification.creeLe(), notification.lueLe()))
                .toList();
    }

    /**
     * Marque lues celles de ces Notifications qui appartiennent à l'enseignant et ne le sont pas encore ; les autres
     * identifiants sont ignorés, et une Notification déjà lue garde sa date.
     *
     * @throws ErreurMetier {@code 400 requete.invalide} si la liste est absente, dépasse {@value #LIMITE}
     *         identifiants ou contient un identifiant nul
     */
    @Transactional
    public void marquerLues(UUID enseignantId, Collection<UUID> ids) {
        if (ids == null || ids.size() > LIMITE || ids.stream().anyMatch(Objects::isNull)) {
            throw new ErreurMetier(400, CODE_REQUETE_INVALIDE,
                    "La liste des identifiants est obligatoire, sans identifiant nul, et en compte au plus " + LIMITE);
        }
        notifications.marquerLues(enseignantId, Set.copyOf(ids));
    }
}
