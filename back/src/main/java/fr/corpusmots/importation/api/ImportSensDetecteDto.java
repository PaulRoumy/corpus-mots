package fr.corpusmots.importation.api;

import fr.corpusmots.importation.service.ImportSensDetecteVue;
import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** Sens visible du Mot détecté d'une paire d'Import. */
public record ImportSensDetecteDto(
        @Schema(required = true) UUID id,
        @Schema(required = true) String libelle,
        @Schema(description = "Catégorie grammaticale, absente si elle reste à compléter",
                enumeration = { "nom", "verbe", "adjectif", "adverbe", "autre" }) String categorie,
        @Schema(required = true, description = "Vrai pour le Sens par défaut « à compléter »") boolean aCompleter) {

    static ImportSensDetecteDto de(ImportSensDetecteVue vue) {
        return new ImportSensDetecteDto(vue.id(), vue.libelle(), vue.categorie(), vue.aCompleter());
    }
}
