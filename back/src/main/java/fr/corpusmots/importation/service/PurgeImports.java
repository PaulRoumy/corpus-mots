package fr.corpusmots.importation.service;

import fr.corpusmots.importation.persistance.ImportBrouillonRepository;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.jboss.logging.Logger;

/**
 * Purge des brouillons d'Import clos (FR-26, AD-11, story 5.4) : chaque nuit, les brouillons {@code valide} ou
 * {@code abandonne} clos depuis plus de {@value #JOURS_CONSERVATION} jours sont supprimés avec leurs fichiers et leurs
 * paires, octets compris (cascade en base). Aucune Image n'est touchée : elles appartiennent à {@code vocabulaire}.
 */
@ApplicationScoped
public class PurgeImports {

    /** Durée de conservation d'un brouillon après sa validation ou son abandon. */
    public static final int JOURS_CONSERVATION = 30;

    private static final Logger LOG = Logger.getLogger(PurgeImports.class);

    @Inject
    ImportBrouillonRepository brouillons;

    /**
     * Supprime les brouillons clos depuis plus de {@value #JOURS_CONSERVATION} jours ; tâche quotidienne, à 3 h 30,
     * heure de Paris.
     */
    @Scheduled(identity = "purge-brouillons-import", cron = "0 30 3 * * ?", timeZone = "Europe/Paris",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    @Transactional
    public void purger() {
        int supprimes = brouillons.purgerClos(JOURS_CONSERVATION);
        LOG.infof("Purge des brouillons d'import clos depuis plus de %d jours : %d supprimés", JOURS_CONSERVATION,
                supprimes);
    }
}
