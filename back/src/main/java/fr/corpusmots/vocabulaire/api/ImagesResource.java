package fr.corpusmots.vocabulaire.api;

import fr.corpusmots.commun.api.ErreurMetier;
import fr.corpusmots.commun.service.EnseignantCourant;
import fr.corpusmots.commun.service.Pagination;
import fr.corpusmots.commun.service.Section;
import fr.corpusmots.vocabulaire.service.Acteur;
import fr.corpusmots.vocabulaire.service.AjouterImageCommande;
import fr.corpusmots.vocabulaire.service.CategorieGrammaticale;
import fr.corpusmots.vocabulaire.service.ClasserImageCommande;
import fr.corpusmots.vocabulaire.service.FichierImageVue;
import fr.corpusmots.vocabulaire.service.FichierTeleverseVue;
import fr.corpusmots.vocabulaire.service.FichiersImages;
import fr.corpusmots.vocabulaire.service.FiltresBanqueCommande;
import fr.corpusmots.vocabulaire.service.Images;
import fr.corpusmots.vocabulaire.service.Lexique;
import fr.corpusmots.vocabulaire.service.Licence;
import fr.corpusmots.vocabulaire.service.ModifierDescriptionImageCommande;
import fr.corpusmots.vocabulaire.service.ProvenanceImages;
import fr.corpusmots.vocabulaire.service.ReductionImages;
import fr.corpusmots.vocabulaire.service.SuppressionsImages;
import fr.corpusmots.vocabulaire.service.TypeImage;
import fr.corpusmots.vocabulaire.service.UsageFichierImage;
import fr.corpusmots.vocabulaire.service.Versements;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.EntityTag;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Request;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.parameters.RequestBody;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.ResponseStatus;

/**
 * Images de l'enseignant connecté. {@code GET /images?provenance=mes-mots|banque|tout&page=&taille=} rend une page de
 * la Banque (FR-18), filtrée par {@code VisibiliteImages} (AD-2) ; une provenance inconnue ou une taille hors de 1 à 100
 * répond {@code 400 requete.invalide}. Ses filtres facultatifs ({@code mot}, {@code sensId}, {@code section},
 * {@code albumId}, {@code moduleId}, {@code themeId}, {@code categorie}, {@code typeImage}, {@code proprietaireId},
 * FR-15) se combinent en ET avec la provenance ; un identifiant mal formé, une valeur inconnue, un filtre répété ou un
 * {@code mot} trop long répond {@code 400 requete.invalide}. {@code GET /images/proprietaires} liste les propriétaires
 * proposables de ce filtre : l'enseignant connecté et les collègues qui ont versé au moins une Image.
 * {@code POST /images} ajoute une Image dans Mes mots, sans Préparation (FR-13) ;
 * {@code GET /images/{id}} rend la Carte d'identité d'une Image consultable (FR-14), sinon
 * {@code 404 ressource.introuvable} ; {@code PUT /images/{id}/description} en modifie le type, la licence, la source,
 * l'auteur et l'Album d'origine, par le seul propriétaire ({@code 403 image.reservee_au_proprietaire} pour les autres),
 * toujours enregistrés : une Image versée que la modification rend non versable (AD-4) repasse à {@code privee}, avec
 * une Notification par collègue lié, et la Carte rendue porte {@code etat = privee} et le motif dans
 * {@code versabilite} ;
 * {@code PUT /images/{id}/classement} en remplace les Sections, le Module et les Thèmes, avec les mêmes refus ;
 * {@code GET /images/{id}/sens} liste au propriétaire les Sens qu'il peut lui donner et {@code PUT /images/{id}/sens}
 * en change le Sens, refusé en {@code 409 image.sens_non_modifiable} dès que l'Image a un lien ;
 * {@code POST /images/{id}/sens} lui donne un Sens tapé par le propriétaire, créé s'il n'existe pas, avec les mêmes
 * refus. {@code POST /images/{id}/versement} verse une Image de son propriétaire dans la Banque de l'école (FR-19) :
 * {@code 404 image.indisponible} pour une Image absente ou invisible, {@code 403 image.reservee_au_proprietaire} pour
 * l'Image d'un collègue, {@code 400} avec le code du motif pour une Image non versable (AD-4) ; une Image déjà versée ne
 * change pas. {@code DELETE /images/{id}/versement?confirme=} la rend de nouveau privée (FR-21), avec les mêmes
 * {@code 404} et {@code 403}, et {@code 409 image.versement.reutilisee} si un collègue la lie et que {@code confirme}
 * est faux ; une Image déjà privée ne change pas. {@code POST /images/versements} verse un lot de 1 à 500 Images,
 * chacune selon la même règle, et rend les versées, les déjà versées et les refusées avec leur raison ; une liste vide,
 * trop longue, avec un doublon, un nul ou un identifiant mal formé répond {@code 400 requete.invalide}.
 * {@code DELETE /images/{id}} supprime une Image de son propriétaire (FR-20) : ses liens à lui sont supprimés, et elle
 * est effacée sans lien de collègue, ou passe à {@code abandonnee} avec une Notification par collègue lié ;
 * {@code 404 ressource.introuvable} pour une Image absente ou non consultable, {@code 403 image.reservee_au_proprietaire}
 * pour celle d'un collègue.
 *
 * <p>Fichiers des Images (AD-23) : servis uniquement par {@link FichiersImages#lire}, qui applique la visibilité (AD-2).
 * Une Image que l'enseignant connecté ne peut pas consulter répond {@code 404 ressource.introuvable}, comme une Image
 * inexistante. Réponse avec {@code Cache-Control: private, max-age=86400} et un {@code ETag} égal à la version de
 * l'Image ; le front la charge en {@code blob}, jamais par une URL portant un jeton.
 */
@Path("/images")
public class ImagesResource {

    static final String CACHE_FICHIER = "private, max-age=86400";
    static final String TAILLE_MINIATURE = "miniature";
    static final String TAILLE_GRANDE = "grande";
    private static final Pattern UUID_CANONIQUE = Pattern.compile(
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
    private static final List<String> FILTRES_BANQUE = List.of("mot", "sensId", "section", "albumId", "moduleId",
            "themeId", "categorie", "typeImage", "proprietaireId");

    @Inject
    FichiersImages fichiers;

    @Inject
    EnseignantCourant enseignantCourant;

    @Inject
    Images images;

    @Inject
    ReductionImages reduction;

    @Inject
    Versements versements;

    @Inject
    SuppressionsImages suppressions;

    @POST
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    @Produces(MediaType.APPLICATION_JSON)
    @ResponseStatus(201)
    @Operation(operationId = "ajouterImage",
            summary = "Ajouter une Image dans Mes mots de l'enseignant connecté, sans Préparation ; le Mot est créé"
                    + " s'il n'existe pas")
    @APIResponse(responseCode = "201", description = "Image créée (privee), réduite, sur le Sens par défaut du Mot",
            content = @Content(mediaType = MediaType.APPLICATION_JSON,
                    schema = @Schema(implementation = MesMotsImageDto.class)))
    public MesMotsImageDto ajouter(AjoutImageMesMotsDto ajout) {
        if (ajout == null || ajout.fichier == null) {
            throw new ErreurMetier(400, "requete.invalide", "Le fichier est obligatoire");
        }
        UUID albumId = albumId(ajout.albumId);
        // Lecture et réduction coûteuses hors transaction : aucune connexion tenue pendant le décodage.
        FichierTeleverseVue prepare = reduction.preparerTeleversement(ajout.fichier.uploadedFile(),
                ajout.fichier.size(), ajout.typeImage, ajout.licence);
        return MesMotsImageDto.de(images.ajouterDansMesMots(new AjouterImageCommande(prepare.fichier(), ajout.mot,
                prepare.typeImage(), prepare.licence(), ajout.source, ajout.auteur, albumId)));
    }

    @GET
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "listerImagesBanque",
            summary = "Images de la Banque pour une provenance : Mes mots (par défaut), Banque de l'école ou Tout ;"
                    + " par forme du Mot, puis Sens, puis les plus récentes d'abord")
    @APIResponse(responseCode = "200", description = "Page d'Images et nombre total d'Images de la provenance",
            content = @Content(mediaType = MediaType.APPLICATION_JSON,
                    schema = @Schema(implementation = PageImagesBanqueDto.class)))
    public PageImagesBanqueDto listerBanque(
            @Parameter(description = "mes-mots (par défaut) : mes Images, versées ou non ; banque : les Images versées"
                    + " de tous ; tout : l'union des deux",
                    schema = @Schema(type = SchemaType.STRING, enumeration = { "mes-mots", "banque", "tout" },
                            defaultValue = "mes-mots"))
            @QueryParam("provenance") String provenance,
            @Parameter(description = "Numéro de page, à partir de 0",
                    schema = @Schema(type = SchemaType.INTEGER, minimum = "0", defaultValue = "0"))
            @QueryParam("page") String page,
            @Parameter(description = "Taille de la page, de 1 à 100 (100 par défaut)",
                    schema = @Schema(type = SchemaType.INTEGER, minimum = "1", maximum = "100", defaultValue = "100"))
            @QueryParam("taille") String taille,
            @Parameter(description = "Mot exact, sans tenir compte de la casse, des accents ni de l'article initial"
                    + " (« la Citrouille » trouve « citrouille ») ; vide ou réduit à un article, ne filtre pas",
                    schema = @Schema(type = SchemaType.STRING, maxLength = Lexique.LONGUEUR_MAX_FORME))
            @QueryParam("mot") String mot,
            @Parameter(description = "Sens de l'Image", schema = @Schema(type = SchemaType.STRING, format = "uuid"))
            @QueryParam("sensId") String sensId,
            @Parameter(description = "Section cochée sur l'Image ; avec Mes mots, aussi la Section d'une de mes"
                    + " Préparations qui utilise l'Image",
                    schema = @Schema(type = SchemaType.STRING, enumeration = { "ps", "ms", "gs" }))
            @QueryParam("section") String section,
            @Parameter(description = "Album d'origine de l'Image (image d'album) ou Album d'une Préparation de"
                    + " l'enseignant qui lie l'Image",
                    schema = @Schema(type = SchemaType.STRING, format = "uuid"))
            @QueryParam("albumId") String albumId,
            @Parameter(description = "Module de l'Image", schema = @Schema(type = SchemaType.STRING, format = "uuid"))
            @QueryParam("moduleId") String moduleId,
            @Parameter(description = "Thème de l'Image", schema = @Schema(type = SchemaType.STRING, format = "uuid"))
            @QueryParam("themeId") String themeId,
            @Parameter(description = "Catégorie grammaticale du Sens de l'Image",
                    schema = @Schema(type = SchemaType.STRING,
                            enumeration = { "nom", "verbe", "adjectif", "adverbe", "autre" }))
            @QueryParam("categorie") String categorie,
            @Parameter(description = "Type de l'Image",
                    schema = @Schema(type = SchemaType.STRING,
                            enumeration = { "image_album", "image_libre", "photo_personnelle", "inconnu" }))
            @QueryParam("typeImage") String typeImage,
            @Parameter(description = "Propriétaire de l'Image (voir listerProprietairesBanque)",
                    schema = @Schema(type = SchemaType.STRING, format = "uuid"))
            @QueryParam("proprietaireId") String proprietaireId,
            @Context UriInfo uri) {
        // Un filtre n'a qu'une valeur : répété, JAX-RS garderait la première en silence.
        for (String filtre : FILTRES_BANQUE) {
            List<String> valeurs = uri.getQueryParameters().get(filtre);
            if (valeurs != null && valeurs.size() > 1) {
                throw new ErreurMetier(400, "requete.invalide", "Filtre répété : " + filtre);
            }
        }
        if (mot != null && mot.strip().length() > Lexique.LONGUEUR_MAX_FORME) {
            throw new ErreurMetier(400, "requete.invalide",
                    "Le mot dépasse " + Lexique.LONGUEUR_MAX_FORME + " caractères");
        }
        // Absente ou vide (provenance=) : la valeur par défaut, Mes mots.
        ProvenanceImages choisie = provenance == null || provenance.isBlank() ? ProvenanceImages.MES_MOTS
                : ProvenanceImages.deValeur(provenance)
                        .orElseThrow(() -> new ErreurMetier(400, "requete.invalide",
                                "La provenance doit valoir mes-mots, banque ou tout"));
        Integer numero = entier(page, "page");
        Integer nombre = entier(taille, "taille");
        Pagination pagination = Pagination.de(numero, nombre == null ? Pagination.TAILLE_MAX : nombre);
        FiltresBanqueCommande filtres = new FiltresBanqueCommande(mot, uuid(sensId, "sensId"),
                valeur(section, Section::deValeur, "section"), uuid(albumId, "albumId"), uuid(moduleId, "moduleId"),
                uuid(themeId, "themeId"), valeur(categorie, CategorieGrammaticale::deValeur, "categorie"),
                valeur(typeImage, TypeImage::deValeur, "typeImage"), uuid(proprietaireId, "proprietaireId"));
        return PageImagesBanqueDto.de(images.banque(choisie, filtres, pagination));
    }

    @GET
    @Path("/proprietaires")
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "listerProprietairesBanque",
            summary = "Propriétaires proposables dans le filtre propriétaire de la Banque : l'enseignant connecté"
                    + " d'abord, puis les collègues qui ont versé au moins une Image ; identifiants seuls, noms"
                    + " résolus par l'annuaire")
    @APIResponse(responseCode = "200", description = "Identifiants des propriétaires proposables",
            content = @Content(mediaType = MediaType.APPLICATION_JSON,
                    schema = @Schema(type = SchemaType.ARRAY,
                            implementation = UUID.class)))
    public List<UUID> listerProprietaires() {
        return images.proprietairesBanque();
    }

    @POST
    @Path("/versements")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "verserImages",
            summary = "Verser en lot des Images de l'enseignant connecté dans la Banque de l'école ; les Images non"
                    + " versables restent hors du lot, avec leur raison")
    @APIResponse(responseCode = "200", description = "Images versées et Images refusées avec leur raison",
            content = @Content(mediaType = MediaType.APPLICATION_JSON,
                    schema = @Schema(implementation = ResultatVersementLotDto.class)))
    public ResultatVersementLotDto verserLot(@RequestBody(required = true) VersementLotImagesDto lot) {
        // Liste absente, vide, trop longue, avec un nul ou un doublon : refusée par Versements.verserLot seul.
        return ResultatVersementLotDto.de(versements.verserLot(lot == null ? null : lot.imageIds(), acteur()));
    }

    @GET
    @Path("/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "carteIdentiteImage",
            summary = "Carte d'identité d'une Image que l'enseignant connecté peut consulter")
    @APIResponse(responseCode = "200", description = "Carte d'identité de l'Image",
            content = @Content(mediaType = MediaType.APPLICATION_JSON,
                    schema = @Schema(implementation = CarteIdentiteImageDto.class)))
    public CarteIdentiteImageDto carteIdentite(@PathParam("id") UUID id) {
        return CarteIdentiteImageDto.de(images.carteIdentite(id)
                .orElseThrow(() -> new ErreurMetier(404, "ressource.introuvable",
                        "Aucune image consultable ne porte cet identifiant")));
    }

    /**
     * Modifie la description d'une Image par son propriétaire. Une Image versée devenue non versable quitte la Banque
     * dans la même transaction (sans refus ni nouveau code), comme « Ne plus verser » confirmé.
     */
    @PUT
    @Path("/{id}/description")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "modifierDescriptionImage",
            summary = "Modifier le type, la licence, la source, l'auteur et l'Album d'origine d'une Image (son seul"
                    + " propriétaire) ; passer en image d'album réduit l'Image à 400 × 400 px")
    @APIResponse(responseCode = "200", description = "Carte d'identité à jour de l'Image",
            content = @Content(mediaType = MediaType.APPLICATION_JSON,
                    schema = @Schema(implementation = CarteIdentiteImageDto.class)))
    public CarteIdentiteImageDto modifierDescription(@PathParam("id") UUID id,
            @RequestBody(required = true) DescriptionImageDto description) {
        if (description == null) {
            throw new ErreurMetier(400, "requete.invalide", "Le corps de la requête est obligatoire");
        }
        TypeImage type = TypeImage.deValeur(description.typeImage())
                .orElseThrow(() -> new ErreurMetier(400, "requete.invalide", "Type d'image absent ou inconnu"));
        Licence licence = description.licence() == null || description.licence().isBlank() ? null
                : Licence.deValeur(description.licence())
                        .orElseThrow(() -> new ErreurMetier(400, "requete.invalide", "Licence inconnue"));
        return CarteIdentiteImageDto.de(images.modifierDescription(id, new ModifierDescriptionImageCommande(type,
                licence, description.source(), description.auteur(), description.albumId())));
    }

    @PUT
    @Path("/{id}/classement")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "classerImage",
            summary = "Modifier les Sections, le Module et les Thèmes d'une Image (son seul propriétaire)")
    @APIResponse(responseCode = "200", description = "Carte d'identité à jour de l'Image",
            content = @Content(mediaType = MediaType.APPLICATION_JSON,
                    schema = @Schema(implementation = CarteIdentiteImageDto.class)))
    public CarteIdentiteImageDto classer(@PathParam("id") UUID id,
            @RequestBody(required = true) ClassementImageDto classement) {
        if (classement == null || classement.sections() == null || classement.themeIds() == null) {
            throw new ErreurMetier(400, "requete.invalide", "Les sections et les thèmes sont obligatoires");
        }
        List<Section> sections = classement.sections().stream()
                .map(valeur -> Section.deValeur(valeur)
                        .orElseThrow(() -> new ErreurMetier(400, "requete.invalide", "Section absente ou inconnue")))
                .toList();
        return CarteIdentiteImageDto.de(images.classer(id,
                new ClasserImageCommande(sections, classement.moduleId(), classement.themeIds())));
    }

    @GET
    @Path("/{id}/sens")
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "listerSensImage",
            summary = "Sens que le propriétaire peut donner à son Image : ceux de son Mot qui lui sont visibles, le Sens"
                    + " actuel compris")
    @APIResponse(responseCode = "200", description = "Sens proposés, « à compléter » d'abord puis par libellé",
            content = @Content(mediaType = MediaType.APPLICATION_JSON,
                    schema = @Schema(type = SchemaType.ARRAY, implementation = SensProposeImageDto.class)))
    public List<SensProposeImageDto> sensProposes(@PathParam("id") UUID id) {
        return images.sensProposes(id).stream().map(SensProposeImageDto::de).toList();
    }

    @PUT
    @Path("/{id}/sens")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "changerSensImage",
            summary = "Changer le Sens d'une Image pour un autre Sens de son Mot (son seul propriétaire), tant qu'elle"
                    + " n'est liée dans aucune Préparation")
    @APIResponse(responseCode = "200", description = "Carte d'identité à jour de l'Image",
            content = @Content(mediaType = MediaType.APPLICATION_JSON,
                    schema = @Schema(implementation = CarteIdentiteImageDto.class)))
    public CarteIdentiteImageDto changerSens(@PathParam("id") UUID id,
            @RequestBody(required = true) SensImageDto sens) {
        if (sens == null || sens.sensId() == null) {
            throw new ErreurMetier(400, "requete.invalide", "Le sens est obligatoire");
        }
        return CarteIdentiteImageDto.de(images.changerSens(id, sens.sensId()));
    }

    @POST
    @Path("/{id}/sens")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "creerSensImage",
            summary = "Créer un Sens (ou réutiliser celui de même libellé) pour le Mot d'une Image et le lui donner (son"
                    + " seul propriétaire), tant qu'elle n'est liée dans aucune Préparation")
    @APIResponse(responseCode = "200", description = "Carte d'identité à jour de l'Image",
            content = @Content(mediaType = MediaType.APPLICATION_JSON,
                    schema = @Schema(implementation = CarteIdentiteImageDto.class)))
    public CarteIdentiteImageDto creerSens(@PathParam("id") UUID id,
            @RequestBody(required = true) NouveauSensImageDto nouveau) {
        if (nouveau == null) {
            throw new ErreurMetier(400, "requete.invalide", "Le corps de la requête est obligatoire");
        }
        CategorieGrammaticale categorie = CategorieGrammaticale.deValeur(nouveau.categorie())
                .orElseThrow(() -> new ErreurMetier(400, "requete.invalide",
                        "Catégorie grammaticale absente ou inconnue"));
        return CarteIdentiteImageDto.de(images.creerSens(id, nouveau.libelle(), categorie));
    }

    @POST
    @Path("/{id}/versement")
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "verserImage",
            summary = "Verser une Image de l'enseignant connecté dans la Banque de l'école (son seul propriétaire) ;"
                    + " sans effet si elle est déjà versée")
    @APIResponse(responseCode = "200", description = "Carte d'identité à jour de l'Image, versée",
            content = @Content(mediaType = MediaType.APPLICATION_JSON,
                    schema = @Schema(implementation = CarteIdentiteImageDto.class)))
    public CarteIdentiteImageDto verser(@PathParam("id") UUID id) {
        return CarteIdentiteImageDto.de(versements.verser(id, acteur()));
    }

    @DELETE
    @Path("/{id}/versement")
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "nePlusVerserImage",
            summary = "Ne plus verser une Image de l'enseignant connecté (son seul propriétaire) : elle redevient"
                    + " privée ; refusé si des collègues la lient, sauf confirmation ; sans effet si elle est privée")
    @APIResponse(responseCode = "200", description = "Carte d'identité à jour de l'Image, privée",
            content = @Content(mediaType = MediaType.APPLICATION_JSON,
                    schema = @Schema(implementation = CarteIdentiteImageDto.class)))
    public CarteIdentiteImageDto nePlusVerser(@PathParam("id") UUID id,
            @Parameter(description = "vrai pour confirmer malgré les collègues qui utilisent l'image")
            @QueryParam("confirme") boolean confirme) {
        return CarteIdentiteImageDto.de(versements.nePlusVerser(id, confirme, acteur()));
    }

    @DELETE
    @Path("/{id}")
    @ResponseStatus(204)
    @Operation(operationId = "supprimerImage",
            summary = "Supprimer une Image de l'enseignant connecté (son seul propriétaire) : effacée si aucun collègue"
                    + " ne la lie, sinon gardée chez eux, marquée retirée de la banque, et collègues notifiés")
    @APIResponse(responseCode = "204", description = "Image supprimée")
    public void supprimer(@PathParam("id") UUID id) {
        suppressions.supprimer(id, acteur());
    }

    @GET
    @Path("/{id}/fichier")
    @Operation(operationId = "fichierImage",
            summary = "Fichier d'une Image que l'enseignant connecté peut consulter (JPEG ou PNG, sans métadonnées)")
    @APIResponse(responseCode = "200", description = "Fichier de l'Image, à la taille demandée",
            content = @Content(mediaType = "image/*", schema = @Schema(type = SchemaType.STRING, format = "binary")))
    public Response fichier(@PathParam("id") UUID id,
            @Parameter(description = "miniature (256 px au plus, pour les listes) ou grande (par défaut)",
                    schema = @Schema(type = SchemaType.STRING, enumeration = { TAILLE_MINIATURE, TAILLE_GRANDE }))
            @QueryParam("taille") String taille,
            @Context Request requete) {
        UsageFichierImage usage = usage(taille);
        FichierImageVue fichier = fichiers.lire(id, enseignantCourant.id(), usage)
                .orElseThrow(() -> new ErreurMetier(404, "ressource.introuvable",
                        "Aucune image consultable ne porte cet identifiant"));
        EntityTag etiquette = new EntityTag(Long.toString(fichier.version()));
        Response.ResponseBuilder inchange = requete.evaluatePreconditions(etiquette);
        Response.ResponseBuilder reponse = inchange != null ? inchange
                : Response.ok(fichier.octets(), fichier.typeMime());
        return reponse.tag(etiquette).header(HttpHeaders.CACHE_CONTROL, CACHE_FICHIER).build();
    }

    /** L'enseignant connecté, propriétaire qui verse (AD-3) : toujours celui du jeton, jamais un paramètre. */
    private Acteur.Proprietaire acteur() {
        UUID enseignantId = enseignantCourant.id();
        if (enseignantId == null) {
            throw new ErreurMetier(401, "authentification.requise", "Enseignant connecté inconnu");
        }
        return new Acteur.Proprietaire(enseignantId);
    }

    /**
     * Entier d'un paramètre de requête, {@code null} s'il est absent : un texte non entier répond
     * {@code 400 requete.invalide}, et non {@code 404} comme le ferait la conversion de JAX-RS.
     */
    private static Integer entier(String saisie, String nom) {
        if (saisie == null) {
            return null;
        }
        try {
            return Integer.valueOf(saisie.strip());
        } catch (NumberFormatException erreur) {
            throw new ErreurMetier(400, "requete.invalide", nom + " doit être un nombre entier");
        }
    }

    /** Album d'origine saisi, {@code null} s'il est vide. */
    private static UUID albumId(String saisie) {
        return uuid(saisie, "album");
    }

    /**
     * Identifiant d'un paramètre, {@code null} s'il est absent ou vide ; un texte qui n'est pas un UUID répond
     * {@code 400 requete.invalide}.
     */
    private static UUID uuid(String saisie, String nom) {
        if (saisie == null || saisie.isBlank()) {
            return null;
        }
        // UUID.fromString accepte des formes abrégées (« 1-2-3-4-5 ») : seule la forme canonique est admise.
        String texte = saisie.strip();
        if (!UUID_CANONIQUE.matcher(texte).matches()) {
            throw new ErreurMetier(400, "requete.invalide", "Identifiant mal formé : " + nom);
        }
        return UUID.fromString(texte);
    }

    /**
     * Valeur d'énumération d'un paramètre, {@code null} s'il est absent ou vide ; une valeur inconnue répond
     * {@code 400 requete.invalide}.
     */
    private static <T> T valeur(String saisie, Function<String, Optional<T>> deValeur, String nom) {
        if (saisie == null || saisie.isBlank()) {
            return null;
        }
        return deValeur.apply(saisie.strip())
                .orElseThrow(() -> new ErreurMetier(400, "requete.invalide", "Valeur inconnue : " + nom));
    }

    private static UsageFichierImage usage(String taille) {
        if (taille == null || taille.equals(TAILLE_GRANDE)) {
            return UsageFichierImage.GRANDE;
        }
        if (taille.equals(TAILLE_MINIATURE)) {
            return UsageFichierImage.MINIATURE;
        }
        throw new ErreurMetier(400, "requete.invalide", "La taille doit valoir miniature ou grande");
    }
}
