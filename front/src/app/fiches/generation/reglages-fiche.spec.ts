import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MATERIAL_ANIMATIONS } from '@angular/material/core';
import { MotFicheDto } from '../../api/models/mot-fiche-dto';
import { provideIcones } from '../../commun/icones';
import { ReglagesFiche, SelectionMotFiche } from './reglages-fiche';

const LOUP = '0190f0a0-0000-7000-8000-0000000f0001';
const FOUR = '0190f0a0-0000-7000-8000-0000000f0002';
const MOTS: MotFicheDto[] = [
  { motPreparationId: LOUP, forme: 'loup', selectionne: true },
  { motPreparationId: FOUR, forme: 'four', selectionne: false },
];

describe('ReglagesFiche', () => {
  let fixture: ComponentFixture<ReglagesFiche>;
  let racine: HTMLElement;
  let selections: SelectionMotFiche[];

  beforeEach(async () => {
    TestBed.configureTestingModule({
      providers: [
        provideIcones(),
        { provide: MATERIAL_ANIMATIONS, useValue: { animationsDisabled: true } },
      ],
    });
    fixture = TestBed.createComponent(ReglagesFiche);
    fixture.componentRef.setInput('titre', 'Roule galette');
    fixture.componentRef.setInput('mots', MOTS);
    selections = [];
    fixture.componentInstance.selectionChange.subscribe((choix) => selections.push(choix));
    racine = fixture.nativeElement as HTMLElement;
    await fixture.whenStable();
  });

  const texte = (element: Element | null | undefined) =>
    element?.textContent?.replace(/\s+/g, ' ').trim();
  const bouton = (libelle: string) =>
    [...racine.querySelectorAll<HTMLButtonElement>('button')].find(
      (element) => texte(element) === libelle,
    )!;
  const groupe = (intitule: string) =>
    [...racine.querySelectorAll('[role="group"]')].find(
      (element) =>
        texte(racine.querySelector(`#${element.getAttribute('aria-labelledby')}`)) === intitule,
    )!;
  const caseMot = (forme: string) =>
    [...racine.querySelectorAll('mat-checkbox')]
      .find((element) => texte(element) === forme)!
      .querySelector<HTMLInputElement>('input')!;
  const champTitre = () => racine.querySelector<HTMLInputElement>('input[type="text"]')!;

  it('Titre : prérempli, modifiable, sans autre effet que la valeur du titre', async () => {
    expect(champTitre().value).toBe('Roule galette');
    champTitre().value = 'Les animaux';
    champTitre().dispatchEvent(new Event('input'));
    await fixture.whenStable();
    expect(fixture.componentInstance.titre()).toBe('Les animaux');
    expect(selections).toEqual([]);
  });

  it('propose le tri et les cartes par page en puces de choix unique, défauts choisis', async () => {
    expect([...groupe('Tri').querySelectorAll('button')].map((element) => texte(element))).toEqual([
      'Ordre de saisie',
      'Ordre alphabétique',
      'Catégorie grammaticale',
    ]);
    expect(
      [...groupe('Cartes par page').querySelectorAll('button')].map((element) => texte(element)),
    ).toEqual(['1', '2', '4', '6', '8']);
    expect(bouton('Ordre de saisie').getAttribute('aria-pressed')).toBe('true');
    expect(bouton('4').getAttribute('aria-pressed')).toBe('true');

    bouton('Catégorie grammaticale').click();
    bouton('6').click();
    await fixture.whenStable();
    expect(fixture.componentInstance.tri()).toBe('categorie');
    expect(fixture.componentInstance.cartesParPage()).toBe(6);
    expect(bouton('Ordre de saisie').getAttribute('aria-pressed')).toBe('false');
    expect(bouton('Catégorie grammaticale').getAttribute('aria-pressed')).toBe('true');
    expect(bouton('6').getAttribute('aria-pressed')).toBe('true');
  });

  it('Rétablir : une case par Mot, cochée selon la sélection ; la cocher ou la décocher émet le choix', async () => {
    expect(caseMot('loup').checked).toBe(true);
    expect(caseMot('four').checked).toBe(false);

    caseMot('four').click();
    caseMot('loup').click();
    await fixture.whenStable();
    expect(selections).toEqual([
      { motPreparationId: FOUR, selectionne: true },
      { motPreparationId: LOUP, selectionne: false },
    ]);
  });
});
