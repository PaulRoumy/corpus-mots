package fr.corpusmots.importation.api;

import fr.corpusmots.importation.service.ImportEnCoursVue;
import java.util.List;
import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** Brouillon d'Import en cours de l'enseignant connecté, résumé pour la carte « Import en cours » de l'accueil. */
public record ImportEnCoursDto(
        @Schema(required = true) UUID id,
        @Schema(required = true, description = "Noms des fichiers déposés, dans l'ordre de dépôt") List<String> fichiers,
        @Schema(required = true, description = "Paires à vérifier : ni écartées ni déjà validées") long pairesAVerifier) {

    static ImportEnCoursDto de(ImportEnCoursVue vue) {
        return new ImportEnCoursDto(vue.id(), vue.fichiers(), vue.pairesAVerifier());
    }
}
