package fr.corpusmots.fiches.service;

import fr.corpusmots.commun.service.Section;
import fr.corpusmots.vocabulaire.service.CategorieGrammaticale;
import fr.corpusmots.vocabulaire.service.ProvenanceImages;
import java.util.UUID;

/**
 * Filtres d'une Fiche thématique (story 4.6), avec la sémantique de la Banque : provenance obligatoire, Thème, Section
 * et catégorie grammaticale facultatifs ({@code null} : ne filtre pas), combinés en ET.
 */
public record FiltresFiche(ProvenanceImages provenance, UUID themeId, Section section,
        CategorieGrammaticale categorie) {
}
