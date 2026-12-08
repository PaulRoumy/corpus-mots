import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MATERIAL_ANIMATIONS } from '@angular/material/core';
import { provideRouter, Router } from '@angular/router';
import { Authentification } from '../commun/authentification/authentification';
import { CompteCourant } from '../commun/compte-courant';
import { provideIcones } from '../commun/icones';
import { AjouterImage } from '../preparations/ajouter-image';
import { NouvellePreparation } from '../preparations/nouvelle-preparation';
import { MenuAjouter, MenuProfil } from './menus';

describe('Menus de la barre supérieure', () => {
  const ouvrirNouvellePreparation = vi.fn(() => Promise.resolve());
  const ouvrirAjouterImage = vi.fn(() => Promise.resolve(undefined));
  const deconnecter = vi.fn(() => Promise.resolve());
  const administrateur = signal(false);

  beforeEach(() => {
    vi.clearAllMocks();
    administrateur.set(false);
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideIcones(),
        { provide: MATERIAL_ANIMATIONS, useValue: { animationsDisabled: true } },
        { provide: NouvellePreparation, useValue: { ouvrir: ouvrirNouvellePreparation } },
        { provide: AjouterImage, useValue: { ouvrir: ouvrirAjouterImage } },
        { provide: Authentification, useValue: { deconnecter } },
        {
          provide: CompteCourant,
          useValue: {
            compte: signal({ nomAffiche: 'claire Martin' }),
            administrateur,
          },
        },
      ],
    });
  });

  afterEach(() =>
    document.querySelectorAll('.cdk-overlay-container').forEach((surcouche) => surcouche.remove()),
  );

  const entree = (libelle: string) =>
    [...document.querySelectorAll<HTMLElement>('.mat-mdc-menu-panel .mat-mdc-menu-item')].find(
      (element) => element.textContent?.trim() === libelle,
    )!;
  const entrees = () =>
    [...document.querySelectorAll('.mat-mdc-menu-panel .mat-mdc-menu-item')].map((element) =>
      element.textContent?.trim(),
    );

  async function ouvrirMenu<T>(fixture: ComponentFixture<T>): Promise<HTMLButtonElement> {
    await fixture.whenStable();
    const declencheur = (fixture.nativeElement as HTMLElement).querySelector('button')!;
    declencheur.click();
    await fixture.whenStable();
    return declencheur;
  }

  it('« + » : chaque choix ouvre son dialogue, avec le « + » pour rendre le focus à la fermeture', async () => {
    const fixture = TestBed.createComponent(MenuAjouter);
    const plus = await ouvrirMenu(fixture);

    expect(plus.getAttribute('aria-label')).toBe('Ajouter');
    expect(entrees()).toEqual([
      'Nouvelle préparation',
      'Ajouter une image',
      'Importer des fichiers',
    ]);
    entree('Nouvelle préparation').click();
    expect(ouvrirNouvellePreparation).toHaveBeenCalledWith(plus);

    await ouvrirMenu(fixture);
    entree('Ajouter une image').click();
    expect(ouvrirAjouterImage).toHaveBeenCalledWith(plus);
  });

  it('« + › Importer des fichiers » : icône « importer », ouvre la page d’Import sans brouillon', async () => {
    const naviguer = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    const fixture = TestBed.createComponent(MenuAjouter);
    await ouvrirMenu(fixture);

    const importer = entree('Importer des fichiers');
    expect(importer.querySelector('mat-icon')?.getAttribute('svgIcon')).toBe('importer');
    importer.click();
    expect(naviguer).toHaveBeenCalledWith(['/importation']);
  });

  it('Menu de profil : initiale, nom, entrées sans Administration ; Se déconnecter', async () => {
    const fixture = TestBed.createComponent(MenuProfil);
    const declencheur = await ouvrirMenu(fixture);

    expect(declencheur.getAttribute('aria-label')).toBe('Menu de profil, claire Martin');
    expect(declencheur.textContent?.trim()).toBe('C');
    expect(document.querySelector('.coquille__menu-nom')?.textContent?.trim()).toBe(
      'claire Martin',
    );
    expect(entrees()).toEqual(['Mon compte', 'Mes données', 'Se déconnecter']);
    entree('Se déconnecter').click();
    expect(deconnecter).toHaveBeenCalledOnce();
  });

  it('Menu de profil d’un administrateur : Administration avant Se déconnecter', async () => {
    administrateur.set(true);
    const fixture = TestBed.createComponent(MenuProfil);
    await ouvrirMenu(fixture);

    expect(entrees()).toEqual(['Mon compte', 'Mes données', 'Administration', 'Se déconnecter']);
  });
});
