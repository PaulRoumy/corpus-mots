import { HttpErrorResponse, HttpHeaders } from '@angular/common/http';
import { erreurAvecCorpsLu } from './erreur-blob';
import { codeErreur, erreurPassagere, MESSAGES_PAR_CODE, messageErreur } from './message-erreur';

const erreurBlob = (contenu: string, status: number) =>
  new HttpErrorResponse({
    error: new Blob([contenu], { type: 'application/problem+json' }),
    status,
    statusText: 'Erreur',
    url: '/api/fiches/export-word',
  });

describe('erreurAvecCorpsLu', () => {
  it('lit le `code` RFC 9457 d’un corps Blob en JSON', async () => {
    const lue = await erreurAvecCorpsLu(
      erreurBlob(JSON.stringify({ code: 'ressource.introuvable', status: 404 }), 404),
    );
    expect(lue).toBeInstanceOf(HttpErrorResponse);
    expect((lue as HttpErrorResponse).status).toBe(404);
    expect((lue as HttpErrorResponse).url).toBe('/api/fiches/export-word');
    expect(codeErreur(lue)).toBe('ressource.introuvable');
    expect(messageErreur(lue)).toBe(MESSAGES_PAR_CODE['ressource.introuvable']);
    expect(erreurPassagere(lue)).toBe(false);
  });

  it('un Blob qui n’est pas du JSON : aucun code, le statut choisit le message', async () => {
    const lue = await erreurAvecCorpsLu(erreurBlob('<html>Bad Gateway</html>', 502));
    expect(codeErreur(lue)).toBeNull();
    expect(messageErreur(lue)).toBe(MESSAGES_PAR_CODE['erreur.interne']);
    expect(erreurPassagere(lue)).toBe(true);
  });

  it('garde les en-têtes, le statut et son texte', async () => {
    const headers = new HttpHeaders({ 'Content-Type': 'application/problem+json' });
    const lue = (await erreurAvecCorpsLu(
      new HttpErrorResponse({
        error: new Blob([JSON.stringify({ code: 'erreur.interne' })]),
        headers,
        status: 500,
        statusText: 'Internal Server Error',
      }),
    )) as HttpErrorResponse;
    expect(lue.headers.get('Content-Type')).toBe('application/problem+json');
    expect(lue.status).toBe(500);
    expect(lue.statusText).toBe('Internal Server Error');
  });

  it('un Blob vide (502 d’un mandataire) : aucun code, message du statut, passagère', async () => {
    const lue = await erreurAvecCorpsLu(erreurBlob('', 502));
    // HttpErrorResponse ramène un corps vide à `null`.
    expect((lue as HttpErrorResponse).error).toBeNull();
    expect(codeErreur(lue)).toBeNull();
    expect(messageErreur(lue)).toBe(MESSAGES_PAR_CODE['erreur.interne']);
    expect(erreurPassagere(lue)).toBe(true);
  });

  it('un Blob illisible : corps `null`, le statut choisit le message', async () => {
    const illisible = new Blob(['x']);
    vi.spyOn(illisible, 'text').mockRejectedValue(new Error('lecture impossible'));
    const lue = await erreurAvecCorpsLu(
      new HttpErrorResponse({ error: illisible, status: 404, statusText: 'Not Found' }),
    );
    expect(lue).toBeInstanceOf(HttpErrorResponse);
    expect((lue as HttpErrorResponse).error).toBeNull();
    expect(codeErreur(lue)).toBeNull();
    expect(messageErreur(lue)).toBe(MESSAGES_PAR_CODE['ressource.introuvable']);
  });

  it('une erreur sans Blob est rendue telle quelle', async () => {
    const reseau = new HttpErrorResponse({ error: new ProgressEvent('error'), status: 0 });
    expect(await erreurAvecCorpsLu(reseau)).toBe(reseau);
    const json = new HttpErrorResponse({ error: { code: 'erreur.interne' }, status: 500 });
    expect(await erreurAvecCorpsLu(json)).toBe(json);
    const autre = new Error('autre');
    expect(await erreurAvecCorpsLu(autre)).toBe(autre);
  });
});
