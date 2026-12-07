package fr.corpusmots.fiches.service;

import jakarta.enterprise.inject.Vetoed;
import java.util.List;
import java.util.UUID;

/**
 * Historique de test dont l'enregistrement échoue toujours (story 4.7), pour vérifier qu'un export déjà généré est rendu
 * quand même. {@code QuarkusMock} exige une instance de la classe du bean ; {@code enregistrer} n'est visible que dans
 * ce paquetage. Écartée des beans : elle hériterait sinon de la portée de {@link HistoriqueFiches}.
 */
@Vetoed
public class HistoriqueEnEchec extends HistoriqueFiches {

    @Override
    void enregistrer(ExportFicheCommande commande, String titreNettoye, String consigneNettoyee,
            String libelleSource, List<UUID> selection) {
        throw new IllegalStateException("Échec simulé de l'enregistrement dans l'historique");
    }
}
