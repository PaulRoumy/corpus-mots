package fr.corpusmots.fiches.api;

import fr.corpusmots.fiches.service.ApercuFicheVue;
import java.util.List;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * Aperçu d'une Fiche, cartes, liste illustrée ou planche de catégorisation (une carte par ligne ou par rangée), ou
 * fiche d'activité : même composition que les exports, rien n'est stocké.
 */
public record ApercuFicheResultatDto(
        @Schema(required = true, description = "Titre prérempli : le titre de l'Album") String titre,
        @Schema(required = true, description = "Tous les Mots de la Préparation, dans l'ordre de saisie")
        List<MotFicheDto> mots,
        @Schema(required = true, description = "Pages de la Fiche ; vide si aucun Mot n'est retenu")
        List<PageFicheDto> pages,
        @Schema(required = true, description = "Nombre de cartes (ou de lignes de liste illustrée, ou de rangées de"
                + " planche) dont l'Image liée est supprimée, en cadre vide ; dans une planche, une Image liée"
                + " supprimée est comptée même quand d'autres Images remplissent sa rangée")
        int nombreImagesSupprimees,
        @Schema(required = true, description = "Mentions de crédits des Images des cartes (ou lignes, ou rangées)"
                + " retenues, autres Images d'une planche comprises, dans l'ordre d'affichage ; les mêmes que le pied"
                + " de page de l'export Word")
        List<String> credits) {

    static ApercuFicheResultatDto de(ApercuFicheVue vue) {
        return new ApercuFicheResultatDto(vue.titre(), vue.mots().stream().map(MotFicheDto::de).toList(),
                vue.pages().stream().map(PageFicheDto::de).toList(), vue.nombreImagesSupprimees(), vue.credits());
    }
}
