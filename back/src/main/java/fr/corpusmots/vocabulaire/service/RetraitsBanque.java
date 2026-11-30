package fr.corpusmots.vocabulaire.service;

import fr.corpusmots.notifications.service.NotificationCommande;
import fr.corpusmots.notifications.service.Notifications;
import fr.corpusmots.notifications.service.TypeNotification;
import fr.corpusmots.vocabulaire.persistance.Image;
import fr.corpusmots.vocabulaire.persistance.ImageRepository;
import fr.corpusmots.vocabulaire.persistance.LienImageRepository;
import fr.corpusmots.vocabulaire.persistance.Mot;
import fr.corpusmots.vocabulaire.persistance.MotRepository;
import fr.corpusmots.vocabulaire.persistance.Sens;
import fr.corpusmots.vocabulaire.persistance.SensRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.util.List;
import java.util.UUID;

/**
 * Transition {@code versee → privee} d'AD-3 par le propriétaire, partagée par « Ne plus verser »
 * ({@link Versements#nePlusVerser}) et par une modification de la Carte d'identité qui rend une Image versée non
 * versable ({@link Images#modifierDescription}). Classe à part pour qu'{@link Images} et {@link Versements} s'en
 * servent sans dépendre l'un de l'autre. Rejoint la transaction de l'appelant (AD-17).
 */
@ApplicationScoped
class RetraitsBanque {

    @Inject
    ImageRepository images;

    @Inject
    LienImageRepository liens;

    @Inject
    SensRepository sens;

    @Inject
    MotRepository mots;

    @Inject
    Notifications notifications;

    /**
     * Passe l'Image {@code image}, versée et déjà verrouillée par l'appelant ({@code SELECT … FOR UPDATE}, AD-17), à
     * {@code privee}. Les liens des collègues restent intacts : seule leur lecture change ({@code aRemplacer =
     * retiree}), et chaque enseignant distinct, autre que le propriétaire, qui a un lien vers elle reçoit une
     * Notification {@code image_retiree}, dans la même transaction (FR-33).
     */
    void retirer(Image image) {
        image.changerEtat(EtatImage.PRIVEE.valeur());
        images.flush();
        notifierRetrait(image);
    }

    /**
     * Notifie chaque enseignant distinct, autre que le propriétaire, qui a un lien vers l'Image retirée de la Banque,
     * avec l'instantané de son Mot et de son Sens (« à compléter » pour le Sens par défaut).
     */
    private void notifierRetrait(Image image) {
        List<UUID> destinataires = liens.enseignantsHorsProprietaire(image.id(), image.proprietaireId());
        if (destinataires.isEmpty()) {
            return;
        }
        Sens sensImage = sens.findById(image.sensId());
        Mot mot = mots.findById(sensImage.motId());
        notifications.notifier(new NotificationCommande(TypeNotification.IMAGE_RETIREE, image.id(), mot.forme(),
                sensImage.libelle(), destinataires));
    }
}
