package fr.corpusmots.importation.service;

import fr.corpusmots.vocabulaire.service.ImageReduiteVue;

/**
 * Paire prête à écrire : le Mot proposé, l'image réduite par {@code ReductionImages} et l'empreinte SHA-256
 * (hexadécimale) des octets d'origine.
 */
public record PaireReduite(String motPropose, ImageReduiteVue image, String empreinte) {
}
