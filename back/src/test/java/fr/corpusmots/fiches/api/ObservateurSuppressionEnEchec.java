package fr.corpusmots.fiches.api;

import fr.corpusmots.preparations.service.PreparationSupprimee;
import fr.corpusmots.referentiels.service.ThemeSupprime;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.interceptor.Interceptor;

/**
 * Observateur de test de {@link PreparationSupprimee} et de {@link ThemeSupprime} (story 4.7) : appelé après les
 * observateurs de l'application, il échoue quand {@link #echouer} est vrai, pour vérifier que la suppression et le
 * marquage des Fiches sont annulés ensemble (AD-15).
 */
@ApplicationScoped
public class ObservateurSuppressionEnEchec {

    static volatile boolean echouer;

    void preparationSupprimee(
            @Observes @Priority(Interceptor.Priority.APPLICATION + 1000) PreparationSupprimee suppression) {
        echouerSiDemande();
    }

    void themeSupprime(@Observes @Priority(Interceptor.Priority.APPLICATION + 1000) ThemeSupprime suppression) {
        echouerSiDemande();
    }

    private static void echouerSiDemande() {
        if (echouer) {
            throw new IllegalStateException("Échec simulé après le marquage des Fiches");
        }
    }
}
