package fr.corpusmots.notifications.service;

/** Type d'une Notification (FR-33). */
public enum TypeNotification {

    /** Une Image que l'enseignant utilise n'est plus dans la Banque : sa propriétaire ne la verse plus. */
    IMAGE_RETIREE("image_retiree"),

    /**
     * Une Image que l'enseignant utilise a été supprimée par sa propriétaire : elle est {@code abandonnee}, gardée dans
     * ses Préparations jusqu'à son dernier lien.
     */
    IMAGE_SUPPRIMEE("image_supprimee");

    private final String valeur;

    TypeNotification(String valeur) {
        this.valeur = valeur;
    }

    /** Valeur stockée en base et exposée par l'API. */
    public String valeur() {
        return valeur;
    }

    /** Type de cette valeur stockée. */
    public static TypeNotification de(String valeur) {
        for (TypeNotification type : values()) {
            if (type.valeur.equals(valeur)) {
                return type;
            }
        }
        throw new IllegalArgumentException("Type de notification inconnu : " + valeur);
    }
}
