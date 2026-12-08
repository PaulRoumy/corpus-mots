package fr.corpusmots.importation.service;

import java.util.UUID;

/**
 * Paire image + mot d'un fichier d'Import, sans ses octets : le Mot proposé (vide si aucun texte n'était voisin de
 * l'image), son rang dans le document, les dimensions de l'image réduite, et sa vérification (story 5.2) : écartée ou
 * non, type d'Image, {@code motManquant} (Mot vide une fois normalisé), détection du Mot ({@code null} si le Mot
 * manque), Sens choisi ({@code null} si aucun) et {@code sensAChoisir} (paire non écartée, Mot existant à plusieurs
 * Sens visibles, sans Sens choisi).
 */
public record ImportPaireVue(UUID id, String motPropose, int ordre, int largeur, int hauteur, boolean ecartee,
        String typeImage, boolean motManquant, ImportDetectionVue detection, ImportSensChoisiVue sensChoisi,
        boolean sensAChoisir) {
}
