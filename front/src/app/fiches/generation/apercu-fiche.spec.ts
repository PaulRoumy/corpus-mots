import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Component } from '@angular/core';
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
  LIGNES_PAR_PAGE_LISTE,
  LIGNES_PAR_PAGE_PLANCHE,
  TITRE_DIAPOSITIVE_CREDITS,
} from './apercu-fiche';

function carte(forme: string, rang: number): CarteFicheDto {
  return {
    motPreparationId: `0190f0a0-0000-7000-8000-0000000f${String(rang).padStart(4, '0')}`,
    forme,
    cadreVide: 'a_illustrer',
    autresImages: [],
  };
}

const PAGES: PageFicheDto[] = [
  {
    numero: 1,
    cartes: [carte('galette', 1), carte('four', 2), carte('lapin', 3), carte('loup', 4)],
  },
  { numero: 2, cartes: [carte('ours', 5), carte('renard', 6)] },
];

/** Page hôte qui projette une action dans l'État vide de l'Aperçu. */
@Component({
  imports: [ApercuFiche],
  template: `
    <app-apercu-fiche [pages]="[]" [cartesParPage]="4">
      <button apercuActionVide type="button">Effacer les filtres</button>
    </app-apercu-fiche>
  `,
})
class HoteActionVide {}

describe('grilleCartes', () => {
  it('dispose 1 en 1×1, 2 en 1×2, 4 en 2×2, 6 en 2×3, 8 en 2×4', () => {
    expect([1, 2, 4, 6, 8].map((nombre) => grilleCartes(nombre))).toEqual([
      { colonnes: 1, rangees: 1 },
      { colonnes: 1, rangees: 2 },
      { colonnes: 2, rangees: 2 },
      { colonnes: 2, rangees: 3 },
      { colonnes: 2, rangees: 4 },
    ]);
  });

  it("fiche d'activité : la grille est celle des cartes", () => {
    expect([1, 2, 4, 6, 8].map((nombre) => grilleCartes(nombre, 'activite'))).toEqual(
      [1, 2, 4, 6, 8].map((nombre) => grilleCartes(nombre)),
    );
  });

  it('liste illustrée : une colonne de 8 lignes, quel que soit le nombre de cartes par page', () => {
    expect(LIGNES_PAR_PAGE_LISTE).toBe(8);
    expect([1, 4, 8].map((nombre) => grilleCartes(nombre, 'liste'))).toEqual([
      { colonnes: 1, rangees: 8 },
      { colonnes: 1, rangees: 8 },
      { colonnes: 1, rangees: 8 },
    ]);
  });

  it('planche de catégorisation : une colonne de 4 rangées, quel que soit le nombre de cartes par page', () => {
    expect(LIGNES_PAR_PAGE_PLANCHE).toBe(4);
    expect([1, 4, 8].map((nombre) => grilleCartes(nombre, 'planche'))).toEqual([
      { colonnes: 1, rangees: 4 },
      { colonnes: 1, rangees: 4 },
      { colonnes: 1, rangees: 4 },
    ]);
  });
});

describe('ApercuFiche', () => {
  let fixture: ComponentFixture<ApercuFiche>;
  let racine: HTMLElement;
  let serveur: HttpTestingController;

  const tour = () => new Promise((fin) => setTimeout(fin));

  async function monter(
    pages: PageFicheDto[],
    cartesParPage = 4,
    modele?: 'cartes' | 'liste' | 'activite' | 'planche',
  ) {
    fixture = TestBed.createComponent(ApercuFiche);
    fixture.componentRef.setInput('titre', 'Roule galette');
    fixture.componentRef.setInput('pages', pages);
    fixture.componentRef.setInput('cartesParPage', cartesParPage);
    if (modele) {
      fixture.componentRef.setInput('modele', modele);
    }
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

  it('Cartes par défaut : chaque carte en disposition « carte »', async () => {
    await monter(PAGES);
    const figures = [...racine.querySelectorAll('figure')];
    expect(figures).toHaveLength(6);
    expect(figures.some((figure) => figure.classList.contains('carte-fiche--ligne'))).toBe(false);
  });

  it('Liste illustrée : une colonne de 8 lignes, chaque carte en ligne, titre et crédits inchangés', async () => {
    await monter([{ numero: 1, cartes: PAGES.flatMap((page) => page.cartes) }], 4, 'liste');
    fixture.componentRef.setInput('credits', ['Pictogramme : ARASAAC']);
    await fixture.whenStable();
    const grille = pages()[0].querySelector<HTMLElement>('.page-export__cartes')!;
    expect(grille.style.gridTemplateColumns).toBe('repeat(1, minmax(0, 1fr))');
    expect(grille.style.gridTemplateRows).toBe('repeat(8, minmax(0, 1fr))');
    const figures = [...racine.querySelectorAll('figure')];
    expect(figures).toHaveLength(6);
    expect(figures.every((figure) => figure.classList.contains('carte-fiche--ligne'))).toBe(true);
    expect(texte(pages()[0].querySelector('.page-export__titre'))).toBe('Roule galette');
    expect(texte(pages()[0].querySelector('.page-export__credits'))).toBe('Pictogramme : ARASAAC');
    expect(racine.querySelector('.diapositive-credits')).not.toBeNull();

    fixture.componentRef.setInput('modele', 'cartes');
    await fixture.whenStable();
    expect(grille.style.gridTemplateColumns).toBe('repeat(2, minmax(0, 1fr))');
    expect(racine.querySelector('.carte-fiche--ligne')).toBeNull();
  });

  it('Planche de catégorisation : une colonne de 4 rangées, chaque carte en rangée, titre et crédits inchangés', async () => {
    await monter(
      [
        { numero: 1, cartes: PAGES[0].cartes },
        { numero: 2, cartes: PAGES[1].cartes },
      ],
      6,
      'planche',
    );
    fixture.componentRef.setInput('credits', ['Pictogramme : ARASAAC']);
    await fixture.whenStable();
    for (const page of pages()) {
      const grille = page.querySelector<HTMLElement>('.page-export__cartes')!;
      expect(grille.style.gridTemplateColumns).toBe('repeat(1, minmax(0, 1fr))');
      expect(grille.style.gridTemplateRows).toBe(
        `repeat(${LIGNES_PAR_PAGE_PLANCHE}, minmax(0, 1fr))`,
      );
    }
    expect(
      pages().map((page) => page.querySelectorAll('figure.carte-fiche--rangee').length),
    ).toEqual([4, 2]);
    expect(racine.querySelector('figure:not(.carte-fiche--rangee)')).toBeNull();
    expect(racine.querySelector('.page-export__consigne')).toBeNull();
    expect(texte(pages()[0].querySelector('.page-export__titre'))).toBe('Roule galette');
    expect(texte(pages()[0].querySelector('.page-export__credits'))).toBe('Pictogramme : ARASAAC');

    fixture.componentRef.setInput('modele', 'cartes');
    await fixture.whenStable();
    expect(racine.querySelector('.carte-fiche--rangee')).toBeNull();
  });

  it('Planche puis liste illustrée : les rangées deviennent des lignes, la grille passe à 8 lignes', async () => {
    await monter([{ numero: 1, cartes: PAGES[0].cartes }], 4, 'planche');
    expect(racine.querySelectorAll('figure.carte-fiche--rangee')).toHaveLength(4);

    fixture.componentRef.setInput('modele', 'liste');
    await fixture.whenStable();
    const grille = pages()[0].querySelector<HTMLElement>('.page-export__cartes')!;
    expect(grille.style.gridTemplateRows).toBe(`repeat(${LIGNES_PAR_PAGE_LISTE}, minmax(0, 1fr))`);
    expect(racine.querySelector('.carte-fiche--rangee')).toBeNull();
    expect(racine.querySelectorAll('figure.carte-fiche--ligne')).toHaveLength(4);
  });

  it('Liste illustrée de 10 Mots : deux pages, la seconde de 2 lignes, la grille toujours de 8 lignes', async () => {
    const cartes = Array.from({ length: LIGNES_PAR_PAGE_LISTE + 2 }, (_, rang) =>
      carte(`mot${rang + 1}`, rang + 1),
    );
    await monter(
      [
        { numero: 1, cartes: cartes.slice(0, LIGNES_PAR_PAGE_LISTE) },
        { numero: 2, cartes: cartes.slice(LIGNES_PAR_PAGE_LISTE) },
      ],
      4,
      'liste',
    );
    expect(pages()).toHaveLength(2);
    expect(
      pages().map((page) => page.querySelectorAll('figure.carte-fiche--ligne').length),
    ).toEqual([LIGNES_PAR_PAGE_LISTE, 2]);
    for (const page of pages()) {
      const grille = page.querySelector<HTMLElement>('.page-export__cartes')!;
      expect(grille.style.gridTemplateColumns).toBe('repeat(1, minmax(0, 1fr))');
      expect(grille.style.gridTemplateRows).toBe(
        `repeat(${LIGNES_PAR_PAGE_LISTE}, minmax(0, 1fr))`,
      );
    }
  });

  const enfants = (page: HTMLElement) =>
    [...page.querySelector('.page-export__contenu')!.children].map((element) => element.className);

  it("Fiche d'activité : sur chaque page, le bandeau de consigne sous le titre, puis la grille des cartes", async () => {
    await monter(PAGES, 6, 'activite');
    fixture.componentRef.setInput('consigne', 'Colorie les fruits.');
    fixture.componentRef.setInput('credits', ['Pictogramme : ARASAAC']);
    await fixture.whenStable();
    expect(enfants(pages()[0])).toEqual([
      'page-export__titre',
      'page-export__consigne',
      'page-export__cartes',
      'page-export__credits',
    ]);
    expect(enfants(pages()[1])).toEqual([
      'page-export__consigne',
      'page-export__cartes',
      'page-export__credits',
    ]);
    for (const page of pages()) {
      expect(texte(page.querySelector('.page-export__consigne'))).toBe('Colorie les fruits.');
      const grille = page.querySelector<HTMLElement>('.page-export__cartes')!;
      expect(grille.style.gridTemplateColumns).toBe('repeat(2, minmax(0, 1fr))');
      expect(grille.style.gridTemplateRows).toBe('repeat(3, minmax(0, 1fr))');
    }
    const figures = [...racine.querySelectorAll('figure')];
    expect(figures).toHaveLength(6);
    expect(figures.some((figure) => figure.classList.contains('carte-fiche--ligne'))).toBe(false);
  });

  it("Fiche d'activité, consigne vide : le bandeau reste, vide, sur chaque page", async () => {
    await monter(PAGES, 4, 'activite');
    const bandeaux = [...racine.querySelectorAll('.page-export__consigne')];
    expect(bandeaux).toHaveLength(2);
    expect(bandeaux.every((bandeau) => texte(bandeau) === '')).toBe(true);
  });

  it('Cartes et liste : aucun bandeau, même avec une consigne', async () => {
    await monter(PAGES, 4, 'cartes');
    fixture.componentRef.setInput('consigne', 'Colorie les fruits.');
    await fixture.whenStable();
    expect(racine.querySelector('.page-export__consigne')).toBeNull();
    fixture.componentRef.setInput('modele', 'liste');
    await fixture.whenStable();
    expect(racine.querySelector('.page-export__consigne')).toBeNull();
    fixture.componentRef.setInput('modele', 'activite');
    await fixture.whenStable();
    expect(racine.querySelectorAll('.page-export__consigne')).toHaveLength(2);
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

  it('Sans page : l’action projetée paraît dans l’État vide', async () => {
    const hote = TestBed.createComponent(HoteActionVide);
    await hote.whenStable();
    const etatVide = (hote.nativeElement as HTMLElement).querySelector('app-etat-vide')!;
    expect(texte(etatVide.querySelector('.etat-vide__phrase'))).toBe('Aucune image');
    expect(texte(etatVide.querySelector('.etat-vide__action button'))).toBe('Effacer les filtres');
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
