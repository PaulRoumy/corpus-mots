package fr.corpusmots.notifications.api;

import fr.corpusmots.notifications.service.NotificationVue;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** Notification de l'enseignant connecté (FR-33), avec l'instantané de l'Image concernée. */
public record NotificationDto(
        @Schema(required = true) UUID id,
        @Schema(required = true, enumeration = { "image_retiree", "image_supprimee" },
                description = "image_retiree : une Image utilisée par l'enseignant n'est plus dans la Banque ;"
                        + " image_supprimee : son propriétaire l'a supprimée") String type,
        @Schema(required = true) UUID imageId,
        @Schema(required = true, description = "Forme du Mot de l'Image à la création de la Notification")
        String motForme,
        @Schema(required = true, description = "Libellé du Sens de l'Image à la création, « à compléter » pour le Sens"
                + " par défaut") String sensLibelle,
        @Schema(required = true) OffsetDateTime creeLe,
        @Schema(nullable = true, description = "Date à laquelle la Notification a été marquée lue, null sinon")
        OffsetDateTime lueLe) {

    static NotificationDto de(NotificationVue vue) {
        return new NotificationDto(vue.id(), vue.type().valeur(), vue.imageId(), vue.motForme(), vue.sensLibelle(),
                vue.creeLe(), vue.lueLe());
    }
}
