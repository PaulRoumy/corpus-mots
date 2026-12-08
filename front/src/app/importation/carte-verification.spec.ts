import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ImportPaireDto } from '../api/models/import-paire-dto';
import { provideIcones } from '../commun/icones';
import { AUCUN_MOT_PROPOSE, CarteVerification } from './carte-verification';

const BROUILLON = '0190f0a0-0000-7000-8000-0000000b0001';
const PAIRE: ImportPaireDto = {
  id: '0190f0a0-0000-7000-8000-000000000a01',
  motPropose: 'citrouille',
  ordre: 1,
  largeur: 200,
  hauteur: 150,
  ecartee: false,
  typeImage: 'inconnu',
  motManquant: false,
  sensAChoisir: false,
};
const URL_MINIATURE = `/api/imports/${BROUILLON}/paires/${PAIRE.id}/fichier`;

describe('Carte de vérification d’Import', () => {
  let fixture: ComponentFixture<CarteVerification>;
  let serveur: HttpTestingController;
  const original = { creer: URL.createObjectURL, revoquer: URL.revokeObjectURL };

  const tour = () => new Promise((fin) => setTimeout(fin));
  async function stabiliser() {
    await tour();
    await fixture.whenStable();
    await tour();
  }

  beforeEach(() => {
    URL.createObjectURL = vi.fn(() => 'blob:http://localhost/miniature');
    URL.revokeObjectURL = vi.fn();
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideIcones()],
    });
    serveur = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    serveur.verify();
    URL.createObjectURL = original.creer;
    URL.revokeObjectURL = original.revoquer;
  });

  async function monter(paire: ImportPaireDto = PAIRE) {
    fixture = TestBed.createComponent(CarteVerification);
    fixture.componentRef.setInput('brouillonId', BROUILLON);
    fixture.componentRef.setInput('paire', paire);
    fixture.componentRef.setInput('nomFichier', 'Imagier automne.docx');
    await stabiliser();
  }

  const racine = () => fixture.nativeElement as HTMLElement;
  const texte = (selecteur: string) =>
    racine().querySelector(selecteur)?.textContent?.replace(/\s+/g, ' ').trim();

  it('miniature par le client généré, Mot proposé, fichier d’origine', async () => {
    await monter();

    const requete = serveur.expectOne((r) => r.url === URL_MINIATURE);
    expect(requete.request.params.get('taille')).toBe('miniature');
    requete.flush(new Blob(['png']));
    await stabiliser();

    const image = racine().querySelector('img')!;
    expect(image.getAttribute('src')).toBe('blob:http://localhost/miniature');
    expect(image.getAttribute('alt')).toBe('Image de « citrouille »');
    expect(texte('.carte-verification__mot')).toBe('citrouille');
    expect(racine().querySelector('.carte-verification__mot--absent')).toBeNull();
    expect(texte('.carte-verification__fichier')).toBe("Fichier d'origine : Imagier automne.docx");
    const carte = racine().querySelector('article')!;
    const nom = racine().querySelector(`#${carte.getAttribute('aria-labelledby')}`);
    expect(nom?.textContent?.trim()).toBe('citrouille');
    // Lecture seule : rien à activer sur la carte.
    expect(racine().querySelector('button, input, a')).toBeNull();
  });

  it('Mot vide : « Aucun mot proposé » en italique', async () => {
    await monter({ ...PAIRE, motPropose: '' });
    serveur.expectOne((r) => r.url === URL_MINIATURE).flush(new Blob());
    await stabiliser();

    expect(texte('.carte-verification__mot')).toBe(AUCUN_MOT_PROPOSE);
    expect(racine().querySelector('.carte-verification__mot--absent')).not.toBeNull();
    const carte = racine().querySelector('article')!;
    expect(
      racine()
        .querySelector(`#${carte.getAttribute('aria-labelledby')}`)
        ?.textContent?.trim(),
    ).toBe(AUCUN_MOT_PROPOSE);
    expect(racine().querySelector('img')?.getAttribute('alt')).toBe('Image sans mot proposé');
  });

  it('miniature en échec : pictogramme de repli, alternative gardée pour les lecteurs d’écran', async () => {
    await monter();
    serveur
      .expectOne((r) => r.url === URL_MINIATURE)
      .flush(new Blob(), { status: 500, statusText: 'Erreur' });
    await stabiliser();

    expect(racine().querySelector('img')).toBeNull();
    expect(racine().querySelector('mat-icon[svgIcon="image"]')).not.toBeNull();
    expect(texte('.cm-visuellement-masque')).toBe('Image de « citrouille »');
  });
});
