import { HttpInterceptorFn } from '@angular/common/http';
import { estUnAppelApi } from '../authentification/jeton-interceptor';
import { ecrituresApi, HORS_GESTE } from './geste-suivant';

/** Méthodes HTTP qui modifient des données. */
const METHODES_ECRITURE = new Set(['POST', 'PUT', 'PATCH', 'DELETE']);

/**
 * Geste suivant de l'enseignant (UX-DR-13, story 3.7) : toute requête vers l'API qui modifie des données est
 * signalée par `ecrituresApi`, auquel le Bandeau « Annuler » s'abonne pour fermer, sans annuler, celui d'un geste en lot. L'opération inverse lancée par « Annuler » part après la
 * fermeture du bandeau, qui ne la compte donc pas. Une requête marquée `HORS_GESTE` (marquer lues les Notifications)
 * n'est pas un geste et ne compte pas. Un bandeau de geste unitaire garde ses 8 s.
 */
export const bandeauLotInterceptor: HttpInterceptorFn = (requete, suivant) => {
  if (
    METHODES_ECRITURE.has(requete.method) &&
    estUnAppelApi(requete) &&
    !requete.context.get(HORS_GESTE)
  ) {
    ecrituresApi.next();
  }
  return suivant(requete);
};
