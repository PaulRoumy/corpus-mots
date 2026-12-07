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
const autreImage = (rang: number) => ({
  id: `0190f0a0-0000-7000-8000-00000000200${rang}`,
  proprietaireId: MOI,
  etat: 'versee' as const,
  reutilisable: true,
});
const urlAutre = (rang: number) => `/api/images/${autreImage(rang).id}/fichier?taille=grande`;

const ILLUSTREE: CarteFicheDto = {
  motPreparationId: MOT,
  forme: 'four',
  image: { id: IMAGE, proprietaireId: MOI, etat: 'versee', reutilisable: true },
  autresImages: [],
};
const A_ILLUSTRER: CarteFicheDto = {
  motPreparationId: MOT,
  forme: 'four',
  cadreVide: 'a_illustrer',
  autresImages: [],
};
const SUPPRIMEE: CarteFicheDto = {
  motPreparationId: MOT,
  forme: 'four',
  cadreVide: 'image_supprimee',
  autresImages: [],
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
      racine.querySelector(
        'app-badge-etat, .carte-fiche__legende, .carte-fiche__cadre, .image-carte-fiche__cadre',
      ),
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
    expect(racine.querySelector('.image-carte-fiche__cadre')).not.toBeNull();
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

  const png = () => new Blob(['png'], { type: 'image/png' });
  const cases = () => [...racine.querySelectorAll('.carte-fiche__case')];

  it('Disposition « rangee » : le Mot d’abord, puis l’Image liée et les autres, sans texte dessous', async () => {
    await monter(
      { ...ILLUSTREE, autresImages: [autreImage(1), autreImage(2), autreImage(3)] },
      { disposition: 'rangee' },
    );
    serveur.expectOne(URL_FICHIER).flush(png());
    for (const rang of [1, 2, 3]) {
      serveur.expectOne(urlAutre(rang)).flush(png());
    }
    await stabiliser();
    const figure = racine.querySelector('figure')!;
    expect(figure.classList).toContain('carte-fiche--rangee');
    expect(figure.classList).not.toContain('carte-fiche--ligne');
    const enfants = [...figure.children];
    expect(enfants[0].classList).toContain('carte-fiche__mot');
    expect(enfants[1].classList).toContain('carte-fiche__cases');
    expect(enfants[2].classList).toContain('carte-fiche__retirer');
    expect(texte('.carte-fiche__mot')).toBe('four four');
    expect(getComputedStyle(racine.querySelector('.carte-fiche__mot')!).textAlign).toBe('start');
    expect(cases()).toHaveLength(4);
    expect(cases().map((element) => element.tagName)).toEqual(
      Array(4).fill('APP-IMAGE-CARTE-FICHE'),
    );
    const images = [...racine.querySelectorAll<HTMLImageElement>('.carte-fiche__cases img')];
    expect(images.map((image) => image.alt)).toEqual(['four', 'four', 'four', 'four']);
    expect(texte('.carte-fiche__cases')).toBe('');
    expect(racine.querySelector('.carte-fiche__cadre, .carte-fiche__zone')).toBeNull();
  });

  it('Disposition « rangee » : 4 Images au plus, l’Image liée d’abord', async () => {
    await monter(
      {
        ...ILLUSTREE,
        autresImages: [autreImage(1), autreImage(2), autreImage(3), autreImage(4)],
      },
      { disposition: 'rangee' },
    );
    serveur.expectOne(URL_FICHIER).flush(png());
    for (const rang of [1, 2, 3]) {
      serveur.expectOne(urlAutre(rang)).flush(png());
    }
    serveur.expectNone(urlAutre(4));
    await stabiliser();
    expect(cases()).toHaveLength(4);
  });

  it('Disposition « rangee » : sans Image liée, les autres Images sans cadre vide', async () => {
    await monter(
      { ...A_ILLUSTRER, autresImages: [autreImage(1), autreImage(2)] },
      { disposition: 'rangee' },
    );
    serveur.expectOne(urlAutre(1)).flush(png());
    serveur.expectOne(urlAutre(2)).flush(png());
    await stabiliser();
    expect(cases()).toHaveLength(2);
    expect(racine.querySelectorAll('.carte-fiche__cases img')).toHaveLength(2);
    expect(racine.querySelector('.carte-fiche__cadre')).toBeNull();
  });

  it('Disposition « rangee » : sans aucune Image, un seul cadre vide, légendé si l’Image est supprimée', async () => {
    await monter(SUPPRIMEE, { disposition: 'rangee' });
    expect(cases()).toHaveLength(1);
    expect(cases()[0].querySelector('.carte-fiche__cadre')).not.toBeNull();
    expect(texte('.carte-fiche__legende')).toBe('image supprimée');

    fixture.componentRef.setInput('carte', A_ILLUSTRER);
    await stabiliser();
    expect(cases()).toHaveLength(1);
    expect(racine.querySelector('.carte-fiche__cadre')).not.toBeNull();
    expect(racine.querySelector('.carte-fiche__legende')).toBeNull();
  });

  it('Disposition « rangee » : un fichier illisible devient un cadre vide sans légende dans sa seule case', async () => {
    await monter(
      { ...ILLUSTREE, autresImages: [autreImage(1), autreImage(2), autreImage(3)] },
      { disposition: 'rangee' },
    );
    serveur.expectOne(URL_FICHIER).flush(png());
    serveur.expectOne(urlAutre(1)).flush(png());
    serveur
      .expectOne(urlAutre(2))
      .flush(new Blob(), { status: 503, statusText: 'Service Unavailable' });
    serveur.expectOne(urlAutre(3)).flush(png());
    await stabiliser();
    expect(cases().map((element) => element.querySelector('img') !== null)).toEqual([
      true,
      true,
      false,
      true,
    ]);
    expect(cases()[2].querySelector('.image-carte-fiche__cadre')).not.toBeNull();
    expect(racine.querySelector('.carte-fiche__legende')).toBeNull();
  });

  it('Disposition « rangee » : taille selon les Écritures, « Retirer » hors de la colonne du Mot, « Sans texte » garde la colonne', async () => {
    await monter(A_ILLUSTRER, { disposition: 'rangee' });
    const figure = () => racine.querySelector('figure')!;
    expect(figure().classList).toContain('carte-fiche--lignes-2');
    expect(getComputedStyle(figure()).display).toBe('grid');
    expect(boutonRetirer().getAttribute('aria-label')).toBe('Retirer « four » de la fiche');
    expect(getComputedStyle(boutonRetirer()).right).toBe('auto');
    boutonRetirer().click();
    expect(retraits).toEqual([A_ILLUSTRER]);

    fixture.componentRef.setInput('ecritures', ['capitales', 'script', 'cursive', 'arial']);
    await stabiliser();
    expect(figure().classList).toContain('carte-fiche--lignes-4');
    expect(figure().classList).toContain('carte-fiche--rangee');

    fixture.componentRef.setInput('ecritures', []);
    await stabiliser();
    expect(racine.querySelector('figcaption')).toBeNull();
    expect(cases()).toHaveLength(1);
    // Les cases restent dans leur zone, à droite de la colonne du Mot laissée vide.
    const zoneCases = getComputedStyle(racine.querySelector('.carte-fiche__cases')!);
    expect(zoneCases.getPropertyValue('grid-area')).toBe('cases');
    expect(getComputedStyle(figure()).gridTemplateAreas).toBe('"mot cases"');
  });

  it('Disposition « rangee » : l’Image liée répétée dans `autresImages` ne paraît qu’une fois, en tête', async () => {
    await monter(
      {
        ...ILLUSTREE,
        autresImages: [autreImage(1), ILLUSTREE.image!, autreImage(1), autreImage(2)],
      },
      { disposition: 'rangee' },
    );
    serveur.expectOne(URL_FICHIER).flush(png());
    serveur.expectOne(urlAutre(1)).flush(png());
    serveur.expectOne(urlAutre(2)).flush(png());
    await stabiliser();
    expect(cases()).toHaveLength(3);
  });

  it('Disposition « rangee » : Image supprimée avec d’autres Images, celles-ci sans cadre ni légende', async () => {
    await monter(
      { ...SUPPRIMEE, autresImages: [autreImage(1), autreImage(2)] },
      { disposition: 'rangee' },
    );
    serveur.expectOne(urlAutre(1)).flush(png());
    serveur.expectOne(urlAutre(2)).flush(png());
    await stabiliser();
    expect(racine.querySelectorAll('.carte-fiche__cases img')).toHaveLength(2);
    expect(racine.querySelector('.carte-fiche__cadre')).toBeNull();
    expect(racine.querySelector('.carte-fiche__legende')).toBeNull();
  });

  it('Fichier illisible puis autre Image : l’Image revient ; même Image dans un nouvel objet, aucun rechargement', async () => {
    await monter(ILLUSTREE);
    serveur
      .expectOne(URL_FICHIER)
      .flush(new Blob(), { status: 503, statusText: 'Service Unavailable' });
    await stabiliser();
    expect(racine.querySelector('.image-carte-fiche__cadre')).not.toBeNull();

    const autre = { ...ILLUSTREE, image: autreImage(1) };
    fixture.componentRef.setInput('carte', autre);
    await stabiliser();
    serveur.expectOne(urlAutre(1)).flush(png());
    await stabiliser();
    expect(racine.querySelector<HTMLImageElement>('img')!.getAttribute('src')).toBe(
      'blob:http://localhost/grande',
    );
    expect(racine.querySelector('.image-carte-fiche__cadre')).toBeNull();

    fixture.componentRef.setInput('carte', { ...autre, image: { ...autreImage(1) } });
    await stabiliser();
    serveur.expectNone(urlAutre(1));
    expect(racine.querySelector('img')).not.toBeNull();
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
