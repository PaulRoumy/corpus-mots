package fr.corpusmots.importation.service;

import fr.corpusmots.commun.api.ErreurMetier;
import fr.corpusmots.importation.persistance.ImportBrouillon;
import fr.corpusmots.importation.persistance.ImportBrouillonRepository;
import fr.corpusmots.importation.persistance.ImportFichier;
import fr.corpusmots.importation.persistance.ImportFichierRepository;
import fr.corpusmots.importation.persistance.ImportPaire;
import fr.corpusmots.importation.persistance.ImportPaireRepository;
import fr.corpusmots.vocabulaire.service.ImageReduiteVue;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Transactions courtes d'un dépôt dans un brouillon d'Import, appelées par {@link Imports#deposer} avant et après
 * l'extraction et la réduction, qui tournent hors transaction (AD-17).
 */
@ApplicationScoped
public class DepotsImport {

    @Inject
    ImportBrouillonRepository brouillons;

    @Inject
    ImportFichierRepository fichiers;

    @Inject
    ImportPaireRepository paires;

    @Inject
    VerificationImport verification;

    /**
     * Vérifie que le brouillon {@code brouillonId} appartient à l'enseignant et reçoit encore des fichiers, et rend les
     * empreintes des images qu'il garde déjà.
     *
     * @throws ErreurMetier {@code 404 ressource.introuvable} pour le brouillon d'un collègue ou inconnu ;
     *         {@code 409 importation.brouillon_clos} s'il n'est plus {@code en_cours}
     */
    @Transactional
    public Set<String> empreintesSiOuvert(UUID brouillonId, UUID enseignantId) {
        ouvert(brouillons.duProprietaire(brouillonId, enseignantId).orElseThrow(Imports::introuvable));
        return paires.empreintes(brouillonId);
    }

    /**
     * Écrit un fichier déposé et ses paires, sous le verrou du brouillon, au rang de dépôt suivant. Une paire dont
     * l'image est déjà gardée dans le brouillon (déposée entre-temps) n'est pas écrite ; les autres sont numérotées dans
     * l'ordre du document, à partir de 1, et rendues avec leur vérification ({@link VerificationImport}).
     *
     * @throws ErreurMetier comme {@link #empreintesSiOuvert}
     */
    @Transactional
    public ImportFichierVue enregistrer(UUID brouillonId, UUID enseignantId, String nom, String statut,
            String codeProbleme, int imagesIgnorees, List<PaireReduite> extraites) {
        ouvert(brouillons.verrouille(brouillonId, enseignantId).orElseThrow(Imports::introuvable));
        Set<String> gardees = paires.empreintes(brouillonId);
        ImportFichier fichier = ImportFichier.nouveau(fichiers.nouvelIdentifiant(), brouillonId, nom,
                fichiers.prochainOrdre(brouillonId), statut, codeProbleme, imagesIgnorees);
        fichiers.persist(fichier);
        // Le fichier d'abord : ses paires le référencent par clé étrangère.
        fichiers.flush();
        int ordre = 0;
        for (PaireReduite extraite : extraites) {
            if (!gardees.add(extraite.empreinte())) {
                continue;
            }
            ImageReduiteVue image = extraite.image();
            ordre++;
            paires.persist(ImportPaire.nouvelle(paires.nouvelIdentifiant(), fichier.id(), ordre,
                    extraite.motPropose(), new ImportPaire.Image(image.octets(), image.miniature(), image.typeMime(),
                            image.largeur(), image.hauteur()), extraite.empreinte()));
        }
        paires.flush();
        brouillons.toucher(brouillonId);
        List<ImportPaireVue> vues = ordre == 0 ? List.of() : verification.vues(paires.resumes(List.of(fichier.id())));
        return new ImportFichierVue(fichier.id(), fichier.nom(), fichier.ordre(), fichier.statut(),
                fichier.codeProbleme(), fichier.imagesIgnorees(), List.copyOf(vues));
    }

    static void ouvert(ImportBrouillon brouillon) {
        if (!brouillon.enCours()) {
            throw new ErreurMetier(409, Imports.CODE_BROUILLON_CLOS, "Ce brouillon d'import est clos");
        }
    }
}
