package fr.corpusmots.importation.persistance;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

/**
 * Fichier déposé dans un {@link ImportBrouillon}, à son rang de dépôt ({@code ordre}) : {@code extrait}, avec ses
 * paires et le nombre d'images non reprises (format refusé), ou {@code probleme}, sans paire, avec le {@code code} du
 * problème. Le fichier lui-même n'est pas gardé.
 */
@Entity
@Table(name = "import_fichier")
public class ImportFichier {

    @Id
    private UUID id;

    @Column(name = "brouillon_id", nullable = false, updatable = false)
    private UUID brouillonId;

    @Column(nullable = false, updatable = false)
    private String nom;

    @Column(nullable = false, updatable = false)
    private int ordre;

    @Column(nullable = false, updatable = false)
    private String statut;

    @Column(name = "code_probleme", updatable = false)
    private String codeProbleme;

    @Column(name = "images_ignorees", nullable = false, updatable = false)
    private int imagesIgnorees;

    protected ImportFichier() {
    }

    public static ImportFichier nouveau(UUID id, UUID brouillonId, String nom, int ordre, String statut,
            String codeProbleme, int imagesIgnorees) {
        ImportFichier fichier = new ImportFichier();
        fichier.id = id;
        fichier.brouillonId = brouillonId;
        fichier.nom = nom;
        fichier.ordre = ordre;
        fichier.statut = statut;
        fichier.codeProbleme = codeProbleme;
        fichier.imagesIgnorees = imagesIgnorees;
        return fichier;
    }

    public UUID id() {
        return id;
    }

    public UUID brouillonId() {
        return brouillonId;
    }

    public String nom() {
        return nom;
    }

    public int ordre() {
        return ordre;
    }

    public String statut() {
        return statut;
    }

    /** Code du problème ; {@code null} pour un fichier extrait. */
    public String codeProbleme() {
        return codeProbleme;
    }

    public int imagesIgnorees() {
        return imagesIgnorees;
    }
}
