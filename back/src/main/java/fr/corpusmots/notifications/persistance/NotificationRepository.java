package fr.corpusmots.notifications.persistance;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class NotificationRepository implements PanacheRepositoryBase<Notification, UUID> {

    /** Identifiant tiré par la base ({@code uuidv7()}), comme toute clé de l'application (conventions). */
    public UUID nouvelIdentifiant() {
        return (UUID) getEntityManager().createNativeQuery("select uuidv7()").getSingleResult();
    }

    /** Les {@code limite} Notifications les plus récentes de l'enseignant, de la plus récente à la plus ancienne. */
    public List<Notification> recentes(UUID enseignantId, int limite) {
        return getEntityManager().createQuery(
                "select n from Notification n where n.enseignantId = :enseignant order by n.creeLe desc, n.id desc",
                Notification.class)
                .setParameter("enseignant", enseignantId)
                .setMaxResults(limite)
                .getResultList();
    }

    /**
     * Pose {@code lue_le} sur celles de ces Notifications qui appartiennent à l'enseignant et ne sont pas encore lues ;
     * les autres ne changent pas.
     */
    public void marquerLues(UUID enseignantId, Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return;
        }
        getEntityManager().createNativeQuery(
                "update notification set lue_le = now() where enseignant_id = :enseignant and id in (:ids)"
                        + " and lue_le is null")
                .setParameter("enseignant", enseignantId)
                .setParameter("ids", ids)
                .executeUpdate();
    }
}
