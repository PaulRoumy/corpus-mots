package fr.corpusmots.notifications.api;

import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Notifications des {@code @QuarkusTest}, insérées et lues en SQL. Chaque méthode s'exécute dans sa propre
 * transaction.
 */
@ApplicationScoped
public class NotificationsDeTest {

    @Inject
    EntityManager entityManager;

    /** Efface toutes les Notifications. */
    public void effacer() {
        QuarkusTransaction.requiringNew()
                .run(() -> entityManager.createNativeQuery("delete from notification").executeUpdate());
    }

    /** Insère une Notification {@code image_retiree} non lue de cet enseignant, créée à cette date. */
    public UUID notification(UUID enseignant, String motForme, String sensLibelle, OffsetDateTime creeLe) {
        return QuarkusTransaction.requiringNew().call(() -> (UUID) entityManager.createNativeQuery(
                "insert into notification (enseignant_id, type, image_id, mot_forme, sens_libelle, cree_le)"
                        + " values (:enseignant, 'image_retiree', uuidv7(), :forme, :libelle, :creeLe) returning id")
                .setParameter("enseignant", enseignant)
                .setParameter("forme", motForme)
                .setParameter("libelle", sensLibelle)
                .setParameter("creeLe", creeLe)
                .getSingleResult());
    }

    /** Date de lecture de cette Notification, {@code null} si elle n'est pas lue. */
    public OffsetDateTime lueLe(UUID id) {
        return QuarkusTransaction.requiringNew().call(() -> entityManager.createQuery(
                "select n.lueLe from Notification n where n.id = :id", OffsetDateTime.class)
                .setParameter("id", id)
                .getSingleResult());
    }

    /**
     * Notifications de cet enseignant, de la plus ancienne à la plus récente, une ligne par Notification :
     * {@code type|imageId|motForme|sensLibelle|lue}, où {@code lue} vaut {@code true} ou {@code false}.
     */
    public List<String> de(UUID enseignant) {
        return QuarkusTransaction.requiringNew().call(() -> entityManager.createQuery(
                "select n.type, n.imageId, n.motForme, n.sensLibelle, n.lueLe from Notification n"
                        + " where n.enseignantId = :enseignant order by n.creeLe, n.id", Object[].class)
                .setParameter("enseignant", enseignant)
                .getResultList().stream()
                .map(ligne -> ligne[0] + "|" + ligne[1] + "|" + ligne[2] + "|" + ligne[3] + "|" + (ligne[4] != null))
                .toList());
    }

    /** Nombre total de Notifications. */
    public long nombre() {
        return QuarkusTransaction.requiringNew().call(() -> ((Number) entityManager.createNativeQuery(
                "select count(*) from notification").getSingleResult()).longValue());
    }
}
