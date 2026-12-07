package fr.corpusmots.fiches.persistance;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class FicheRepository implements PanacheRepositoryBase<Fiche, UUID> {

    private static final String PLUS_RECENTES_D_ABORD =
            "select f from Fiche f where f.enseignantId = :enseignant order by f.exporteeLe desc, f.id desc";

    /** Identifiant tiré par la base ({@code uuidv7()}), comme toute clé de l'application (conventions). */
    public UUID nouvelIdentifiant() {
        return (UUID) getEntityManager().createNativeQuery("select uuidv7()").getSingleResult();
    }

    /** Les {@code limite} Fiches les plus récentes de l'enseignant, de la plus récente à la plus ancienne. */
    public List<Fiche> recentes(UUID enseignantId, int limite) {
        return getEntityManager().createQuery(PLUS_RECENTES_D_ABORD, Fiche.class)
                .setParameter("enseignant", enseignantId)
                .setMaxResults(limite)
                .getResultList();
    }

    /**
     * Prend le verrou consultatif de l'historique de l'enseignant ({@code pg_advisory_xact_lock}), rendu à la fin de la
     * transaction : deux exports simultanés du même enseignant s'enregistrent l'un après l'autre, si bien que le second
     * voit la Fiche du premier et la reconnaît comme doublon au lieu de créer une deuxième ligne. Deux enseignants dont
     * les clés se confondent ne font que s'attendre.
     */
    public void verrouillerHistorique(UUID enseignantId) {
        getEntityManager().createNativeQuery("select count(*) from (select pg_advisory_xact_lock("
                + "hashtext('fiches.historique:' || cast(:enseignant as text)))) verrou")
                .setParameter("enseignant", enseignantId)
                .getSingleResult();
    }

    /** Fiche la plus récente de l'enseignant. */
    public Optional<Fiche> derniere(UUID enseignantId) {
        return recentes(enseignantId, 1).stream().findFirst();
    }

    /**
     * Remet à maintenant la date d'export de la Fiche {@code id} et remplace le libellé de sa source par celui de
     * l'export qui la répète.
     */
    public void reexporter(UUID id, String libelle) {
        getEntityManager().createNativeQuery(
                "update fiche set exportee_le = clock_timestamp(), source_libelle = cast(:libelle as text) where id = :id")
                .setParameter("libelle", libelle)
                .setParameter("id", id)
                .executeUpdate();
    }

    /** Marque indisponible la source des Fiches de la Préparation {@code preparationId}, de tous les enseignants. */
    public void marquerPreparationIndisponible(UUID preparationId) {
        update("sourceDisponible = false where preparationId = ?1", preparationId);
    }

    /** Marque indisponible la source des Fiches filtrées sur le Thème {@code themeId}, de tous les enseignants. */
    public void marquerThemeIndisponible(UUID themeId) {
        update("sourceDisponible = false where themeId = ?1", themeId);
    }
}
