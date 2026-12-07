package fr.corpusmots.fiches.api;

import fr.corpusmots.commun.api.ErreurMetier;
import fr.corpusmots.commun.service.Section;
import fr.corpusmots.fiches.service.ApercuFicheCommande;
import fr.corpusmots.fiches.service.EcritureFiche;
import fr.corpusmots.fiches.service.ExportFicheCommande;
import fr.corpusmots.fiches.service.FichierFicheVue;
import fr.corpusmots.fiches.service.FiltresFiche;
import fr.corpusmots.fiches.service.Fiches;
import fr.corpusmots.fiches.service.HistoriqueFiches;
import fr.corpusmots.fiches.service.ModeleFiche;
import fr.corpusmots.fiches.service.TriFiche;
import fr.corpusmots.vocabulaire.service.CategorieGrammaticale;
import fr.corpusmots.vocabulaire.service.ProvenanceImages;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.List;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.RequestBody;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;

/**
 * Fiches de l'enseignant connecté (stories 4.1, 4.3, 4.4, 4.5 et 4.6), depuis une Préparation, des filtres de
 * Banque (Fiche thématique) ou une sélection d'Images. L'Aperçu est calculé à chaque appel et l'export
 * généré à la demande, jamais stocké (AD-12) ; la Préparation d'un collègue répond
 * {@code 404 ressource.introuvable}, comme un identifiant inexistant. Chaque export réussi laisse sa source et ses
 * réglages dans l'historique de l'enseignant, que {@code GET /fiches} rend (story 4.7).
 */
@Path("/fiches")
@Produces(MediaType.APPLICATION_JSON)
public class FichesResource {

    @Inject
    Fiches fiches;

    @Inject
    HistoriqueFiches historique;

    @GET
    @Operation(operationId = "historiqueFiches",
            summary = "Historique des Fiches de l'enseignant connecté : les " + HistoriqueFiches.TAILLE_HISTORIQUE
                    + " plus récentes, de la plus récente à la plus ancienne, avec leur source et leurs réglages, de quoi les refaire ; jamais le fichier. Un"
                    + " export identique au plus récent (même source, mêmes réglages, quel que soit le format) remet"
                    + " seulement sa date à jour ; vide si l'enseignant n'a encore rien exporté")
    @APIResponse(responseCode = "200", description = "Fiches de l'historique, la plus récente d'abord ; "
            + HistoriqueFiches.TAILLE_HISTORIQUE + " au plus",
            content = @Content(mediaType = MediaType.APPLICATION_JSON,
                    schema = @Schema(type = SchemaType.ARRAY, implementation = FicheHistoriqueDto.class)))
    public List<FicheHistoriqueDto> historique() {
        return historique.recentes().stream().map(FicheHistoriqueDto::de).toList();
    }

    @POST
    @Path("/apercu")
    @Consumes(MediaType.APPLICATION_JSON)
    @Operation(operationId = "apercuFiche",
            summary = "Aperçu d'une Fiche (cartes, liste illustrée, fiche d'activité ou planche de catégorisation)"
                    + " depuis une Préparation de l'enseignant connecté, des filtres de Banque (Fiche thématique, 100"
                    + " Images au plus) ou une sélection d'Images de la Banque, Images proposables seulement pour ces"
                    + " deux sources : mêmes cartes, même ordre, mêmes pages et"
                    + " mêmes crédits que les exports ; rien n'est stocké")
    public ApercuFicheResultatDto apercu(@RequestBody(required = true) ApercuFicheDto apercu) {
        if (apercu == null) {
            throw new ErreurMetier(400, "requete.invalide", "Le corps de la requête est obligatoire");
        }
        return ApercuFicheResultatDto.de(fiches.apercu(
                new ApercuFicheCommande(apercu.preparationId(), filtres(apercu.filtres()), apercu.imageIds(),
                        tri(apercu.tri()), modele(apercu.modele()), apercu.cartesParPage(), apercu.motsExclus())));
    }

    @POST
    @Path("/export-word")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(FichierFicheVue.TYPE_DOCX)
    @Operation(operationId = "exporterFicheWord",
            summary = "Export Word (.docx éditable) d'une Fiche (cartes, liste illustrée, fiche d'activité ou planche"
                    + " de catégorisation) depuis une Préparation, des filtres ou une sélection (voir apercuFiche) :"
                    + " la composition de l'Aperçu, polices intégrées, crédits de toutes les Images en pied de page ;"
                    + " généré à la demande, jamais stocké ; la source et les réglages d'un export réussi entrent dans"
                    + " l'historique (voir historiqueFiches)")
    @APIResponse(responseCode = "200", description = "Fichier .docx, en pièce jointe nommée d'après le titre",
            content = @Content(mediaType = FichierFicheVue.TYPE_DOCX, schema = @Schema(type = SchemaType.STRING, format = "binary")))
    public Response exporterWord(@RequestBody(required = true) ExportFicheDto export) {
        return fichier(fiches.exporterWord(commande(export)));
    }

    @POST
    @Path("/export-powerpoint")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(FichierFicheVue.TYPE_PPTX)
    @Operation(operationId = "exporterFichePowerPoint",
            summary = "Export PowerPoint (.pptx éditable, 16:9) d'une Fiche depuis une Préparation, des filtres"
                    + " ou une sélection (voir apercuFiche) : une diapositive de titre, puis selon le Modèle (cartes :"
                    + " une carte par diapositive ; liste illustrée : une page par diapositive ; fiche d'activité : une"
                    + " page par diapositive, la consigne en haut ; planche de catégorisation : une page de rangées par"
                    + " diapositive), une diapositive finale de crédits, polices intégrées ; généré à la demande, jamais"
                    + " stocké ; la source et les réglages d'un export réussi entrent dans l'historique (voir"
                    + " historiqueFiches)")
    @APIResponse(responseCode = "200", description = "Fichier .pptx, en pièce jointe nommée d'après le titre",
            content = @Content(mediaType = FichierFicheVue.TYPE_PPTX, schema = @Schema(type = SchemaType.STRING, format = "binary")))
    public Response exporterPowerPoint(@RequestBody(required = true) ExportFicheDto export) {
        return fichier(fiches.exporterPowerPoint(commande(export)));
    }

    /** Commande d'export, commune à Word et PowerPoint. */
    private static ExportFicheCommande commande(ExportFicheDto export) {
        if (export == null) {
            throw new ErreurMetier(400, "requete.invalide", "Le corps de la requête est obligatoire");
        }
        // Écritures absentes : refusées par le service, seul à le vérifier.
        List<EcritureFiche> ecritures = export.ecritures() == null ? null : export.ecritures().stream()
                .map(valeur -> EcritureFiche.deValeur(valeur).orElseThrow(() -> new ErreurMetier(400,
                        "requete.invalide", "Une écriture doit valoir capitales, script, cursive ou arial")))
                .toList();
        return new ExportFicheCommande(
                new ApercuFicheCommande(export.preparationId(), filtres(export.filtres()), export.imageIds(),
                        tri(export.tri()), modele(export.modele()), export.cartesParPage(), export.motsExclus()),
                export.titre(), ecritures, export.afficherArticle(), export.consigne());
    }

    private static Response fichier(FichierFicheVue fichier) {
        return Response.ok(fichier.octets(), fichier.typeMime())
                .header(HttpHeaders.CONTENT_DISPOSITION, contentDisposition(fichier.nomFichier()))
                .build();
    }

    /**
     * Filtres d'une Fiche thématique : absents, {@code null} ; provenance absente ou inconnue, Section ou catégorie
     * inconnue refusées ({@code 400 requete.invalide}).
     */
    private static FiltresFiche filtres(FiltresFicheDto filtres) {
        if (filtres == null) {
            return null;
        }
        ProvenanceImages provenance = ProvenanceImages.deValeur(filtres.provenance())
                .orElseThrow(() -> new ErreurMetier(400, "requete.invalide",
                        "La provenance doit valoir mes-mots, banque ou tout"));
        Section section = filtres.section() == null ? null : Section.deValeur(filtres.section())
                .orElseThrow(() -> new ErreurMetier(400, "requete.invalide", "La section doit valoir ps, ms ou gs"));
        CategorieGrammaticale categorie = filtres.categorie() == null ? null
                : CategorieGrammaticale.deValeur(filtres.categorie())
                        .orElseThrow(() -> new ErreurMetier(400, "requete.invalide",
                                "La catégorie doit valoir nom, verbe, adjectif, adverbe ou autre"));
        return new FiltresFiche(provenance, filtres.themeId(), section, categorie);
    }

    private static TriFiche tri(String valeur) {
        return TriFiche.deValeur(valeur).orElseThrow(() -> new ErreurMetier(400, "requete.invalide",
                "Le tri doit valoir saisie, alphabetique ou categorie"));
    }

    /**
     * Modèle de la Fiche : absent, les cartes ; toute autre valeur que {@code cartes}, {@code liste},
     * {@code activite} ou {@code planche} est refusée.
     */
    private static ModeleFiche modele(String valeur) {
        if (valeur == null) {
            return ModeleFiche.CARTES;
        }
        return ModeleFiche.deValeur(valeur).orElseThrow(() -> new ErreurMetier(400, "requete.invalide",
                "Le modèle doit valoir cartes, liste, activite ou planche"));
    }

    /**
     * {@code Content-Disposition} d'une pièce jointe (RFC 6266) : {@code filename} en ASCII (accents retirés, autre
     * caractère remplacé par {@code _}) pour les anciens clients, {@code filename*} en UTF-8 (RFC 5987) pour les autres.
     */
    static String contentDisposition(String nom) {
        String ascii = Normalizer.normalize(nom, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .replaceAll("[^\\x20-\\x7E]", "_").replace("\\", "_").replace("\"", "_");
        String encode = URLEncoder.encode(nom, StandardCharsets.UTF_8).replace("+", "%20");
        return "attachment; filename=\"" + ascii + "\"; filename*=UTF-8''" + encode;
    }
}
