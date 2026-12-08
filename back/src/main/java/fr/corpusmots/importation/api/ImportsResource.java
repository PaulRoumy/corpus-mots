package fr.corpusmots.importation.api;

import fr.corpusmots.commun.api.ErreurMetier;
import fr.corpusmots.importation.service.FichierPaireImportVue;
import fr.corpusmots.importation.service.Imports;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.ResponseStatus;

/**
 * Brouillons d'Import de l'enseignant connecté (FR-23, story 5.1) : création, dépôt d'un fichier à la fois, lecture et
 * octets d'une paire. Le brouillon d'un collègue répond {@code 404 ressource.introuvable}, comme un identifiant
 * inexistant. Aucune Image, aucun Mot, aucun Sens n'est créé avant la validation (AD-11).
 */
@Path("/imports")
@Produces(MediaType.APPLICATION_JSON)
public class ImportsResource {

    static final String TAILLE_MINIATURE = "miniature";
    static final String TAILLE_GRANDE = "grande";
    /** Les octets d'une paire ne changent jamais. */
    static final String CACHE_FICHIER = "private, max-age=86400";

    @Inject
    Imports imports;

    @POST
    @ResponseStatus(201)
    @Operation(operationId = "creerImport", summary = "Créer un brouillon d'Import vide, en cours, pour l'enseignant"
            + " connecté")
    @APIResponse(responseCode = "201", description = "Brouillon créé, sans fichier",
            content = @Content(mediaType = MediaType.APPLICATION_JSON,
                    schema = @Schema(implementation = ImportBrouillonDto.class)))
    public ImportBrouillonDto creer() {
        return ImportBrouillonDto.de(imports.creer());
    }

    @GET
    @Path("/{id}")
    @Operation(operationId = "lireImport", summary = "Brouillon d'Import de l'enseignant connecté : état, fichiers dans"
            + " l'ordre de dépôt, paires de chaque fichier dans l'ordre du document")
    public ImportBrouillonDto lire(@PathParam("id") UUID id) {
        return ImportBrouillonDto.de(imports.lire(id));
    }

    @POST
    @Path("/{id}/fichiers")
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    @ResponseStatus(201)
    @Operation(operationId = "deposerFichierImport",
            summary = "Déposer un fichier .docx ou .pptx dans un brouillon d'Import en cours et en extraire les paires"
                    + " image + mot ; un fichier .doc, .ppt ou illisible est gardé en problème, sans paire."
                    + " 409 importation.brouillon_clos si le brouillon n'est plus en cours")
    @APIResponse(responseCode = "201", description = "Fichier déposé, extrait ou en problème",
            content = @Content(mediaType = MediaType.APPLICATION_JSON,
                    schema = @Schema(implementation = ImportFichierDto.class)))
    public ImportFichierDto deposer(@PathParam("id") UUID id, ImportDepotDto depot) {
        if (depot == null || depot.fichier == null) {
            throw new ErreurMetier(400, "requete.invalide", "Le fichier est obligatoire");
        }
        return ImportFichierDto.de(imports.deposer(id, depot.fichier.fileName(), depot.fichier.uploadedFile(),
                depot.fichier.size()));
    }

    @GET
    @Path("/{id}/paires/{paireId}/fichier")
    @Operation(operationId = "fichierPaireImport",
            summary = "Image d'une paire d'un brouillon d'Import de l'enseignant connecté (JPEG ou PNG, sans"
                    + " métadonnées)")
    @APIResponse(responseCode = "200", description = "Image de la paire, à la taille demandée",
            content = @Content(mediaType = "image/*", schema = @Schema(type = SchemaType.STRING, format = "binary")))
    public Response fichier(@PathParam("id") UUID id, @PathParam("paireId") UUID paireId,
            @Parameter(description = "miniature (256 px au plus, pour les listes) ou grande (par défaut)",
                    schema = @Schema(type = SchemaType.STRING, enumeration = { TAILLE_MINIATURE, TAILLE_GRANDE }))
            @QueryParam("taille") String taille) {
        FichierPaireImportVue fichier = imports.fichierPaire(id, paireId, miniature(taille));
        return Response.ok(fichier.octets(), fichier.typeMime())
                .header(HttpHeaders.CACHE_CONTROL, CACHE_FICHIER)
                .build();
    }

    private static boolean miniature(String taille) {
        if (taille == null || taille.equals(TAILLE_GRANDE)) {
            return false;
        }
        if (taille.equals(TAILLE_MINIATURE)) {
            return true;
        }
        throw new ErreurMetier(400, "requete.invalide", "La taille doit valoir miniature ou grande");
    }
}
