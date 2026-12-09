package fr.corpusmots.importation.persistance;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class ImportBrouillonRepository implements PanacheRepositoryBase<ImportBrouillon, UUID> {

    /** Identifiant tiré par la base ({@code uuidv7()}), comme toute clé de l'application (conventions). */
    public UUID nouvelIdentifiant() {
        return (UUID) getEntityManager().createNativeQuery("select uuidv7()").getSingleResult();
    }

    /** Brouillon {@code id} de l'enseignant {@code proprietaireId} ; vide pour celui d'un collègue. */
    public Optional<ImportBrouillon> duProprietaire(UUID id, UUID proprietaireId) {
        return find("id = ?1 and proprietaireId = ?2", id, proprietaireId).firstResultOptional();
    }

    /**
     * Même lecture que {@link #duProprietaire}, avec le verrou de la ligne jusqu'à la fin de la transaction : deux dépôts
     * simultanés dans le même brouillon s'écrivent l'un après l'autre (rang de dépôt, images répétées).
     */
    public Optional<ImportBrouillon> verrouille(UUID id, UUID proprietaireId) {
        return find("id = ?1 and proprietaireId = ?2", id, proprietaireId).withLock(LockModeType.PESSIMISTIC_WRITE)
                .firstResultOptional();
    }

    /**
     * Supprime les brouillons {@code valide} ou {@code abandonne} clos depuis plus de {@code jours} jours, avec leurs
     * fichiers et paires (cascade en base) ; aucune Image n'est touchée.
     *
     * @return le nombre de brouillons supprimés
     */
    public int purgerClos(int jours) {
        return getEntityManager().createNativeQuery("delete from import_brouillon where etat in ('valide', 'abandonne')"
                + " and clos_le < now() - make_interval(days => :jours)")
                .setParameter("jours", jours)
                .executeUpdate();
    }

    /**
     * Passe le brouillon en cours {@code id} à {@code valide}, clos à {@code now()} de PostgreSQL, l'horloge de la purge
     * ({@link #purgerClos}).
     */
    public void valider(UUID id) {
        getEntityManager().createNativeQuery("update import_brouillon set etat = 'valide', clos_le = now()"
                + " where id = :id and etat = 'en_cours'")
                .setParameter("id", id)
                .executeUpdate();
    }

    /** Remet à maintenant la date de dernière modification du brouillon {@code id}. */
    public void toucher(UUID id) {
        getEntityManager().createNativeQuery("update import_brouillon set modifie_le = now() where id = :id")
                .setParameter("id", id)
                .executeUpdate();
    }
}
