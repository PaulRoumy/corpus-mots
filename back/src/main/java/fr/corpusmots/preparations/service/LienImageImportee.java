package fr.corpusmots.preparations.service;

import java.util.Locale;

/**
 * Sort, dans la Préparation choisie, de l'Image créée par la validation d'une paire d'Import (story 5.4) :
 * {@code liee} au Mot de la Préparation, ou {@code non_liee} parce que ce Mot y est déjà illustré par une autre Image
 * ou y retient un autre Sens ; l'Image reste alors dans Mes mots.
 */
public enum LienImageImportee {
    LIEE,
    NON_LIEE;

    public String valeur() {
        return name().toLowerCase(Locale.ROOT);
    }
}
