package fr.corpusmots.importation.service;

import java.util.List;
import java.util.UUID;

/**
 * Valeurs de classement à appliquer en lot aux paires {@code paireIds} d'un brouillon d'Import (story 5.3), telles que
 * reçues : {@link LotImport#completer} les valide après le verrou du brouillon. Un champ {@code null}, une liste vide
 * ou un booléen faux ne change rien : Album ({@code albumId}, ou {@code retirerAlbum}), Module ({@code moduleId}, ou
 * {@code retirerModule}), Thèmes et Sections ajoutés ({@code themeIds}, {@code sections}) ou retirés
 * ({@code retirerThemeIds}, {@code retirerSections}), type d'Image, source ({@code ""} la retire) et licence. Toute
 * liste peut être {@code null} ou contenir {@code null} ; Sections, type et licence sont leurs valeurs d'API.
 */
public record CompletionPairesImportCommande(List<UUID> paireIds, UUID albumId, boolean retirerAlbum, UUID moduleId,
        boolean retirerModule, List<UUID> themeIds, List<UUID> retirerThemeIds, List<String> sections,
        List<String> retirerSections, String typeImage, String source, String licence) {
}
