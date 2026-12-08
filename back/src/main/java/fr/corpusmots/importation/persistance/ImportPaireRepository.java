package fr.corpusmots.importation.persistance;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@ApplicationScoped
public class ImportPaireRepository implements PanacheRepositoryBase<ImportPaire, UUID> {

    /** Identifiant tiré par la base ({@code uuidv7()}), comme toute clé de l'application (conventions). */
    public UUID nouvelIdentifiant() {
        return (UUID) getEntityManager().createNativeQuery("select uuidv7()").getSingleResult();
    }

    /** Paires des fichiers {@code fichierIds}, sans leurs octets, par fichier puis dans l'ordre du document. */
    public List<PaireResume> resumes(Collection<UUID> fichierIds) {
        if (fichierIds.isEmpty()) {
            return List.of();
        }
        return getEntityManager().createQuery("select new " + PaireResume.class.getName()
                + "(p.id, p.fichierId, p.ordre, p.motPropose, p.largeur, p.hauteur) from ImportPaire p"
                + " where p.fichierId in :fichiers order by p.fichierId, p.ordre", PaireResume.class)
                .setParameter("fichiers", fichierIds)
                .getResultList();
    }

    /** Empreintes des images déjà gardées dans le brouillon. */
    public Set<String> empreintes(UUID brouillonId) {
        return new HashSet<>(getEntityManager().createQuery("select p.empreinte from ImportPaire p, ImportFichier f"
                + " where f.id = p.fichierId and f.brouillonId = :brouillon", String.class)
                .setParameter("brouillon", brouillonId)
                .getResultList());
    }

    /**
     * Octets de la paire {@code paireId} du brouillon {@code brouillonId} de l'enseignant {@code proprietaireId}, en
     * miniature ou à sa taille réduite ; vide si cette paire n'est pas dans un brouillon de cet enseignant.
     */
    public Optional<FichierPaire> fichier(UUID brouillonId, UUID paireId, UUID proprietaireId, boolean miniature) {
        return getEntityManager().createQuery("select new " + FichierPaire.class.getName() + "("
                + (miniature ? "p.miniature" : "p.octets") + ", p.typeMime)"
                + " from ImportPaire p, ImportFichier f, ImportBrouillon b"
                + " where p.id = :paire and f.id = p.fichierId and b.id = f.brouillonId and b.id = :brouillon"
                + " and b.proprietaireId = :proprietaire", FichierPaire.class)
                .setParameter("paire", paireId)
                .setParameter("brouillon", brouillonId)
                .setParameter("proprietaire", proprietaireId)
                .getResultStream()
                .findFirst();
    }
}
