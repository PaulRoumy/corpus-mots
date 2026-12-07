import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MATERIAL_ANIMATIONS } from '@angular/material/core';
import { Annuaire } from '../commun/annuaire';
import { CompteCourant } from '../commun/compte-courant';
import { provideIcones } from '../commun/icones';
import { BarreFiltres } from './barre-filtres';
import { ChangementFiltres, CleFiltre, FiltresBanque } from './filtres-banque';

describe('BarreFiltres', () => {
  let fixture: ComponentFixture<BarreFiltres>;
  let racine: HTMLElement;
  let serveur: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideIcones(),
        { provide: MATERIAL_ANIMATIONS, useValue: { animationsDisabled: true } },
        {
          provide: Annuaire,
          useValue: {
            charger: () => Promise.resolve(),
            etat: signal({ statut: 'inactif' }),
            enseignant: () => null,
          },
        },
        {
          provide: CompteCourant,
          useValue: { charger: () => Promise.resolve(), compte: signal(null) },
        },
      ],
    });
    serveur = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    document.querySelectorAll('.cdk-overlay-container').forEach((surcouche) => surcouche.remove());
    serveur.verify();
  });

  async function monter(filtres: FiltresBanque, cles?: readonly CleFiltre[]) {
    fixture = TestBed.createComponent(BarreFiltres);
    fixture.componentRef.setInput('filtres', filtres);
    if (cles !== undefined) {
      fixture.componentRef.setInput('cles', cles);
    }
    racine = fixture.nativeElement as HTMLElement;
    await fixture.whenStable();
  }

  const puces = () =>
    [...racine.querySelectorAll('[data-filtre]')].map((puce) => puce.getAttribute('data-filtre'));

  it('sans `cles` : toutes les puces de la Banque, Mot et Sens une fois posés', async () => {
    await monter({ mot: 'loup', sensId: '0190f0a0-0000-7000-8000-0000000d0001' });
    expect(puces()).toEqual([
      'mot',
      'sensId',
      'section',
      'themeId',
      'albumId',
      'moduleId',
      'categorie',
      'typeImage',
      'proprietaireId',
    ]);
  });

  it('avec `cles` : seules Section, Thème et catégorie, chacune atteignable au clavier', async () => {
    await monter({ mot: 'loup', section: 'gs' }, ['section', 'themeId', 'categorie']);
    expect(puces()).toEqual(['section', 'themeId', 'categorie']);
    const boutons = [...racine.querySelectorAll<HTMLButtonElement>('button[data-filtre]')];
    expect(boutons.every((bouton) => bouton.tabIndex === 0 && !bouton.disabled)).toBe(true);
    expect(racine.querySelector('[aria-label="Retirer le filtre Section"]')).not.toBeNull();
  });

  it('avec `cles` : choisir une catégorie émet le changement', async () => {
    await monter({}, ['section', 'themeId', 'categorie']);
    const changements: ChangementFiltres[] = [];
    fixture.componentInstance.changer.subscribe((changement) => changements.push(changement));
    racine.querySelector<HTMLButtonElement>('button[data-filtre="categorie"]')!.click();
    await fixture.whenStable();
    const verbe = [...document.querySelectorAll<HTMLButtonElement>('[role="menuitemradio"]')].find(
      (option) => option.textContent?.trim() === 'verbe',
    )!;
    verbe.click();
    await fixture.whenStable();
    expect(changements).toEqual([{ categorie: 'verbe' }]);
  });
});
