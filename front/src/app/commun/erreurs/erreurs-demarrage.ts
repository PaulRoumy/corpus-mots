import { HttpErrorResponse } from '@angular/common/http';

/*
 * Ce dont le démarrage a besoin pour les erreurs (compte courant, coquille), à part de la table des messages
 * (`message-erreur.ts`, qui le réexporte) : le découpage du build se fait par fichier, et la table reste ainsi hors du
 * paquet initial.
 */

/** Échec du chargement de `GET /api/mon-compte` autre qu'un compte inactif (page sans coquille). */
export const MESSAGE_COMPTE_NON_CHARGE = "Votre compte n'a pas pu être chargé. Rechargez la page.";

/** Compte inconnu ou inactif (`compte.inconnu_ou_inactif`) : page sans coquille. */
export const MESSAGE_COMPTE_INACTIF =
  "Votre compte n'est pas actif. Adressez-vous à l'administrateur de l'école.";

/** `code` du corps RFC 9457 d'une réponse HTTP en erreur, ou `null` s'il n'y en a pas. */
export function codeErreur(erreur: unknown): string | null {
  if (!(erreur instanceof HttpErrorResponse)) {
    return null;
  }
  const corps = corpsJson(erreur.error);
  return typeof corps === 'object' &&
    corps !== null &&
    'code' in corps &&
    typeof corps.code === 'string'
    ? corps.code
    : null;
}

/**
 * Les opérations sans corps de réponse (`204`) sont générées en `responseType: 'text'` : leur erreur RFC 9457 arrive
 * alors en texte JSON, à relire.
 */
function corpsJson(corps: unknown): unknown {
  if (typeof corps !== 'string') {
    return corps;
  }
  try {
    return JSON.parse(corps) as unknown;
  } catch {
    return null;
  }
}
