package fr.corpusmots.notifications.api;

import fr.corpusmots.commun.service.EnseignantCourant;
import fr.corpusmots.notifications.service.Notifications;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.util.List;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.parameters.RequestBody;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.ResponseStatus;

/**
 * Notifications de l'enseignant connecté (FR-33) : il ne lit et ne marque lues que les siennes. Elles ne sont créées
 * que par {@code vocabulaire.service}.
 */
@Path("/notifications")
@Produces(MediaType.APPLICATION_JSON)
public class NotificationsResource {

    @Inject
    Notifications notifications;

    @Inject
    EnseignantCourant enseignantCourant;

    @GET
    @Operation(operationId = "listerNotifications",
            summary = "Les 50 Notifications les plus récentes de l'enseignant connecté, de la plus récente à la plus"
                    + " ancienne")
    public List<NotificationDto> lister() {
        return notifications.lister(enseignantCourant.id()).stream().map(NotificationDto::de).toList();
    }

    @POST
    @Path("/lues")
    @Consumes(MediaType.APPLICATION_JSON)
    @ResponseStatus(204)
    @Operation(operationId = "marquerNotificationsLues",
            summary = "Marquer lues les Notifications affichées ; celles d'un autre enseignant ou déjà lues ne changent"
                    + " pas")
    @APIResponse(responseCode = "204", description = "Notifications de l'enseignant connecté marquées lues")
    public void marquerLues(@RequestBody(required = true) NotificationsLuesDto lues) {
        // Liste absente, trop longue ou avec un nul : refusée par Notifications.marquerLues seul.
        notifications.marquerLues(enseignantCourant.id(), lues == null ? null : lues.ids());
    }
}
