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
 */
@Entity
@Table(name = "import_paire")
public class ImportPaire {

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
