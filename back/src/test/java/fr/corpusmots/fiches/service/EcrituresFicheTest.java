package fr.corpusmots.fiches.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Version Java de {@code texteEcriture} : mêmes cas que {@code ecritures-fiche.spec.ts} (story 4.3). */
class EcrituresFicheTest {

    @Test
    void articleLeLoupLArbreAccoleFourSansArticle() {
        assertEquals("le loup", EcrituresFiche.texte("loup", "le", EcritureFiche.SCRIPT, true));
        assertEquals("l'arbre", EcrituresFiche.texte("arbre", "l'", EcritureFiche.SCRIPT, true));
        assertEquals("four", EcrituresFiche.texte("four", null, EcritureFiche.SCRIPT, true));
        assertEquals("four", EcrituresFiche.texte("four", null, EcritureFiche.CURSIVE, true));
    }

    @Test
    void articleDesactiveLaFormeSeule() {
        assertEquals("loup", EcrituresFiche.texte("loup", "le", EcritureFiche.SCRIPT, false));
    }

    @Test
    void capitalesEnMajusculesFrancaises() {
        assertEquals("L'ARBRE", EcrituresFiche.texte("arbre", "l'", EcritureFiche.CAPITALES, true));
        assertEquals("LE LOUP", EcrituresFiche.texte("loup", "le", EcritureFiche.CAPITALES, true));
        assertEquals("ÉTÉ", EcrituresFiche.texte("été", null, EcritureFiche.CAPITALES, false));
    }

    @Test
    void apostropheTypographiqueAccoleeAussi() {
        assertEquals("l’arbre", EcrituresFiche.texte("arbre", "l’", EcritureFiche.ARIAL, true));
    }

    @Test
    void lOrdreEstToujoursCapitalesScriptCursiveArialSansDoublon() {
        assertEquals(List.of(EcritureFiche.CAPITALES, EcritureFiche.SCRIPT, EcritureFiche.CURSIVE, EcritureFiche.ARIAL),
                EcrituresFiche.ordonnees(List.of(EcritureFiche.ARIAL, EcritureFiche.CURSIVE, EcritureFiche.SCRIPT,
                        EcritureFiche.CAPITALES, EcritureFiche.ARIAL)));
        assertEquals(List.of(), EcrituresFiche.ordonnees(List.of()));
    }

    @Test
    void lesValeursSontCellesDuFront() {
        assertEquals(List.of("capitales", "script", "cursive", "arial"),
                List.of(EcritureFiche.values()).stream().map(EcritureFiche::valeur).toList());
    }
}
