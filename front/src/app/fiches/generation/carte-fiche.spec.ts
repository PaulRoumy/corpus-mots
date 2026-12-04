import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MATERIAL_ANIMATIONS } from '@angular/material/core';
import { CarteFicheDto } from '../../api/models/carte-fiche-dto';
import { provideIcones } from '../../commun/icones';
import { CarteFiche } from './carte-fiche';

const IMAGE = '0190f0a0-0000-7000-8000-000000001001';
const MOI = '0190f0a0-0000-7000-8000-00000000e001';
const MOT = '0190f0a0-0000-7000-8000-0000000f0001';
const URL_FICHIER = `/api/images/${IMAGE}/fichier?taille=grande`;

const ILLUSTREE: CarteFicheDto = {
  motPreparationId: MOT,
  forme: 'four',
  image: { id: IMAGE, proprietaireId: MOI, etat: 'versee', reutilisable: true },
};
const A_ILLUSTRER: CarteFicheDto = {
  motPreparationId: MOT,
  forme: 'four',
  cadreVide: 'a_illustrer',
};
const SUPPRIMEE: CarteFicheDto = {
  motPreparationId: MOT,
  forme: 'four',
  cadreVide: 'image_supprimee',
};

describe('CarteFiche', () => {
  let fixture: ComponentFixture<CarteFiche>;
  let racine: HTMLElement;
  let serveur: HttpTestingController;
  let retraits: CarteFicheDto[];
  const original = { creer: URL.createObjectURL, revoquer: URL.revokeObjectURL };

  const tour = () => new Promise((fin) => setTimeout(fin));

  async function stabiliser() {
    await tour();
    await fixture.whenStable();
    await tour();
  }

  async function monter(carte: CarteFicheDto, entrees: Record<string, unknown> = {}) {
    fixture = TestBed.createComponent(CarteFiche);
    fixture.componentRef.setInput('carte', carte);
    for (const [nom, valeur] of Object.entries(entrees)) {
      fixture.componentRef.setInput(nom, valeur);
    }
    retraits = [];
    fixture.componentInstance.retirer.subscribe((retiree) => retraits.push(retiree));
    racine = fixture.nativeElement as HTMLElement;
    await stabiliser();
  }

  beforeEach(() => {
    URL.createObjectURL = vi.fn(() => 'blob:http://localhost/grande');
    URL.revokeObjectURL = vi.fn();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideIcones(),
        { provide: MATERIAL_ANIMATIONS, useValue: { animationsDisabled: true } },
      ],
    });
    serveur = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    serveur.verify();
    URL.createObjectURL = original.creer;
    URL.revokeObjectURL = original.revoquer;
  });

  const texte = (selecteur: string) =>
    racine.querySelector(selecteur)?.textContent?.replace(/\s+/g, ' ').trim();
  const boutonRetirer = () => racine.querySelector<HTMLButtonElement>('.carte-fiche__retirer')!;

  it('montre la grande Image, d’alternative le Mot, et le Mot dessous en script et en cursive', async () => {
    await monter(ILLUSTREE);
    serveur.expectOne(URL_FICHIER).flush(new Blob(['png'], { type: 'image/png' }));
    await stabiliser();
    const image = racine.querySelector<HTMLImageElement>('img')!;
    expect(image.getAttribute('src')).toBe('blob:http://localhost/grande');
    expect(image.alt).toBe('four');
    expect(texte('.carte-fiche__mot')).toBe('four four');
    expect(racine.querySelector('.carte-fiche__cadre')).toBeNull();
  });

  it('Image retirée de la Banque : affichée normalement, sans badge ni légende', async () => {
    await monter({ ...ILLUSTREE, image: { ...ILLUSTREE.image!, aRemplacer: 'retiree' } });
    serveur.expectOne(URL_FICHIER).flush(new Blob(['png'], { type: 'image/png' }));
    await stabiliser();
    const image = racine.querySelector<HTMLImageElement>('img')!;
    expect(image.getAttribute('src')).toBe('blob:http://localhost/grande');
    expect(image.alt).toBe('four');
    expect(
      racine.querySelector('app-badge-etat, .carte-fiche__legende, .carte-fiche__cadre'),
    ).toBeNull();
    expect(texte('figure')).toBe('four four');
  });

  it('Cadres vides : « à illustrer » sans légende, Image supprimée légendée, Mot dessous', async () => {
    await monter(A_ILLUSTRER);
    expect(racine.querySelector('img')).toBeNull();
    expect(racine.querySelector('.carte-fiche__cadre')).not.toBeNull();
    expect(racine.querySelector('.carte-fiche__legende')).toBeNull();
    expect(texte('.carte-fiche__mot')).toBe('four four');

    fixture.componentRef.setInput('carte', SUPPRIMEE);
    await stabiliser();
    expect(texte('.carte-fiche__legende')).toBe('image supprimée');
    expect(texte('.carte-fiche__mot')).toBe('four four');
  });

  it('Fichier illisible : cadre vide sans légende', async () => {
    await monter(ILLUSTREE);
    serveur
      .expectOne(URL_FICHIER)
      .flush(new Blob(), { status: 503, statusText: 'Service Unavailable' });
    await stabiliser();
    expect(racine.querySelector('img')).toBeNull();
    expect(racine.querySelector('.carte-fiche__cadre')).not.toBeNull();
    expect(racine.querySelector('.carte-fiche__legende')).toBeNull();
    expect(texte('.carte-fiche__mot')).toBe('four four');
  });

  it('Disposition « ligne » : Image à gauche, Écritures à droite ; « carte » par défaut', async () => {
    await monter(A_ILLUSTRER);
    const figure = () => racine.querySelector('figure')!;
    expect(figure().classList).not.toContain('carte-fiche--ligne');

    fixture.componentRef.setInput('disposition', 'ligne');
    await stabiliser();
    expect(figure().classList).toContain('carte-fiche--ligne');
    const enfants = [...figure().children];
    expect(enfants[0].classList).toContain('carte-fiche__zone');
    expect(enfants[1].classList).toContain('carte-fiche__mot');
    expect(enfants[2].classList).toContain('carte-fiche__retirer');
    expect(texte('.carte-fiche__mot')).toBe('four four');
    const styleLigne = getComputedStyle(figure());
    expect(styleLigne.flexDirection).toBe('row');
    expect(getComputedStyle(racine.querySelector('.carte-fiche__mot')!).textAlign).toBe('start');
  });

  it('Disposition « ligne » : la taille des lignes suit le nombre d’Écritures cochées', async () => {
    await monter(A_ILLUSTRER, { disposition: 'ligne' });
    const figure = () => racine.querySelector('figure')!;
    const classeLignes = () =>
      [...figure().classList].filter((nom) => nom.startsWith('carte-fiche--lignes-'));
    expect(classeLignes()).toEqual(['carte-fiche--lignes-2']);
    expect(figure().classList).toContain('carte-fiche');
    expect(figure().classList).toContain('carte-fiche--ligne');

    fixture.componentRef.setInput('ecritures', ['capitales', 'script', 'cursive', 'arial']);
    await stabiliser();
    expect(classeLignes()).toEqual(['carte-fiche--lignes-4']);
    expect(racine.querySelectorAll('.carte-fiche__ligne')).toHaveLength(4);

    fixture.componentRef.setInput('ecritures', ['capitales', 'script', 'cursive']);
    await stabiliser();
    expect(classeLignes()).toEqual(['carte-fiche--lignes-3']);
    expect(figure().classList).toContain('carte-fiche--ligne');
  });

  it('Disposition « ligne » : cadre vide, légende, `alt` et « Retirer » inchangés ; « Sans texte » laisse la droite vide', async () => {
    await monter(SUPPRIMEE, { disposition: 'ligne' });
    expect(texte('.carte-fiche__legende')).toBe('image supprimée');
    expect(boutonRetirer().getAttribute('aria-label')).toBe('Retirer « four » de la fiche');
    boutonRetirer().click();
    expect(retraits).toEqual([SUPPRIMEE]);

    fixture.componentRef.setInput('ecritures', []);
    await stabiliser();
    expect(racine.querySelector('figcaption')).toBeNull();
    expect(racine.querySelector('.carte-fiche__zone')).not.toBeNull();

    fixture.componentRef.setInput('carte', ILLUSTREE);
    await stabiliser();
    serveur.expectOne(URL_FICHIER).flush(new Blob(['png'], { type: 'image/png' }));
    await stabiliser();
    expect(racine.querySelector<HTMLImageElement>('img')!.alt).toBe('four');
  });

  it('Retrait : le bouton nommé « Retirer « four » de la fiche » émet la carte', async () => {
    await monter(A_ILLUSTRER);
    expect(boutonRetirer().getAttribute('aria-label')).toBe('Retirer « four » de la fiche');
    boutonRetirer().click();
    expect(retraits).toEqual([A_ILLUSTRER]);
  });

  it('Geste concurrent : un double clic n’émet qu’un retrait ; rétabli, le Mot redevient retirable', async () => {
    await monter(A_ILLUSTRER);
    boutonRetirer().click();
    boutonRetirer().click();
    expect(retraits).toHaveLength(1);

    fixture.componentRef.setInput('retire', true);
    await stabiliser();
    boutonRetirer().click();
    expect(retraits).toHaveLength(1);

    fixture.componentRef.setInput('retire', false);
    await stabiliser();
    boutonRetirer().click();
    expect(retraits).toHaveLength(2);
  });

  const lignes = () =>
    [...racine.querySelectorAll('.carte-fiche__ligne')].map(
      (ligne) =>
        `${[...ligne.classList].find((nom) => nom.startsWith('carte-fiche__ligne--'))} ${ligne.textContent?.trim()}`,
    );

  it('Défaut : deux lignes, script puis cursive', async () => {
    await monter(A_ILLUSTRER);
    expect(lignes()).toEqual([
      'carte-fiche__ligne--script four',
      'carte-fiche__ligne--cursive four',
    ]);
  });

  it('Ordre : une ligne par Écriture, dans l’ordre reçu (capitales, script, cursive, Arial)', async () => {
    await monter(A_ILLUSTRER, { ecritures: ['capitales', 'script', 'cursive', 'arial'] });
    expect(lignes()).toEqual([
      'carte-fiche__ligne--capitales FOUR',
      'carte-fiche__ligne--script four',
      'carte-fiche__ligne--cursive four',
      'carte-fiche__ligne--arial four',
    ]);
  });

  it('Article : « le loup », « l’arbre », « L’ARBRE » en capitales, « four » sans article', async () => {
    await monter({ ...A_ILLUSTRER, forme: 'loup', article: 'le' });
    fixture.componentRef.setInput('afficherArticle', true);
    await stabiliser();
    expect(lignes()).toEqual([
      'carte-fiche__ligne--script le loup',
      'carte-fiche__ligne--cursive le loup',
    ]);

    fixture.componentRef.setInput('carte', { ...A_ILLUSTRER, forme: 'arbre', article: "l'" });
    fixture.componentRef.setInput('ecritures', ['capitales', 'script']);
    await stabiliser();
    expect(lignes()).toEqual([
      "carte-fiche__ligne--capitales L'ARBRE",
      "carte-fiche__ligne--script l'arbre",
    ]);

    fixture.componentRef.setInput('carte', { ...A_ILLUSTRER, article: null });
    await stabiliser();
    expect(lignes()).toEqual([
      'carte-fiche__ligne--capitales FOUR',
      'carte-fiche__ligne--script four',
    ]);
  });

  it('Sans texte : aucune ligne ni légende de Mot, la légende « image supprimée » reste ; alt et « Retirer » inchangés', async () => {
    await monter({ ...SUPPRIMEE, article: 'le' });
    fixture.componentRef.setInput('ecritures', []);
    fixture.componentRef.setInput('afficherArticle', true);
    await stabiliser();
    expect(racine.querySelector('figcaption')).toBeNull();
    expect(texte('.carte-fiche__legende')).toBe('image supprimée');
    expect(boutonRetirer().getAttribute('aria-label')).toBe('Retirer « four » de la fiche');
  });

  it('Article : l’alternative de l’Image reste la forme seule', async () => {
    await monter({ ...ILLUSTREE, article: 'le' }, { afficherArticle: true });
    serveur.expectOne(URL_FICHIER).flush(new Blob(['png'], { type: 'image/png' }));
    await stabiliser();
    expect(racine.querySelector<HTMLImageElement>('img')!.alt).toBe('four');
    expect(texte('.carte-fiche__mot')).toBe('le four le four');
  });
});
