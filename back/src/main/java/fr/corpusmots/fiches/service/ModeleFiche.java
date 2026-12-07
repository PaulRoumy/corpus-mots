package fr.corpusmots.fiches.service;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * Modèle d'une Fiche (story 4.5) : {@code cartes} (une Image grande par carte, le Mot dessous, un nombre de cartes par
 * page au choix), {@code liste} (liste illustrée : une ligne par Mot, petite Image à gauche et Écritures à droite,
 * {@value Fiches#LIGNES_PAR_PAGE_LISTE} lignes par page) ou {@code activite} (fiche d'activité : sur chaque page, un
 * bandeau encadré qui porte la consigne, puis les cartes de la page en grille, composées comme pour {@code cartes}) ou
 * {@code planche} (planche de catégorisation : une rangée par Mot, {@value Fiches#LIGNES_PAR_PAGE_PLANCHE} par page, le
 * Mot dans les Écritures puis {@value Fiches#IMAGES_PAR_RANGEE_PLANCHE} Images au plus, la liée puis d'autres Images
 * proposables du Sens retenu, sans texte sous les Images). Même valeur dans l'API et dans le front.
 */
public enum ModeleFiche {
    CARTES,
    LISTE,
    ACTIVITE,
    PLANCHE;

    public String valeur() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Modèle de valeur {@code valeur}, vide pour toute autre chaîne ou {@code null}. */
    public static Optional<ModeleFiche> deValeur(String valeur) {
        return Arrays.stream(values()).filter(modele -> modele.valeur().equals(valeur)).findFirst();
    }
}
