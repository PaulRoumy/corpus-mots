package fr.corpusmots.fiches.service;

import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Version Java de {@code texteEcriture} ({@code front/src/app/fiches/generation/ecritures-fiche.ts}) : les lignes d'une
 * carte exportée sont exactement celles de l'Aperçu. Logique pure.
 */
public final class EcrituresFiche {

    private EcrituresFiche() {
    }

    /**
     * Texte d'une ligne : la forme, précédée de l'article s'il est demandé et connu ({@code l'} accolé, les autres suivis
     * d'une espace), en majuscules françaises pour les capitales.
     */
    public static String texte(String forme, String article, EcritureFiche ecriture, boolean afficherArticle) {
        String texte = forme;
        if (afficherArticle && article != null && !article.isEmpty()) {
            texte = article.endsWith("'") || article.endsWith("’") ? article + forme : article + " " + forme;
        }
        return ecriture == EcritureFiche.CAPITALES ? texte.toUpperCase(Locale.FRENCH) : texte;
    }

    /** Écritures sans doublon, dans l'ordre fixe capitales, script, cursive, Arial, quel que soit l'ordre reçu. */
    public static List<EcritureFiche> ordonnees(Collection<EcritureFiche> ecritures) {
        EnumSet<EcritureFiche> cochees = EnumSet.noneOf(EcritureFiche.class);
        ecritures.stream().filter(Objects::nonNull).forEach(cochees::add);
        return List.copyOf(cochees);
    }
}
