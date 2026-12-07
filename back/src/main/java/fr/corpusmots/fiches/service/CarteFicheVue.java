package fr.corpusmots.fiches.service;

import fr.corpusmots.vocabulaire.service.ImageVue;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Carte d'une Fiche : le Mot ({@code forme}, et son {@code article}, {@code null} s'il n'est pas connu) et soit son
 * Image, telle que {@code vocabulaire} l'a calculée pour l'enseignant courant (AD-2, AD-16), soit un cadre vide
 * ({@code image} nul) dont {@code cadreVide} donne la raison. {@code autresImages} : pour une planche de catégorisation
 * seulement, d'autres Images {@code proposable} du Sens retenu, dans le classement de la détection (FR-9), sans l'Image
 * liée, de sorte que la rangée compte {@value Fiches#IMAGES_PAR_RANGEE_PLANCHE} Images au plus ; vide pour les autres
 * Modèles.
 */
public record CarteFicheVue(UUID motPreparationId, String forme, String article, ImageVue image,
        CadreVideFiche cadreVide, List<ImageVue> autresImages) {

    public CarteFicheVue {
        autresImages = autresImages == null ? List.of() : List.copyOf(autresImages);
    }

    /** Carte sans autres Images (Modèles autres que la planche). */
    public CarteFicheVue(UUID motPreparationId, String forme, String article, ImageVue image,
            CadreVideFiche cadreVide) {
        this(motPreparationId, forme, article, image, cadreVide, List.of());
    }

    /** Images de la rangée d'une planche : l'Image liée, s'il y en a une, puis les autres. */
    public List<ImageVue> imagesRangee() {
        if (image == null) {
            return autresImages;
        }
        ArrayList<ImageVue> toutes = new ArrayList<>(autresImages.size() + 1);
        toutes.add(image);
        toutes.addAll(autresImages);
        return List.copyOf(toutes);
    }
}
