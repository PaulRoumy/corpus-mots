package fr.corpusmots.importation.service;

import fr.corpusmots.commun.api.ErreurMetier;
import fr.corpusmots.vocabulaire.service.ImageReduiteVue;
import fr.corpusmots.vocabulaire.service.ReductionImages;
import fr.corpusmots.vocabulaire.service.TypeImage;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.util.UUID;

/**
 * Validation d'un brouillon d'Import, paire par paire (FR-25, AD-11, AD-17, story 5.4) : une requête et une transaction
 * par paire ({@link EcrituresValidationImport}), pour qu'un échec n'annule pas les paires déjà créées. Une image
 * d'album est réduite à nouveau par {@link ReductionImages} ({@value ReductionImages#COTE_MAX_ALBUM} px au plus), hors
 * de toute transaction (AD-15) : une première transaction vérifie la paire et rend ses octets sans rien écrire, la
 * suivante écrit.
 */
@ApplicationScoped
public class ValidationImport {

    public static final String CODE_PAIRE_BLOQUANTE = "importation.paire_bloquante";
    public static final String CODE_PAIRE_MODIFIEE = "importation.paire_modifiee";

    /** Raisons d'une paire bloquante, dans l'ordre où elles sont vérifiées. */
    public static final String RAISON_ECARTEE = "ecartee";
    public static final String RAISON_MOT_MANQUANT = "mot_manquant";
    public static final String RAISON_MOT_INVALIDE = "mot_invalide";
    public static final String RAISON_SENS_A_CHOISIR = "sens_a_choisir";
    public static final String RAISON_ALBUM_REQUIS = "album_requis";

    /** Transactions d'une validation : la paire peut devenir image d'album entre deux (lot concurrent). */
    private static final int ESSAIS = 3;

    @Inject
    EcrituresValidationImport ecritures;

    @Inject
    ReductionImages reduction;

    /**
     * Valide la paire {@code paireId} du brouillon {@code brouillonId} de l'enseignant connecté : voir
     * {@link EcrituresValidationImport#valider}.
     *
     * @param preparationId Préparation de l'enseignant où lier l'Image, {@code null} : aucune
     * @throws ErreurMetier comme {@link EcrituresValidationImport#valider} ; {@code 409 importation.paire_modifiee} si
     *         la validation n'aboutit pas après {@value #ESSAIS} transactions (garde-fou)
     */
    public ValidationPaireImportVue valider(UUID brouillonId, UUID paireId, UUID preparationId) {
        ImageReduiteVue reduiteAlbum = null;
        for (int essai = 0; essai < ESSAIS; essai++) {
            EcrituresValidationImport.Resultat resultat = ecritures.valider(brouillonId, paireId, preparationId,
                    reduiteAlbum);
            if (resultat.validation() != null) {
                return resultat.validation();
            }
            reduiteAlbum = reduction.reduire(resultat.octetsAReduire(), TypeImage.IMAGE_ALBUM);
        }
        // Garde-fou non testé : dès le deuxième essai, le fichier réduit est fourni et la transaction écrit.
        throw new ErreurMetier(409, CODE_PAIRE_MODIFIEE, "La paire a changé pendant sa validation : réessayez");
    }
}
