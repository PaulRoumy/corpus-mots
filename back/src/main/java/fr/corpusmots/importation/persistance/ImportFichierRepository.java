package fr.corpusmots.importation.persistance;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class ImportFichierRepository implements PanacheRepositoryBase<ImportFichier, UUID> {

    /** Identifiant tiré par la base ({@code uuidv7()}), comme toute clé de l'application (conventions). */
    public UUID nouvelIdentifiant() {
        return (UUID) getEntityManager().createNativeQuery("select uuidv7()").getSingleResult();
    }

    /** Fichiers du brouillon, dans l'ordre de dépôt. */
    public List<ImportFichier> duBrouillon(UUID brouillonId) {
        return list("brouillonId = ?1 order by ordre", brouillonId);
    }

    /** Rang de dépôt du prochain fichier du brouillon : 1 pour le premier. */
    public int prochainOrdre(UUID brouillonId) {
        Integer dernier = getEntityManager()
                .createQuery("select max(f.ordre) from ImportFichier f where f.brouillonId = :brouillon", Integer.class)
                .setParameter("brouillon", brouillonId)
                .getSingleResult();
        return dernier == null ? 1 : dernier + 1;
    }
}
