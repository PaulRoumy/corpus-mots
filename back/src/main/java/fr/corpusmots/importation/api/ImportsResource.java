package fr.corpusmots.importation.api;

import fr.corpusmots.commun.api.ErreurMetier;
import fr.corpusmots.importation.service.CompletionPairesImportCommande;
import fr.corpusmots.importation.service.FichierPaireImportVue;
import fr.corpusmots.importation.service.Imports;
import fr.corpusmots.importation.service.LotImport;
import fr.corpusmots.importation.service.NouveauSensImportCommande;
import fr.corpusmots.importation.service.OuvertureImportVue;
import fr.corpusmots.importation.service.ValidationImport;
import fr.corpusmots.importation.service.VerificationImport;
import fr.corpusmots.vocabulaire.service.CategorieGrammaticale;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.util.List;
import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.parameters.RequestBody;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.ResponseStatus;
import org.jboss.resteasy.reactive.RestResponse;

/**
 * Brouillons d'Import de l'enseignant connecté (FR-23 à FR-25, stories 5.1 à 5.5) : ouverture du brouillon en cours
 * (un seul par enseignant), résumé pour l'accueil, abandon, dépôt d'un fichier à la fois, lecture, octets d'une
 * paire, vérification des paires (correction du Mot, choix du Sens, écart), lot (classement complété, écart en une
 * fois) et validation, paire par paire. Toute écriture sur une paire exige un
 * brouillon en cours ({@code 409 importation.brouillon_clos}). Le brouillon d'un collègue répond
 * {@code 404 ressource.introuvable}, comme un identifiant inexistant. Aucune Image, aucun Mot, aucun Sens n'est créé
 * avant la validation (AD-11).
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

    @Inject
    VerificationImport verification;

    @Inject
    LotImport lots;

    @Inject
    ValidationImport validation;

    @POST
    @Operation(operationId = "creerImport", summary = "Ouvrir le brouillon d'Import en cours de l'enseignant connecté :"
            + " celui qui est déjà ouvert (200), relu comme par lireImport, ou un nouveau, vide (201). Un enseignant a"
            + " au plus un brouillon en cours")
    @APIResponse(responseCode = "200", description = "Brouillon déjà en cours, avec ses fichiers et ses paires",
            content = @Content(mediaType = MediaType.APPLICATION_JSON,
                    schema = @Schema(implementation = ImportBrouillonDto.class)))
    @APIResponse(responseCode = "201", description = "Brouillon créé, sans fichier",
            content = @Content(mediaType = MediaType.APPLICATION_JSON,
                    schema = @Schema(implementation = ImportBrouillonDto.class)))
    public RestResponse<ImportBrouillonDto> creer() {
        OuvertureImportVue ouverture = imports.ouvrir();
        return RestResponse.status(ouverture.cree() ? RestResponse.Status.CREATED : RestResponse.Status.OK,
                ImportBrouillonDto.de(ouverture.brouillon()));
    }

    @GET
    @Path("/en-cours")
    @Operation(operationId = "lireImportEnCours", summary = "Brouillon d'Import en cours de l'enseignant connecté,"
            + " résumé : noms des fichiers dans l'ordre de dépôt et nombre de paires à vérifier ; 204 s'il n'en a pas")
    @APIResponse(responseCode = "200", description = "Brouillon en cours",
            content = @Content(mediaType = MediaType.APPLICATION_JSON,
                    schema = @Schema(implementation = ImportEnCoursDto.class)))
    @APIResponse(responseCode = "204", description = "Aucun brouillon en cours")
    public RestResponse<ImportEnCoursDto> lireEnCours() {
        return imports.lireEnCours().map(ImportEnCoursDto::de).map(RestResponse::ok)
                .orElseGet(RestResponse::noContent);
    }

    @POST
    @Path("/{id}/abandon")
    @ResponseStatus(204)
    @Operation(operationId = "abandonnerImport",
            summary = "Abandonner un brouillon d'Import en cours de l'enseignant connecté : il passe à abandonne et"
                    + " sera purgé dans 30 jours ; aucune Image n'est créée ni supprimée. Sans effet s'il est déjà"
                    + " abandonné ; 409 importation.brouillon_clos s'il est validé")
    @APIResponse(responseCode = "204", description = "Brouillon abandonné")
    public void abandonner(@PathParam("id") UUID id) {
        imports.abandonner(id);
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

    @PATCH
    @Path("/{id}/paires/{paireId}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Operation(operationId = "corrigerPaireImport",
            summary = "Corriger le Mot d'une paire d'un brouillon d'Import en cours de l'enseignant connecté ; le Sens"
                    + " choisi est effacé, puis repris d'office si le Mot n'a qu'un Sens visible. Rien n'est créé")
    public ImportPaireDto corriger(@PathParam("id") UUID id, @PathParam("paireId") UUID paireId,
            @RequestBody(required = true) ImportCorrectionPaireDto correction) {
        if (correction == null || correction.motPropose() == null) {
            throw new ErreurMetier(400, "requete.invalide", "Le mot est obligatoire, vide accepté");
        }
        return ImportPaireDto.de(verification.corriger(id, paireId, correction.motPropose()));
    }

    @PUT
    @Path("/{id}/paires/{paireId}/sens")
    @Consumes(MediaType.APPLICATION_JSON)
    @Operation(operationId = "choisirSensPaireImport",
            summary = "Choisir le Sens d'une paire d'un brouillon d'Import en cours de l'enseignant connecté : un Sens"
                    + " visible de son Mot, ou un nouveau Sens, créé seulement à la validation")
    public ImportPaireDto choisirSens(@PathParam("id") UUID id, @PathParam("paireId") UUID paireId,
            @RequestBody(required = true) ImportChoixSensDto choix) {
        if (choix == null || (choix.sensId() == null) == (choix.nouveauSens() == null)) {
            throw new ErreurMetier(400, "requete.invalide", "Donnez un sens existant ou un nouveau sens, l'un ou l'autre");
        }
        NouveauSensImportCommande nouveauSens = null;
        if (choix.nouveauSens() != null) {
            CategorieGrammaticale categorie = CategorieGrammaticale.deValeur(choix.nouveauSens().categorie())
                    .orElseThrow(() -> new ErreurMetier(400, "requete.invalide",
                            "Catégorie grammaticale absente ou inconnue"));
            nouveauSens = new NouveauSensImportCommande(choix.nouveauSens().libelle(), categorie);
        }
        return ImportPaireDto.de(verification.choisirSens(id, paireId, choix.sensId(), nouveauSens));
    }

    @PUT
    @Path("/{id}/paires/{paireId}/ecart")
    @ResponseStatus(204)
    @Operation(operationId = "ecarterPaireImport",
            summary = "Écarter une paire d'un brouillon d'Import en cours de l'enseignant connecté ; sans effet si elle"
                    + " l'est déjà")
    @APIResponse(responseCode = "204", description = "Paire écartée")
    public void ecarter(@PathParam("id") UUID id, @PathParam("paireId") UUID paireId) {
        verification.ecarter(id, paireId);
    }

    @DELETE
    @Path("/{id}/paires/{paireId}/ecart")
    @ResponseStatus(204)
    @Operation(operationId = "retablirPaireImport",
            summary = "Rétablir une paire écartée d'un brouillon d'Import en cours de l'enseignant connecté ; sans effet"
                    + " si elle ne l'était pas")
    @APIResponse(responseCode = "204", description = "Paire rétablie")
    public void retablir(@PathParam("id") UUID id, @PathParam("paireId") UUID paireId) {
        verification.retablir(id, paireId);
    }

    @PATCH
    @Path("/{id}/paires")
    @Consumes(MediaType.APPLICATION_JSON)
    @Operation(operationId = "completerPairesImport",
            summary = "Compléter en lot le classement de paires d'un brouillon d'Import en cours de l'enseignant"
                    + " connecté (Album, Module, Thèmes, Sections, type, source, licence) : un champ absent n'est"
                    + " touché sur aucune paire ; Thèmes et Sections s'ajoutent ou se retirent. Toute la requête"
                    + " réussit ou échoue")
    @APIResponse(responseCode = "200", description = "Paires modifiées, dans l'ordre du brouillon",
            content = @Content(mediaType = MediaType.APPLICATION_JSON,
                    schema = @Schema(type = SchemaType.ARRAY, implementation = ImportPaireDto.class)))
    public List<ImportPaireDto> completer(@PathParam("id") UUID id,
            @RequestBody(required = true) ImportCompletionPairesDto lot) {
        // Valeurs transmises telles quelles : le service les valide après le verrou du brouillon (404, 409, puis 400).
        ImportCompletionPairesDto valeurs = lot != null ? lot
                : new ImportCompletionPairesDto(null, null, null, null, null, null, null, null, null, null, null, null);
        CompletionPairesImportCommande commande = new CompletionPairesImportCommande(valeurs.paireIds(),
                valeurs.albumId(), Boolean.TRUE.equals(valeurs.retirerAlbum()), valeurs.moduleId(),
                Boolean.TRUE.equals(valeurs.retirerModule()), valeurs.themeIds(), valeurs.retirerThemeIds(),
                valeurs.sections(), valeurs.retirerSections(), valeurs.typeImage(), valeurs.source(),
                valeurs.licence());
        return lots.completer(id, commande).stream().map(ImportPaireDto::de).toList();
    }

    @PUT
    @Path("/{id}/paires/ecart")
    @Consumes(MediaType.APPLICATION_JSON)
    @ResponseStatus(204)
    @Operation(operationId = "ecarterPairesImport",
            summary = "Écarter ou rétablir en une fois des paires d'un brouillon d'Import en cours de l'enseignant"
                    + " connecté ; sans effet sur celles qui le sont déjà")
    @APIResponse(responseCode = "204", description = "Paires écartées ou rétablies")
    public void ecarterEnLot(@PathParam("id") UUID id, @RequestBody(required = true) ImportEcartPairesDto ecart) {
        lots.ecarter(id, ecart == null ? null : ecart.paireIds(), ecart == null ? null : ecart.ecartee());
    }

    @POST
    @Path("/{id}/paires/{paireId}/validation")
    @Consumes(MediaType.APPLICATION_JSON)
    @Operation(operationId = "validerPaireImport",
            summary = "Valider une paire d'un brouillon d'Import de l'enseignant connecté : son Image est créée dans"
                    + " Mes mots, privee, jamais versée, et liée à la Préparation facultative. Rejouée, la même Image"
                    + " est rendue sans rien créer. La paire qui termine le brouillon le passe à valide. 409"
                    + " importation.brouillon_clos si le brouillon est abandonné, ou validé pour une paire sans Image ;"
                    + " 409 importation.paire_bloquante, avec la raison (ecartee, mot_manquant, mot_invalide,"
                    + " sens_a_choisir, album_requis)")
    @APIResponse(responseCode = "200", description = "Paire validée",
            content = @Content(mediaType = MediaType.APPLICATION_JSON,
                    schema = @Schema(implementation = ImportResultatValidationDto.class)))
    public ImportResultatValidationDto valider(@PathParam("id") UUID id, @PathParam("paireId") UUID paireId,
            @RequestBody(required = false) ImportValidationPaireDto corps) {
        return ImportResultatValidationDto.de(validation.valider(id, paireId,
                corps == null ? null : corps.preparationId()));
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
