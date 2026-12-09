package fr.corpusmots.vocabulaire.persistance;

import fr.corpusmots.commun.service.Section;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.hibernate.annotations.Generated;

/**
 * Image (AD-3, AD-4), écrite uniquement par {@code vocabulaire.service}. Type d'image, licence et état sont gardés sous
 * leur valeur en base ({@code image_libre}, {@code privee}…) et convertis par la couche service, qui seule connaît les
 * énumérations. Propriétaire, Album d'origine, Module et Thèmes appartiennent à d'autres modules et sont référencés
 * par UUID (AD-1) ; Sections et Thèmes sont dans {@code image_section} et {@code image_theme}.
 * Les octets sont dans {@link ImageFichier}, pour que les listes ne les chargent jamais.
 */
@Entity
@Table(name = "image")
public class Image {

    @Id
    private UUID id;

    @Column(name = "proprietaire_id", nullable = false, updatable = false)
    private UUID proprietaireId;

    @Column(name = "sens_id", nullable = false)
    private UUID sensId;

    @Column(name = "type_media", nullable = false)
    private String typeMedia;

    @Column(name = "type_image", nullable = false)
    private String typeImage;

    private String licence;

    private String source;

    private String auteur;

    @Column(name = "album_id")
    private UUID albumId;

    @Column(nullable = false)
    private String etat;

    /** Module facultatif, de n'importe quel Album, référencé par UUID (AD-1). */
    @Column(name = "module_id")
    private UUID moduleId;

    /**
     * Motif du retrait de la Banque par l'administrateur (AD-3) : {@code licence_non_conforme}, {@code image_album},
     * {@code image_inadaptee} ou {@code autre} ; {@code null} sans retrait. Tant qu'il est renseigné, le versement est
     * refusé.
     */
    @Column(name = "retrait_admin_motif")
    private String retraitAdminMotif;

    /** Texte du retrait de la Banque par l'administrateur, {@code null} s'il n'y en a pas. */
    @Column(name = "retrait_admin_texte")
    private String retraitAdminTexte;

    /**
     * Identifiant du pictogramme ARASAAC dont l'Image a été créée, {@code null} pour toute autre Image (story 2.11).
     * Posé à la création et jamais modifié ensuite : il identifie le fichier, que rien ne change.
     */
    @Column(name = "arasaac_id", updatable = false)
    private Long arasaacId;

    /**
     * Paire d'Import dont la validation a créé l'Image, UUID de {@code importation} (AD-1) ; {@code null} pour toute
     * autre Image (story 5.4). Posé à la création et jamais modifié ensuite ; unique en base (idempotence).
     */
    @Column(name = "import_paire_id", updatable = false)
    private UUID importPaireId;

    @ElementCollection
    @CollectionTable(name = "image_section", joinColumns = @JoinColumn(name = "image_id"))
    @Column(name = "section", nullable = false)
    @Convert(converter = SectionConverter.class)
    private Set<Section> sections = new HashSet<>();

    /** Thèmes de {@code referentiels}, référencés par UUID (AD-1). */
    @ElementCollection
    @CollectionTable(name = "image_theme", joinColumns = @JoinColumn(name = "image_id"))
    @Column(name = "theme_id", nullable = false)
    private Set<UUID> themeIds = new HashSet<>();

    @Version
    private long version;

    @Generated
    @Column(name = "cree_le", insertable = false, updatable = false)
    private OffsetDateTime creeLe;

    @Generated
    @Column(name = "modifie_le", insertable = false, updatable = false)
    private OffsetDateTime modifieLe;

    protected Image() {
    }

    /**
     * Nouvelle Image d'identifiant {@code id}, tiré par la base ({@link ImageRepository#nouvelIdentifiant}) ;
     * {@code arasaacId} : identifiant du pictogramme ARASAAC dont elle est créée, {@code null} pour une autre Image.
     */
    public static Image nouvelle(UUID id, UUID proprietaireId, UUID sensId, String typeMedia, String typeImage,
            String licence, String source, String auteur, UUID albumId, String etat, Long arasaacId) {
        Image image = new Image();
        image.id = id;
        image.proprietaireId = proprietaireId;
        image.sensId = sensId;
        image.typeMedia = typeMedia;
        image.typeImage = typeImage;
        image.licence = licence;
        image.source = source;
        image.auteur = auteur;
        image.albumId = albumId;
        image.etat = etat;
        image.arasaacId = arasaacId;
        return image;
    }

    /**
     * Marque une Image nouvelle, avant son enregistrement, comme créée par la validation de la paire d'Import
     * {@code importPaireId} (story 5.4).
     */
    public void provenirDeLaPaire(UUID importPaireId) {
        this.importPaireId = importPaireId;
    }

    /**
     * Remplace d'un coup le type, la licence, la source, l'auteur et l'Album d'origine, déjà validés par
     * {@code vocabulaire.service.Images} ; l'état ne change pas (AD-3).
     */
    public void decrire(String typeImage, String licence, String source, String auteur, UUID albumId) {
        this.typeImage = typeImage;
        this.licence = licence;
        this.source = source;
        this.auteur = auteur;
        this.albumId = albumId;
    }

    /**
     * Remplace d'un coup les Sections, le Module et les Thèmes, déjà validés par {@code vocabulaire.service.Images} ;
     * l'état ne change pas (AD-3). La version est incrémentée si le classement change, même si seules les collections
     * changent ; elle reste la même pour un classement identique.
     */
    public void classer(Collection<Section> sections, UUID moduleId, Collection<UUID> themeIds) {
        this.sections.retainAll(sections);
        this.sections.addAll(sections);
        this.moduleId = moduleId;
        this.themeIds.retainAll(themeIds);
        this.themeIds.addAll(themeIds);
    }

    /**
     * Remplace le Sens illustré par un autre Sens du même Mot, déjà validé par {@code vocabulaire.service.Images},
     * qui a vérifié sous verrou que l'Image n'a aucun lien (AD-5) ; l'état ne change pas (AD-3).
     */
    public void changerSens(UUID sensId) {
        this.sensId = sensId;
    }

    /**
     * Change l'état de l'Image : réservé à {@code vocabulaire.service}, seul à faire les transitions d'AD-3 (règle
     * ArchUnit), sous verrou ({@code SELECT … FOR UPDATE}, AD-17).
     */
    public void changerEtat(String etat) {
        this.etat = etat;
    }

    /**
     * Vide le motif et le texte du retrait de la Banque par l'administrateur, à chaque modification de la Carte
     * d'identité par le propriétaire (AD-3) : le versement redevient possible si l'Image est versable. Ne change rien
     * sans retrait.
     */
    public void effacerRetraitAdmin() {
        if (retraitAdminMotif != null || retraitAdminTexte != null) {
            this.retraitAdminMotif = null;
            this.retraitAdminTexte = null;
        }
    }

    public UUID id() {
        return id;
    }

    public UUID proprietaireId() {
        return proprietaireId;
    }

    public UUID sensId() {
        return sensId;
    }

    public String typeMedia() {
        return typeMedia;
    }

    public String typeImage() {
        return typeImage;
    }

    /** Licence, {@code null} si elle n'est pas renseignée. */
    public String licence() {
        return licence;
    }

    /** Source, {@code null} si elle n'est pas renseignée. */
    public String source() {
        return source;
    }

    /** Auteur, {@code null} s'il n'est pas renseigné. */
    public String auteur() {
        return auteur;
    }

    /** Album d'origine, {@code null} s'il n'y en a pas. */
    public UUID albumId() {
        return albumId;
    }

    public String etat() {
        return etat;
    }

    /** Motif du retrait de la Banque par l'administrateur, {@code null} sans retrait. */
    public String retraitAdminMotif() {
        return retraitAdminMotif;
    }

    /** Identifiant du pictogramme ARASAAC dont l'Image a été créée, {@code null} pour une autre Image. */
    public Long arasaacId() {
        return arasaacId;
    }

    /** Paire d'Import dont la validation a créé l'Image, {@code null} pour une autre Image. */
    public UUID importPaireId() {
        return importPaireId;
    }

    /** Module, {@code null} s'il n'y en a pas. */
    public UUID moduleId() {
        return moduleId;
    }

    /** Sections cochées, non modifiables. */
    public Set<Section> sections() {
        return Set.copyOf(sections);
    }

    /** Identifiants des Thèmes, non modifiables. */
    public Set<UUID> themeIds() {
        return Set.copyOf(themeIds);
    }

    public long version() {
        return version;
    }

    public OffsetDateTime creeLe() {
        return creeLe;
    }

    public OffsetDateTime modifieLe() {
        return modifieLe;
    }
}
