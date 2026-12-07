import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { provideIcones } from '../commun/icones';
import { Fiches } from './fiches';

@Component({ template: '' })
class GenerationFactice {}

describe('Fiches', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([
          { path: 'fiches', component: Fiches },
          { path: 'fiches/generer', component: GenerationFactice },
        ]),
        provideIcones(),
      ],
    });
  });

  it('État vide : « Fiche thématique » ouvre la Génération de Fiche thématique', async () => {
    const harnais = await RouterTestingHarness.create('/fiches');
    const racine = harnais.routeNativeElement!;
    expect(racine.querySelector('app-etat-vide')?.textContent).toContain('Pas encore de fiche.');
    const lien = [...racine.querySelectorAll<HTMLAnchorElement>('app-etat-vide a')].find(
      (element) => element.textContent?.trim() === 'Fiche thématique',
    )!;
    expect(lien.getAttribute('href')).toBe('/fiches/generer?source=thematique');

    lien.click();
    await harnais.fixture.whenStable();
    expect(TestBed.inject(Router).url).toBe('/fiches/generer?source=thematique');
  });
});
