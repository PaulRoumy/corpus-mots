package fr.corpusmots.fiches.persistance;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Ligne d'historique d'une Fiche exportée (FR-29, story 4.7), propriété de l'enseignant qui l'a exportée, écrite
 * uniquement par {@code fiches.service.HistoriqueFiches} : la source et les réglages, jamais le fichier ni les Mots
 * retirés (AD-12). Enseignant, Préparation, Thème et Images appartiennent à d'autres modules et sont référencés par UUID
 * (AD-1). Les valeurs des réglages et des filtres sont celles de l'API ({@code cartes}, {@code mes-mots}…), vérifiées
 * par {@code fiches.service} et par les contraintes de la table.
 */
@Entity
@Table(name = "fiche")
public class Fiche {

    @Id
    private UUID id;

    @Column(name = "enseignant_id", nullable = false, updatable = false)
    private UUID enseignantId;

    @Column(name = "source_type", nullable = false, updatable = false)
    private String sourceType;

    @Column(name = "preparation_id", updatable = false)
    private UUID preparationId;

    @Column(updatable = false)
    private String provenance;

    @Column(name = "theme_id", updatable = false)
    private UUID themeId;

    @Column(updatable = false)
    private String section;

    @Column(updatable = false)
    private String categorie;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "image_ids", updatable = false, columnDefinition = "uuid[]")
    private UUID[] imageIds;

    @Column(name = "source_libelle")
    private String sourceLibelle;

    @Column(name = "source_disponible", nullable = false)
    private boolean sourceDisponible;

    @Column(nullable = false, updatable = false)
    private String modele;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(nullable = false, updatable = false, columnDefinition = "text[]")
    private String[] ecritures;

    @Column(name = "afficher_article", nullable = false, updatable = false)
    private boolean afficherArticle;

    @Column(nullable = false, updatable = false)
    private String tri;

    @Column(name = "cartes_par_page", nullable = false, updatable = false)
    private int cartesParPage;

    @Column(nullable = false, updatable = false)
    private String titre;

    @Column(nullable = false, updatable = false)
    private String consigne;

    @Generated
    @Column(name = "exportee_le", insertable = false, updatable = false)
    private OffsetDateTime exporteeLe;

    protected Fiche() {
    }

    /** Source d'une Fiche : son type, ses colonnes (nulles si elles ne la concernent pas) et son libellé figé. */
    public record Source(String type, UUID preparationId, String provenance, UUID themeId, String section,
            String categorie, UUID[] imageIds, String libelle) {
    }

    /** Réglages d'une Fiche, valeurs de l'API ; consigne vide si absente. */
    public record Reglages(String modele, String[] ecritures, boolean afficherArticle, String tri, int cartesParPage,
            String titre, String consigne) {
    }

    /** Nouvelle Fiche d'identifiant {@code id}, tiré par la base, à la source disponible. */
    public static Fiche nouvelle(UUID id, UUID enseignantId, Source source, Reglages reglages) {
        Fiche fiche = new Fiche();
        fiche.id = id;
        fiche.enseignantId = enseignantId;
        fiche.sourceType = source.type();
        fiche.preparationId = source.preparationId();
        fiche.provenance = source.provenance();
        fiche.themeId = source.themeId();
        fiche.section = source.section();
        fiche.categorie = source.categorie();
        fiche.imageIds = source.imageIds() == null ? null : source.imageIds().clone();
        fiche.sourceLibelle = source.libelle();
        fiche.sourceDisponible = true;
        fiche.modele = reglages.modele();
        fiche.ecritures = reglages.ecritures().clone();
        fiche.afficherArticle = reglages.afficherArticle();
        fiche.tri = reglages.tri();
        fiche.cartesParPage = reglages.cartesParPage();
        fiche.titre = reglages.titre();
        fiche.consigne = reglages.consigne();
        return fiche;
    }

    public UUID id() {
        return id;
    }

    public UUID enseignantId() {
        return enseignantId;
    }

    public String sourceType() {
        return sourceType;
    }

    public UUID preparationId() {
        return preparationId;
    }

    public String provenance() {
        return provenance;
    }

    public UUID themeId() {
        return themeId;
    }

    public String section() {
        return section;
    }

    public String categorie() {
        return categorie;
    }

    /** Images d'une sélection, dans l'ordre de la sélection ; {@code null} pour une autre source. */
    public UUID[] imageIds() {
        return imageIds == null ? null : imageIds.clone();
    }

    /** Libellé de la source pris à l'export ; {@code null} s'il n'y en a pas. */
    public String sourceLibelle() {
        return sourceLibelle;
    }

    public boolean sourceDisponible() {
        return sourceDisponible;
    }

    public String modele() {
        return modele;
    }

    public String[] ecritures() {
        return ecritures.clone();
    }

    public boolean afficherArticle() {
        return afficherArticle;
    }

    public String tri() {
        return tri;
    }

    public int cartesParPage() {
        return cartesParPage;
    }

    public String titre() {
        return titre;
    }

    public String consigne() {
        return consigne;
    }

    public OffsetDateTime exporteeLe() {
        return exporteeLe;
    }
}
