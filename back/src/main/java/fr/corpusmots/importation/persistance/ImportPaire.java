package fr.corpusmots.importation.persistance;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

/**
 * Paire image + mot extraite d'un {@link ImportFichier}, à son rang dans le document ({@code ordre}) : le Mot proposé
 * (texte brut voisin de l'image, vide s'il n'y en a pas), l'image réduite et sa miniature, produites par
 * {@code vocabulaire.service.ReductionImages} (AD-8), et l'empreinte SHA-256 des octets d'origine. Les octets ne se
 * lisent que par {@link ImportPaireRepository#fichier} ; les listes passent par {@link PaireResume}.
 *
 * <p>Vérification (story 5.2) : la paire peut être écartée ; elle porte son type d'Image et son Sens choisi, un Sens
 * existant ({@code sensId}, UUID de {@code vocabulaire}) ou un nouveau Sens (libellé et catégorie), jamais les deux.
 *
 * <p>Classement (story 5.3) : Album, Module (UUID de {@code referentiels}), source et licence ; les Sections et les
 * Thèmes sont dans {@code import_paire_section} et {@code import_paire_theme}.
 *
 * <p>Validation (story 5.4) : l'Image créée ({@code imageId}, UUID de {@code vocabulaire}) et si son Mot existait déjà
 * ({@code motExistant}), {@code null} avant.
 *
 * <p>Ces champs et le Mot proposé ne s'écrivent que par les mises à jour de {@link ImportPaireRepository}, qui ne
 * chargent pas les octets.
 */
@Entity
@Table(name = "import_paire")
public class ImportPaire {

    /** Type d'Image d'une paire extraite (AD-8), en attendant le lot (story 5.3). */
    public static final String TYPE_IMAGE_PAR_DEFAUT = "inconnu";

    @Id
    private UUID id;

    @Column(name = "fichier_id", nullable = false, updatable = false)
    private UUID fichierId;

    @Column(nullable = false, updatable = false)
    private int ordre;

    @Column(name = "mot_propose", nullable = false)
    private String motPropose;

    @Column(nullable = false, updatable = false)
    private byte[] octets;

    @Column(nullable = false, updatable = false)
    private byte[] miniature;

    @Column(name = "type_mime", nullable = false, updatable = false)
    private String typeMime;

    @Column(nullable = false, updatable = false)
    private int largeur;

    @Column(nullable = false, updatable = false)
    private int hauteur;

    @Column(nullable = false, updatable = false)
    private String empreinte;

    @Column(nullable = false)
    private boolean ecartee;

    @Column(name = "type_image", nullable = false)
    private String typeImage = TYPE_IMAGE_PAR_DEFAUT;

    @Column(name = "sens_id")
    private UUID sensId;

    @Column(name = "nouveau_sens_libelle")
    private String nouveauSensLibelle;

    @Column(name = "nouveau_sens_categorie")
    private String nouveauSensCategorie;

    @Column(name = "album_id")
    private UUID albumId;

    @Column(name = "module_id")
    private UUID moduleId;

    @Column
    private String source;

    @Column
    private String licence;

    @Column(name = "image_id")
    private UUID imageId;

    @Column(name = "mot_existant")
    private Boolean motExistant;

    protected ImportPaire() {
    }

    /** Fichier réduit d'une paire : l'image, sa miniature, leur format et les dimensions de l'image. */
    public record Image(byte[] octets, byte[] miniature, String typeMime, int largeur, int hauteur) {
    }

    public static ImportPaire nouvelle(UUID id, UUID fichierId, int ordre, String motPropose, Image image,
            String empreinte) {
        ImportPaire paire = new ImportPaire();
        paire.id = id;
        paire.fichierId = fichierId;
        paire.ordre = ordre;
        paire.motPropose = motPropose;
        paire.octets = image.octets();
        paire.miniature = image.miniature();
        paire.typeMime = image.typeMime();
        paire.largeur = image.largeur();
        paire.hauteur = image.hauteur();
        paire.empreinte = empreinte;
        return paire;
    }

    public UUID id() {
        return id;
    }
}
