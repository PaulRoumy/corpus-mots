package fr.corpusmots.fiches.service;

import java.util.List;

/** Page d'une Fiche, numérotée à partir de 1, avec ses cartes dans l'ordre du tri. */
public record PageFicheVue(int numero, List<CarteFicheVue> cartes) {
}
