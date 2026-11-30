package fr.corpusmots.vocabulaire.service;

import fr.corpusmots.commun.api.ErreurMetier;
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
import jakarta.transaction.Transactional;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Suppression d'une Image par son propriétaire (FR-20), transition {@code → abandonnee} d'AD-3, et effacement d'une
 * Image : seule classe qui efface une ligne {@code image}. Sans lien de collègue, l'Image est effacée avec son fichier et
 * les liens du propriétaire ; avec un lien de collègue, elle passe à {@code abandonnee} (hors de Mes mots et de la
 * Banque), les liens du propriétaire sont supprimés et chaque collègue lié est notifié. Une Image {@code abandonnee} est
 * effacée à la suppression de son dernier lien ({@link #supprimerLiens}). Rejoint la transaction de l'appelant
 * (AD-17).
 */
@ApplicationScoped
public class SuppressionsImages {

    @Inject
    ImageRepository images;

    @Inject
    LienImageRepository liens;

    @Inject
    Images cartes;

    @Inject
    SensRepository sens;

    @Inject
    MotRepository mots;

    @Inject
    Notifications notifications;

    /**
     * Supprime l'Image {@code imageId} de son propriétaire {@code acteur}, verrouillée ({@code SELECT … FOR UPDATE},
     * AD-17) avant toute vérification. Les liens du propriétaire vers elle sont supprimés : ses Mots redeviennent
     * « à illustrer ». S'il ne reste aucun lien, l'Image est effacée (fichier, Sections et Thèmes en cascade) ; sinon,
     * les liens restants sont ceux de collègues : elle passe à {@code abandonnee} et chaque collègue distinct lié
     * reçoit une Notification {@code image_supprimee}, même s'il a déjà été prévenu par « Ne plus verser ». Rien n'est
     * modifié en cas de refus.
     *
     * @throws ErreurMetier {@code 404 ressource.introuvable} si l'Image n'existe pas ou n'est pas consultable par
     *         l'acteur (privée d'un collègue, {@code abandonnee} à lui) ; {@code 403 image.reservee_au_proprietaire}
     *         s'il n'en est pas le propriétaire, administrateur compris
     */
    @Transactional
    public void supprimer(UUID imageId, Acteur.Proprietaire acteur) {
        Objects.requireNonNull(acteur, "acteur");
        Image image = cartes.imageDuProprietaire(imageId, acteur.id(), true);
        liens.supprimerDeLEnseignant(image.id(), acteur.id());
        if (!liens.existePourImage(image.id())) {
            images.effacer(image);
            return;
        }
        image.changerEtat(EtatImage.ABANDONNEE.valeur());
        images.flush();
        notifierSuppression(image);
    }

    /**
     * Supprime des liens d'Image sans laisser d'Image {@code abandonnee} sans lien : les Images {@code imageIds} dont
     * des liens vont être supprimés sont d'abord verrouillées, dans l'ordre des identifiants ({@code SELECT … FOR
     * UPDATE}, AD-17), puis {@code suppression} supprime les liens, puis celles qui sont {@code abandonnee} et n'ont plus
     * aucun lien sont effacées. Un retrait de lien simultané à la suppression par le propriétaire, ou deux retraits
     * simultanés, attendent donc l'un l'autre. Les autres Images restent, inchangées.
     */
    void supprimerLiens(Collection<UUID> imageIds, Runnable suppression) {
        Map<UUID, Image> verrouillees = images.verrouillees(imageIds).stream()
                .collect(Collectors.toMap(Image::id, Function.identity()));
        suppression.run();
        effacerAbandonneesSansLien(verrouillees);
    }

    /**
     * Efface celles des Images {@code verrouillees} (déjà verrouillées par l'appelant) qui sont {@code abandonnee} et
     * n'ont plus aucun lien, état et liens lus en base.
     */
    void effacerAbandonneesSansLien(Map<UUID, Image> verrouillees) {
        List<UUID> aEffacer = images.aLEtatSansLien(verrouillees.keySet(), EtatImage.ABANDONNEE.valeur());
        aEffacer.forEach(id -> images.effacer(verrouillees.get(id)));
    }

    /**
     * Notifie chaque enseignant distinct, autre que le propriétaire, qui a un lien vers l'Image supprimée, avec
     * l'instantané de son Mot et de son Sens (« à compléter » pour le Sens par défaut).
     */
    private void notifierSuppression(Image image) {
        List<UUID> destinataires = liens.enseignantsHorsProprietaire(image.id(), image.proprietaireId());
        if (destinataires.isEmpty()) {
            return;
        }
        Sens sensImage = sens.findById(image.sensId());
        Mot mot = mots.findById(sensImage.motId());
        notifications.notifier(new NotificationCommande(TypeNotification.IMAGE_SUPPRIMEE, image.id(), mot.forme(),
                sensImage.libelle(), destinataires));
    }
}
