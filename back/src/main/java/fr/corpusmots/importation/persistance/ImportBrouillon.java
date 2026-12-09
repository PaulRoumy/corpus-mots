package fr.corpusmots.importation.persistance;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

/**
 * Brouillon d'Import d'un enseignant (FR-23, AD-11) : ses fichiers déposés ({@link ImportFichier}) et leurs paires
 * ({@link ImportPaire}), écrits uniquement par {@code importation.service}. L'enseignant appartient à {@code comptes}
 * et est référencé par UUID (AD-1). États : {@code en_cours}, {@code valide}, {@code abandonne} ; un brouillon clos
 * porte la date de sa clôture ({@code clos_le}, écrite par {@link ImportBrouillonRepository#valider}), d'où part le
 * délai de purge (story 5.4).
 */
@Entity
@Table(name = "import_brouillon")
public class ImportBrouillon {

    public static final String EN_COURS = "en_cours";
    public static final String VALIDE = "valide";
    public static final String ABANDONNE = "abandonne";

    @Id
    private UUID id;

    @Column(name = "proprietaire_id", nullable = false, updatable = false)
    private UUID proprietaireId;

    @Column(nullable = false)
    private String etat;

    protected ImportBrouillon() {
    }

    /** Nouveau brouillon {@code en_cours} d'identifiant {@code id}, tiré par la base. */
    public static ImportBrouillon nouveau(UUID id, UUID proprietaireId) {
        ImportBrouillon brouillon = new ImportBrouillon();
        brouillon.id = id;
        brouillon.proprietaireId = proprietaireId;
        brouillon.etat = EN_COURS;
        return brouillon;
    }

    public UUID id() {
        return id;
    }

    public UUID proprietaireId() {
        return proprietaireId;
    }

    public String etat() {
        return etat;
    }

    public boolean enCours() {
        return EN_COURS.equals(etat);
    }

    public boolean abandonne() {
        return ABANDONNE.equals(etat);
    }
}
