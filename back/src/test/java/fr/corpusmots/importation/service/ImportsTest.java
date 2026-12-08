package fr.corpusmots.importation.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Nom affiché et extension d'un fichier déposé. */
class ImportsTest {

    @Test
    void leCheminEstRetireDuNom() {
        assertEquals("a.docx", Imports.nom("C:\\x\\a.docx"));
        assertEquals("a.pptx", Imports.nom("dir/a.pptx"));
        assertEquals("docx", Imports.extension(Imports.nettoyerNom("C:\\x\\a.docx")));
        assertEquals("pptx", Imports.extension(Imports.nettoyerNom("dir/a.pptx")));
    }

    @Test
    void lesCaracteresDeControleEtDeFormatSontRetires() {
        assertEquals("imagier.docx", Imports.nom("ima\u0007gier\u202E.docx\n"));
        assertEquals("docx", Imports.extension(Imports.nettoyerNom("ima\u0007gier\u202E.docx\n")));
    }

    @Test
    void unNomTropLongEstTronqueMaisSonExtensionResteLue() {
        String nom = "a".repeat(295) + ".docx";

        assertTrue(Imports.nom(nom).length() <= Imports.LONGUEUR_NOM_MAX);
        assertEquals("docx", Imports.extension(Imports.nettoyerNom(nom)));
    }

    @Test
    void unNomVideOuBlancDevientFichier() {
        assertEquals(Imports.NOM_PAR_DEFAUT, Imports.nom(null));
        assertEquals(Imports.NOM_PAR_DEFAUT, Imports.nom(""));
        assertEquals(Imports.NOM_PAR_DEFAUT, Imports.nom("   "));
        assertEquals(Imports.NOM_PAR_DEFAUT, Imports.nom("dir/\u202E "));
    }
}
