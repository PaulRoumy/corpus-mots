import { HttpErrorResponse } from '@angular/common/http';

/**
 * Erreur d'une requête générée en `responseType: 'blob'` (téléchargement d'un fichier) : son corps RFC 9457 arrive en
 * `Blob`, que `codeErreur` ne sait pas lire. Renvoie la même erreur avec le corps lu en texte, que `codeErreur` relit en
 * JSON ; un corps illisible devient `null`. Toute autre erreur est rendue telle quelle.
 */
export async function erreurAvecCorpsLu(erreur: unknown): Promise<unknown> {
  if (!(erreur instanceof HttpErrorResponse) || !(erreur.error instanceof Blob)) {
    return erreur;
  }
  let corps: string | null;
  try {
    corps = await erreur.error.text();
  } catch {
    corps = null;
  }
  return new HttpErrorResponse({
    error: corps,
    headers: erreur.headers,
    status: erreur.status,
    statusText: erreur.statusText,
    url: erreur.url ?? undefined,
  });
}
