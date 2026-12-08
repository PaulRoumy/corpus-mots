package fr.corpusmots.importation.api;

import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.jboss.resteasy.reactive.PartType;
import org.jboss.resteasy.reactive.RestForm;
import org.jboss.resteasy.reactive.multipart.FileUpload;

/** Formulaire {@code multipart/form-data} du dépôt d'un fichier dans un brouillon d'Import : un seul fichier. */
public class ImportDepotDto {

    @RestForm
    @PartType(MediaType.APPLICATION_OCTET_STREAM)
    @Schema(required = true, type = SchemaType.STRING, format = "binary",
            description = "Fichier .docx ou .pptx, 20 Mo au plus ; son nom, extension comprise, est gardé")
    public FileUpload fichier;
}
