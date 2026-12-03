import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MATERIAL_ANIMATIONS } from '@angular/material/core';
import { provideRouter } from '@angular/router';
import { PreparationDto } from '../api/models/preparation-dto';
import { provideIcones } from '../commun/icones';
import { Preparation } from './preparation';

const ID = '0190f0a0-0000-7000-8000-00000000d001';
const ALBUM = '0190f0a0-0000-7000-8000-00000000a001';
const PREPARATION: PreparationDto = {
  id: ID,
  albumId: ALBUM,
  titreAlbum: 'Roule galette',
  section: 'ms',
  nombreMots: 0,
  nombreIllustres: 0,
  creeLe: '2026-11-09T10:00:00Z',
};

/** Bouton « Générer une fiche » de l'En-tête de Préparation (story 4.1, partie 2). */
describe('Preparation (En-tête, « Générer une fiche »)', () => {
  let fixture: ComponentFixture<Preparation>;
  let racine: HTMLElement;
  let serveur: HttpTestingController;

  const tour = () => new Promise((fin) => setTimeout(fin));

  async function stabiliser() {
    await tour();
    await fixture.whenStable();
  }

  beforeEach(async () => {
    TestBed.configureTestingModule({
      imports: [Preparation],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        provideIcones(),
        { provide: MATERIAL_ANIMATIONS, useValue: { animationsDisabled: true } },
      ],
    });
    serveur = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(Preparation);
    fixture.componentRef.setInput('id', ID);
    racine = fixture.nativeElement as HTMLElement;
    await stabiliser();
    serveur.expectOne(`/api/preparations/${ID}`).flush(PREPARATION);
    await stabiliser();
    serveur.expectOne(`/api/albums/${ALBUM}`).flush({
      id: ALBUM,
      titre: 'Roule galette',
      auteur: 'Natha Caputo',
      nombreModules: 0,
    });
    serveur.expectOne(`/api/albums/${ALBUM}/modules`).flush([]);
    serveur.expectOne('/api/themes').flush([]);
    serveur.expectOne(`/api/preparations/${ID}/mots`).flush([]);
    await stabiliser();
  });

  afterEach(() => {
    // Lectures annexes de la page (Encart, Annuaire), vérifiées par `preparation.spec`.
    serveur.match((requete) => requete.url.endsWith('/reprises'));
    serveur.match('/api/enseignants');
    serveur.verify();
  });

  it('ouvre la Génération de Fiche sur cette Préparation, à droite de l’En-tête', () => {
    const lien = racine.querySelector<HTMLAnchorElement>('.entete > a.entete__generer')!;
    expect(lien.textContent?.trim()).toBe('Générer une fiche');
    expect(lien.getAttribute('href')).toBe(`/fiches/generer?preparation=${ID}`);
    expect(lien.previousElementSibling?.classList).toContain('entete__corps');
  });
});
