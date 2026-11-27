package fr.corpusmots.notifications.persistance;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.hibernate.annotations.Generated;

/**
 * Notification d'un enseignant (FR-33), écrite uniquement par {@code notifications.service.Notifications}. Enseignant
 * et Image appartiennent à d'autres modules et sont référencés par UUID (AD-1). Forme du Mot et libellé du Sens sont un
 * instantané pris à la création ; jamais le fichier ni le nom de l'acteur.
 */
@Entity
@Table(name = "notification")
public class Notification {

    @Id
    private UUID id;

    @Column(name = "enseignant_id", nullable = false, updatable = false)
    private UUID enseignantId;

    @Column(nullable = false, updatable = false)
    private String type;

    @Column(name = "image_id", nullable = false, updatable = false)
    private UUID imageId;

    @Column(name = "mot_forme", nullable = false, updatable = false)
    private String motForme;

    @Column(name = "sens_libelle", nullable = false, updatable = false)
    private String sensLibelle;

    @Column(updatable = false)
    private String motif;

    @Column(name = "texte_motif", updatable = false)
    private String texteMotif;

    @Generated
    @Column(name = "cree_le", insertable = false, updatable = false)
    private OffsetDateTime creeLe;

    @Column(name = "lue_le")
    private OffsetDateTime lueLe;

    protected Notification() {
    }

    /** Nouvelle Notification non lue d'identifiant {@code id}, tiré par la base. */
    public static Notification nouvelle(UUID id, UUID enseignantId, String type, UUID imageId, String motForme,
            String sensLibelle) {
        Notification notification = new Notification();
        notification.id = id;
        notification.enseignantId = enseignantId;
        notification.type = type;
        notification.imageId = imageId;
        notification.motForme = motForme;
        notification.sensLibelle = sensLibelle;
        return notification;
    }

    public UUID id() {
        return id;
    }

    public UUID enseignantId() {
        return enseignantId;
    }

    public String type() {
        return type;
    }

    public UUID imageId() {
        return imageId;
    }

    public String motForme() {
        return motForme;
    }

    public String sensLibelle() {
        return sensLibelle;
    }

    public String motif() {
        return motif;
    }

    public String texteMotif() {
        return texteMotif;
    }

    public OffsetDateTime creeLe() {
        return creeLe;
    }

    public OffsetDateTime lueLe() {
        return lueLe;
    }
}
