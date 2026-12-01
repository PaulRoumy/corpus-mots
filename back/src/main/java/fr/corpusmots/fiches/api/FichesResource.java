package fr.corpusmots.fiches.api;

import fr.corpusmots.commun.api.ErreurMetier;
import fr.corpusmots.fiches.service.ApercuFicheCommande;
import fr.corpusmots.fiches.service.Fiches;
import fr.corpusmots.fiches.service.TriFiche;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.parameters.RequestBody;

/**
 * Fiches de l'enseignant connecté (story 4.1). L'Aperçu est calculé à chaque appel et rien n'est stocké (AD-12) ; la
 * Préparation d'un collègue répond {@code 404 ressource.introuvable}, comme un identifiant inexistant.
 */
@Path("/fiches")
@Produces(MediaType.APPLICATION_JSON)
public class FichesResource {

    @Inject
    Fiches fiches;

    @POST
    @Path("/apercu")
    @Consumes(MediaType.APPLICATION_JSON)
    @Operation(operationId = "apercuFiche",
            summary = "Aperçu d'une Fiche de cartes depuis une Préparation de l'enseignant connecté : mêmes cartes,"
                    + " même ordre et mêmes pages que les exports ; rien n'est stocké")
    public ApercuFicheResultatDto apercu(@RequestBody(required = true) ApercuFicheDto apercu) {
        if (apercu == null) {
            throw new ErreurMetier(400, "requete.invalide", "Le corps de la requête est obligatoire");
        }
        TriFiche tri = TriFiche.deValeur(apercu.tri()).orElseThrow(() -> new ErreurMetier(400, "requete.invalide",
                "Le tri doit valoir saisie, alphabetique ou categorie"));
        return ApercuFicheResultatDto.de(fiches.apercu(
                new ApercuFicheCommande(apercu.preparationId(), tri, apercu.cartesParPage(), apercu.motsExclus())));
    }
}
