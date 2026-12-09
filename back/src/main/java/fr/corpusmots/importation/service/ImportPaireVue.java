package fr.corpusmots.importation.service;

import fr.corpusmots.commun.service.Section;
import java.util.List;
import java.util.UUID;

/**
 * Paire image + mot d'un fichier d'Import, sans ses octets : le Mot proposé (vide si aucun texte n'était voisin de
 * l'image), son rang dans le document, les dimensions de l'image réduite, et sa vérification (story 5.2) : écartée ou
 * non, type d'Image, {@code motManquant} (Mot vide une fois normalisé), détection du Mot ({@code null} si le Mot
 * manque), Sens choisi ({@code null} si aucun) et {@code sensAChoisir} (paire non écartée, Mot existant à plusieurs
 * Sens visibles, sans Sens choisi).
 *
 * <p>Classement (story 5.3) : Album ({@code null} si aucun, ou s'il n'existe plus), Module (de même), Thèmes existants
 * par nom, Sections dans l'ordre PS, MS, GS, source et licence ({@code null} si aucune), et {@code albumRequis} (paire
 * non écartée de type {@code image_album} sans Album).
 *
 * <p>Validation (story 5.4) : {@code imageId}, l'Image créée, {@code null} tant que la paire n'est pas validée.
 */
public record ImportPaireVue(UUID id, String motPropose, int ordre, int largeur, int hauteur, boolean ecartee,
        String typeImage, boolean motManquant, ImportDetectionVue detection, ImportSensChoisiVue sensChoisi,
        boolean sensAChoisir, ImportAlbumVue album, ImportModuleVue module, List<ImportThemeVue> themes,
        List<Section> sections, String source, String licence, boolean albumRequis, UUID imageId) {
}
