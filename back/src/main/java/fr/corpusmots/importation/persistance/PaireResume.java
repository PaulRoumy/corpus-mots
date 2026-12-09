package fr.corpusmots.importation.persistance;

import java.util.UUID;

/**
 * Paire d'un fichier d'Import sans ses octets, pour les listes : Mot proposé, dimensions et état de vérification (écart,
 * type d'Image, Sens choisi : {@code sensId}, ou nouveau Sens par son libellé et sa catégorie, ou aucun) et classement
 * (Album, Module, source, licence ; les Sections et les Thèmes se lisent à part, par
 * {@link ImportPaireRepository#sections} et {@link ImportPaireRepository#themes}), et l'Image créée par sa validation
 * ({@code null} avant).
 */
public record PaireResume(UUID id, UUID fichierId, int ordre, String motPropose, int largeur, int hauteur,
        boolean ecartee, String typeImage, UUID sensId, String nouveauSensLibelle, String nouveauSensCategorie,
        UUID albumId, UUID moduleId, String source, String licence, UUID imageId) {
}
