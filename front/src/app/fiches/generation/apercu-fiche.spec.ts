import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MATERIAL_ANIMATIONS } from '@angular/material/core';
import { CarteFicheDto } from '../../api/models/carte-fiche-dto';
import { PageFicheDto } from '../../api/models/page-fiche-dto';
import { provideIcones } from '../../commun/icones';
import {
  ApercuFiche,
  AUCUNE_MENTION,
  grilleCartes,
  LIBELLE_DIAPOSITIVE_CREDITS,
  TITRE_DIAPOSITIVE_CREDITS,
} from './apercu-fiche';

function carte(forme: string, rang: number): CarteFicheDto {
  return {
    motPreparationId: `0190f0a0-0000-7000-8000-0000000f${String(rang).padStart(4, '0')}`,
    forme,
    cadreVide: 'a_illustrer',
  };
}

const PAGES: PageFicheDto[] = [
  {
    numero: 1,
    cartes: [carte('galette', 1), carte('four', 2), carte('lapin', 3), carte('loup', 4)],
  },
  { numero: 2, cartes: [carte('ours', 5), carte('renard', 6)] },
];

describe('grilleCartes', () => {
  it('dispose 1 en 1×1, 2 en 1×2, 4 en 2×2, 6 en 2×3, 8 en 2×4', () => {
    expect([1, 2, 4, 6, 8].map(grilleCartes)).toEqual([
      { colonnes: 1, rangees: 1 },
      { colonnes: 1, rangees: 2 },
      { colonnes: 2, rangees: 2 },
      { colonnes: 2, rangees: 3 },
      { colonnes: 2, rangees: 4 },
    ]);
  });
});

describe('ApercuFiche', () => {
  let fixture: ComponentFixture<ApercuFiche>;
  let racine: HTMLElement;
  let serveur: HttpTestingController;

  const tour = () => new Promise((fin) => setTimeout(fin));

  async function monter(pages: PageFicheDto[], cartesParPage = 4) {
    fixture = TestBed.createComponent(ApercuFiche);
    fixture.componentRef.setInput('titre', 'Roule galette');
    fixture.componentRef.setInput('pages', pages);
    fixture.componentRef.setInput('cartesParPage', cartesParPage);
    racine = fixture.nativeElement as HTMLElement;
    await tour();
    await fixture.whenStable();
  }

  beforeEach(() => {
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

  afterEach(() => serveur.verify());

  const texte = (element: Element | null | undefined) =>
    element?.textContent?.replace(/\s+/g, ' ').trim();
  const pages = () => [...racine.querySelectorAll<HTMLElement>('.page-export')];

  it('montre les pages une sous l’autre, le titre en tête de la première seulement', async () => {
    await monter(PAGES);
    const region = racine.querySelector('section')!;
    expect(texte(racine.querySelector(`#${region.getAttribute('aria-labelledby')}`))).toBe(
      'Aperçu',
    );
    expect(pages()).toHaveLength(2);
    expect(texte(pages()[0].querySelector('.page-export__titre'))).toBe('Roule galette');
    expect(pages()[1].querySelector('.page-export__titre')).toBeNull();
    expect(
      [...pages()[0].querySelectorAll('.carte-fiche__ligne--script')].map((mot) => texte(mot)),
    ).toEqual(['galette', 'four', 'lapin', 'loup']);
  });

  it('dispose les cartes en grille selon le nombre de cartes par page', async () => {
    await monter(PAGES, 6);
    const grille = pages()[0].querySelector<HTMLElement>('.page-export__cartes')!;
    expect(grille.style.gridTemplateColumns).toBe('repeat(2, minmax(0, 1fr))');
    expect(grille.style.gridTemplateRows).toBe('repeat(3, minmax(0, 1fr))');
  });

  it('marque la région occupée pendant un nouvel Aperçu', async () => {
    await monter(PAGES);
    fixture.componentRef.setInput('occupe', true);
    await fixture.whenStable();
    expect(racine.querySelector('section')!.getAttribute('aria-busy')).toBe('true');
    expect(pages()).toHaveLength(2);
  });

  it('Crédits : les mentions, dans l’ordre, en pied de chaque page, en lecture seule', async () => {
    await monter(PAGES);
    expect(racine.querySelector('.page-export__credits')).toBeNull();

    fixture.componentRef.setInput('credits', ['Pictogramme : ARASAAC', 'Image : Roule galette']);
    await fixture.whenStable();
    for (const page of pages()) {
      const contenu = page.querySelector('.page-export__contenu')!;
      const pied = contenu.lastElementChild!;
      expect(pied.classList).toContain('page-export__credits');
      expect(pied.getAttribute('aria-label')).toBe('Crédits');
      expect([...pied.querySelectorAll('li')].map((mention) => texte(mention))).toEqual([
        'Pictogramme : ARASAAC',
        'Image : Roule galette',
      ]);
      expect(pied.querySelector('input, button, textarea, [contenteditable]')).toBeNull();
    }

    fixture.componentRef.setInput('credits', []);
    await fixture.whenStable();
    expect(racine.querySelector('.page-export__credits')).toBeNull();
  });

  it('Vignette : sous la dernière page, la diapositive de crédits 16:9, « Crédits » puis les mentions dans l’ordre', async () => {
    await monter(PAGES);
    fixture.componentRef.setInput('credits', ['Pictogramme : ARASAAC', 'Image : Roule galette']);
    await fixture.whenStable();
    const vignette = racine.querySelector<HTMLElement>('.diapositive-credits')!;
    expect(vignette.getAttribute('role')).toBe('group');
    expect(vignette.getAttribute('aria-label')).toBe(LIBELLE_DIAPOSITIVE_CREDITS);
    expect(LIBELLE_DIAPOSITIVE_CREDITS).toBe('Diapositive de crédits (PowerPoint)');
    expect(pages().at(-1)!.nextElementSibling).toBe(vignette);
    expect(texte(vignette.querySelector('.diapositive-credits__titre'))).toBe(
      TITRE_DIAPOSITIVE_CREDITS,
    );
    expect(TITRE_DIAPOSITIVE_CREDITS).toBe('Crédits');
    expect([...vignette.querySelectorAll('li')].map((mention) => texte(mention))).toEqual([
      'Pictogramme : ARASAAC',
      'Image : Roule galette',
    ]);
    expect(vignette.querySelector('input, button, textarea, [contenteditable]')).toBeNull();

    fixture.componentRef.setInput('credits', []);
    await fixture.whenStable();
    expect(texte(racine.querySelector('.diapositive-credits__mentions'))).toBe(AUCUNE_MENTION);
    expect(AUCUNE_MENTION).toBe('Aucune mention.');
    expect(racine.querySelectorAll('.diapositive-credits li')).toHaveLength(0);
  });

  it('Sélection vide : « Aucune image » à la place des pages', async () => {
    await monter([]);
    expect(racine.querySelector('.diapositive-credits')).toBeNull();
    expect(pages()).toHaveLength(0);
    expect(texte(racine.querySelector('app-etat-vide'))).toBe('Aucune image');
  });

  it('relaie le retrait d’une carte', async () => {
    await monter(PAGES);
    const retraits: CarteFicheDto[] = [];
    fixture.componentInstance.retirer.subscribe((retiree) => retraits.push(retiree));
    racine.querySelector<HTMLButtonElement>('[aria-label="Retirer « four » de la fiche"]')!.click();
    expect(retraits.map((retiree) => retiree.forme)).toEqual(['four']);
  });

  it('transmet les Écritures et l’article à chaque carte', async () => {
    await monter([{ numero: 1, cartes: [{ ...carte('loup', 4), article: 'le' }] }]);
    fixture.componentRef.setInput('ecritures', ['capitales', 'arial']);
    fixture.componentRef.setInput('afficherArticle', true);
    await fixture.whenStable();
    expect(
      [...racine.querySelectorAll('.carte-fiche__ligne')].map((ligne) => texte(ligne)),
    ).toEqual(['LE LOUP', 'le loup']);
    expect(racine.querySelector('.carte-fiche__ligne--arial')).not.toBeNull();
  });
});
