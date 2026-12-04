package fr.corpusmots.fiches.service;

/**
 * Fichier d'une Fiche exportée, généré à la demande et jamais stocké (AD-12) : son nom (titre nettoyé, ou
 * {@code fiche} ; extension comprise), son type et ses octets.
 */
public record FichierFicheVue(String nomFichier, String typeMime, byte[] octets) {

    /** Type MIME d'un .docx. */
    public static final String TYPE_DOCX =
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document";

    /** Type MIME d'un .pptx. */
    public static final String TYPE_PPTX =
            "application/vnd.openxmlformats-officedocument.presentationml.presentation";
}
