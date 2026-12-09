package fr.corpusmots.importation.persistance;

import fr.corpusmots.commun.service.Section;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@ApplicationScoped
public class ImportPaireRepository implements PanacheRepositoryBase<ImportPaire, UUID> {

    /** Arguments du constructeur de {@link PaireResume}, sur l'alias {@code p}. */
    private static final String RESUME = "(p.id, p.fichierId, p.ordre, p.motPropose, p.largeur, p.hauteur, p.ecartee,"
            + " p.typeImage, p.sensId, p.nouveauSensLibelle, p.nouveauSensCategorie, p.albumId, p.moduleId, p.source,"
            + " p.licence, p.imageId)";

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
                + RESUME + " from ImportPaire p"
                + " where p.fichierId in :fichiers order by p.fichierId, p.ordre", PaireResume.class)
                .setParameter("fichiers", fichierIds)
                .getResultList();
    }

    /**
     * Paire {@code paireId}, sans ses octets, si elle appartient au brouillon {@code brouillonId} ; l'appelant a vérifié
     * que ce brouillon est celui de l'enseignant courant.
     */
    public Optional<PaireResume> resumeDuBrouillon(UUID brouillonId, UUID paireId) {
        return getEntityManager().createQuery("select new " + PaireResume.class.getName() + RESUME
                + " from ImportPaire p, ImportFichier f where p.id = :paire and f.id = p.fichierId"
                + " and f.brouillonId = :brouillon", PaireResume.class)
                .setParameter("paire", paireId)
                .setParameter("brouillon", brouillonId)
                .getResultStream()
                .findFirst();
    }

    /**
     * Paires {@code paireIds} du brouillon {@code brouillonId}, sans leurs octets, dans l'ordre de dépôt des fichiers
     * puis du document ; une paire d'un autre brouillon est absente du résultat. L'appelant a vérifié que ce brouillon
     * est celui de l'enseignant courant.
     */
    public List<PaireResume> resumesDuBrouillon(UUID brouillonId, Collection<UUID> paireIds) {
        if (paireIds.isEmpty()) {
            return List.of();
        }
        return getEntityManager().createQuery("select new " + PaireResume.class.getName() + RESUME
                + " from ImportPaire p, ImportFichier f where p.id in :paires and f.id = p.fichierId"
                + " and f.brouillonId = :brouillon order by f.ordre, p.ordre", PaireResume.class)
                .setParameter("paires", paireIds)
                .setParameter("brouillon", brouillonId)
                .getResultList();
    }

    /** Nombre des paires {@code paireIds} qui appartiennent au brouillon {@code brouillonId}. */
    public long nombreDuBrouillon(UUID brouillonId, Collection<UUID> paireIds) {
        if (paireIds.isEmpty()) {
            return 0;
        }
        return getEntityManager().createQuery("select count(p) from ImportPaire p, ImportFichier f"
                + " where p.id in :paires and f.id = p.fichierId and f.brouillonId = :brouillon", Long.class)
                .setParameter("paires", paireIds)
                .setParameter("brouillon", brouillonId)
                .getSingleResult();
    }

    /** Sections des paires {@code paireIds}, par paire ; une paire sans Section est absente du résultat. */
    public Map<UUID, Set<Section>> sections(Collection<UUID> paireIds) {
        Map<UUID, Set<Section>> parPaire = new HashMap<>();
        if (paireIds.isEmpty()) {
            return parPaire;
        }
        List<?> lignes = getEntityManager().createNativeQuery("select paire_id, section from import_paire_section"
                + " where paire_id in (:paires)")
                .setParameter("paires", paireIds)
                .getResultList();
        for (Object ligne : lignes) {
            Object[] colonnes = (Object[]) ligne;
            Section section = Section.deValeur((String) colonnes[1])
                    .orElseThrow(() -> new IllegalStateException("Section inconnue : " + colonnes[1]));
            parPaire.computeIfAbsent((UUID) colonnes[0], paire -> EnumSet.noneOf(Section.class)).add(section);
        }
        return parPaire;
    }

    /** Thèmes des paires {@code paireIds}, par paire ; une paire sans Thème est absente du résultat. */
    public Map<UUID, Set<UUID>> themes(Collection<UUID> paireIds) {
        Map<UUID, Set<UUID>> parPaire = new HashMap<>();
        if (paireIds.isEmpty()) {
            return parPaire;
        }
        List<?> lignes = getEntityManager().createNativeQuery("select paire_id, theme_id from import_paire_theme"
                + " where paire_id in (:paires)")
                .setParameter("paires", paireIds)
                .getResultList();
        for (Object ligne : lignes) {
            Object[] colonnes = (Object[]) ligne;
            parPaire.computeIfAbsent((UUID) colonnes[0], paire -> new HashSet<>()).add((UUID) colonnes[1]);
        }
        return parPaire;
    }

    /**
     * Applique aux paires {@code paireIds} les valeurs de classement de {@code champs} (nom d'attribut de
     * {@link ImportPaire} → valeur, {@code null} pour effacer), en une requête et sans charger leurs octets ; les
     * attributs absents de {@code champs} ne changent pas.
     */
    public void classer(Collection<UUID> paireIds, Map<String, Object> champs) {
        if (paireIds.isEmpty() || champs.isEmpty()) {
            return;
        }
        StringBuilder requete = new StringBuilder("update ImportPaire p set ");
        int rang = 0;
        for (String champ : champs.keySet()) {
            requete.append(rang++ == 0 ? "" : ", ").append("p.").append(champ).append(" = :").append(champ);
        }
        var update = getEntityManager().createQuery(requete.append(" where p.id in :paires").toString())
                .setParameter("paires", paireIds);
        champs.forEach(update::setParameter);
        update.executeUpdate();
    }

    /** Ajoute la Section {@code section} aux paires {@code paireIds}, sans effet sur celles qui l'ont déjà. */
    public void ajouterSection(Collection<UUID> paireIds, Section section) {
        getEntityManager().createNativeQuery("insert into import_paire_section (paire_id, section) select p.id,"
                + " :section from import_paire p where p.id in (:paires) on conflict do nothing")
                .setParameter("section", section.valeur())
                .setParameter("paires", paireIds)
                .executeUpdate();
    }

    /** Retire les Sections {@code sections} des paires {@code paireIds}, là où elles sont. */
    public void retirerSections(Collection<UUID> paireIds, Collection<Section> sections) {
        getEntityManager().createNativeQuery("delete from import_paire_section where paire_id in (:paires)"
                + " and section in (:sections)")
                .setParameter("paires", paireIds)
                .setParameter("sections", sections.stream().map(Section::valeur).toList())
                .executeUpdate();
    }

    /** Ajoute le Thème {@code themeId} aux paires {@code paireIds}, sans effet sur celles qui l'ont déjà. */
    public void ajouterTheme(Collection<UUID> paireIds, UUID themeId) {
        getEntityManager().createNativeQuery("insert into import_paire_theme (paire_id, theme_id) select p.id,"
                + " :theme from import_paire p where p.id in (:paires) on conflict do nothing")
                .setParameter("theme", themeId)
                .setParameter("paires", paireIds)
                .executeUpdate();
    }

    /** Retire les Thèmes {@code themeIds} des paires {@code paireIds}, là où ils sont. */
    public void retirerThemes(Collection<UUID> paireIds, Collection<UUID> themeIds) {
        getEntityManager().createNativeQuery("delete from import_paire_theme where paire_id in (:paires)"
                + " and theme_id in (:themes)")
                .setParameter("paires", paireIds)
                .setParameter("themes", themeIds)
                .executeUpdate();
    }

    /** Écarte les paires {@code paireIds}, ou les rétablit. */
    public void ecarter(Collection<UUID> paireIds, boolean ecartee) {
        getEntityManager().createQuery("update ImportPaire p set p.ecartee = :ecartee where p.id in :paires")
                .setParameter("ecartee", ecartee)
                .setParameter("paires", paireIds)
                .executeUpdate();
    }

    /** Remplace le Mot proposé de la paire {@code paireId} et efface son Sens choisi, sans charger ses octets. */
    public void corriger(UUID paireId, String motPropose) {
        getEntityManager().createQuery("update ImportPaire p set p.motPropose = :mot, p.sensId = null,"
                + " p.nouveauSensLibelle = null, p.nouveauSensCategorie = null where p.id = :paire")
                .setParameter("mot", motPropose)
                .setParameter("paire", paireId)
                .executeUpdate();
    }

    /**
     * Remplace le Sens choisi de la paire {@code paireId} : un Sens existant ({@code sensId}), ou un nouveau Sens
     * ({@code libelle} et {@code categorie}), l'autre restant nul.
     */
    public void choisirSens(UUID paireId, UUID sensId, String libelle, String categorie) {
        getEntityManager().createQuery("update ImportPaire p set p.sensId = :sens, p.nouveauSensLibelle = :libelle,"
                + " p.nouveauSensCategorie = :categorie where p.id = :paire")
                .setParameter("sens", sensId)
                .setParameter("libelle", libelle)
                .setParameter("categorie", categorie)
                .setParameter("paire", paireId)
                .executeUpdate();
    }

    /** Écarte la paire {@code paireId}, ou la rétablit. */
    public void ecarter(UUID paireId, boolean ecartee) {
        getEntityManager().createQuery("update ImportPaire p set p.ecartee = :ecartee where p.id = :paire")
                .setParameter("ecartee", ecartee)
                .setParameter("paire", paireId)
                .executeUpdate();
    }

    /**
     * Enregistre l'Image {@code imageId} créée par la validation de la paire {@code paireId}, et si son Mot existait
     * déjà.
     */
    public void valider(UUID paireId, UUID imageId, boolean motExistant) {
        getEntityManager().createQuery("update ImportPaire p set p.imageId = :image, p.motExistant = :existant"
                + " where p.id = :paire")
                .setParameter("image", imageId)
                .setParameter("existant", motExistant)
                .setParameter("paire", paireId)
                .executeUpdate();
    }

    /** Vrai si le Mot de la paire validée {@code paireId} existait déjà au moment de sa validation. */
    public boolean motExistant(UUID paireId) {
        return Boolean.TRUE.equals(getEntityManager().createQuery("select p.motExistant from ImportPaire p"
                + " where p.id = :paire", Boolean.class)
                .setParameter("paire", paireId)
                .getSingleResult());
    }

    /** Vrai si l'une des paires {@code paireIds} est déjà validée (elle porte une Image). */
    public boolean contientValidee(Collection<UUID> paireIds) {
        return !paireIds.isEmpty() && getEntityManager().createQuery("select count(p) from ImportPaire p"
                + " where p.id in :paires and p.imageId is not null", Long.class)
                .setParameter("paires", paireIds)
                .getSingleResult() > 0;
    }

    /** Nombre de paires du brouillon {@code brouillonId} déjà validées. */
    public long nombreValidees(UUID brouillonId) {
        return getEntityManager().createQuery("select count(p) from ImportPaire p, ImportFichier f"
                + " where f.id = p.fichierId and f.brouillonId = :brouillon and p.imageId is not null", Long.class)
                .setParameter("brouillon", brouillonId)
                .getSingleResult();
    }

    /** Nombre de paires non écartées du brouillon {@code brouillonId} qui n'ont pas encore d'Image. */
    public long nombreAValider(UUID brouillonId) {
        return getEntityManager().createQuery("select count(p) from ImportPaire p, ImportFichier f"
                + " where f.id = p.fichierId and f.brouillonId = :brouillon and p.ecartee = false"
                + " and p.imageId is null", Long.class)
                .setParameter("brouillon", brouillonId)
                .getSingleResult();
    }

    /**
     * Image réduite de la paire {@code paireId} (octets, miniature, format, dimensions) ; l'appelant a vérifié que la
     * paire est celle d'un brouillon de l'enseignant courant.
     */
    public ImagePaire image(UUID paireId) {
        return getEntityManager().createQuery("select new " + ImagePaire.class.getName()
                + "(p.octets, p.miniature, p.typeMime, p.largeur, p.hauteur) from ImportPaire p where p.id = :paire",
                ImagePaire.class)
                .setParameter("paire", paireId)
                .getSingleResult();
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
