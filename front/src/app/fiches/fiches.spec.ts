import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MATERIAL_ANIMATIONS } from '@angular/material/core';
import { provideRouter, Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { FicheHistoriqueDto } from '../api/models/fiche-historique-dto';
import { MESSAGES_PAR_CODE } from '../commun/erreurs/message-erreur';
import { provideIcones } from '../commun/icones';
import { Fiches } from './fiches';

@Component({ template: '' })
class GenerationFactice {}

@Component({ template: '' })
class AilleursFactice {}

const URL_HISTORIQUE = '/api/fiches';
const PREPARATION = '0190f0a0-0000-7000-8000-00000000d001';
const THEME = '0190f0a0-0000-7000-8000-0000000c0001';
const IMAGES = Array.from(
  { length: 12 },
  (_, index) => `0190f0a0-0000-7000-8000-00000000a${String(12 - index).padStart(3, '0')}`,
);
const idFiche = (rang: number) => `0190f0a0-0000-7000-8000-0000000b000${rang}`;

const REGLAGES = {
  afficherArticle: false,
  cartesParPage: 4,
  consigne: '',
  ecritures: ['script' as const, 'cursive' as const],
  tri: 'saisie' as const,
};

const LOUP: FicheHistoriqueDto = {
  ...REGLAGES,
  id: idFiche(1),
  titre: 'Loup',
  modele: 'cartes',
  exporteeLe: '2026-12-07T12:00:00Z',
  sourceDisponible: true,
  source: { type: 'preparation', preparationId: PREPARATION, libelle: 'Loup' },
};
const AUTOMNE: FicheHistoriqueDto = {
  ...REGLAGES,
  id: idFiche(2),
  titre: 'automne',
  modele: 'planche',
  exporteeLe: '2026-12-05T12:00:00Z',
  sourceDisponible: true,
  source: {
    type: 'filtres',
    libelle: 'automne',
    filtres: { provenance: 'tout', themeId: THEME, section: 'gs' },
  },
};
const SELECTION: FicheHistoriqueDto = {
  ...REGLAGES,
  id: idFiche(3),
  titre: '',
  modele: 'liste',
  exporteeLe: '2026-11-30T12:00:00Z',
  sourceDisponible: true,
  source: { type: 'selection', imageIds: IMAGES },
};

describe('Fiches', () => {
  let serveur: HttpTestingController;
  let harnais: RouterTestingHarness;
  let racine: HTMLElement;

  const tour = () => new Promise((fin) => setTimeout(fin));
  async function stabiliser() {
    await tour();
    await harnais.fixture.whenStable();
    await tour();
  }

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([
          { path: 'fiches', component: Fiches },
          { path: 'fiches/generer', component: GenerationFactice },
          { path: 'ailleurs', component: AilleursFactice },
        ]),
        provideHttpClient(),
        provideHttpClientTesting(),
        provideIcones(),
        { provide: MATERIAL_ANIMATIONS, useValue: { animationsDisabled: true } },
      ],
    });
    serveur = TestBed.inject(HttpTestingController);
  });

  afterEach(() => serveur.verify());

  async function ouvrir() {
    harnais = await RouterTestingHarness.create('/fiches');
    racine = harnais.routeNativeElement!;
  }

  async function ouvrirAvec(fiches: FicheHistoriqueDto[]) {
    await ouvrir();
    serveur.expectOne({ method: 'GET', url: URL_HISTORIQUE }).flush(fiches);
    await stabiliser();
  }

  const texte = (element: Element | null | undefined) =>
    element?.textContent?.replace(/\s+/g, ' ').trim();
  const lignes = () => [...racine.querySelectorAll('.ligne')];
  const refaire = (ligne: Element) => ligne.querySelector<HTMLButtonElement>('.ligne__refaire')!;
  const adresse = () => TestBed.inject(Router).url;
  const bouton = (libelle: string) =>
    [...racine.querySelectorAll<HTMLButtonElement>('button')].find(
      (element) => texte(element) === libelle,
    );

  it('Chargement : squelette de liste, `aria-busy`', async () => {
    await ouvrir();
    expect(
      racine.querySelector('[aria-busy="true"] app-squelette .squelette--ligne'),
    ).not.toBeNull();
    serveur.expectOne({ method: 'GET', url: URL_HISTORIQUE }).flush([]);
    await stabiliser();
    expect(racine.querySelector('app-squelette')).toBeNull();
    expect(racine.querySelector('[aria-busy="true"]')).toBeNull();
  });

  it('Historique : une Ligne par Fiche dans l’ordre reçu, « Fiche thématique » au-dessus', async () => {
    await ouvrirAvec([LOUP, AUTOMNE, SELECTION]);

    expect(lignes().map((ligne) => texte(ligne.querySelector('.ligne__titre')))).toEqual([
      'Loup',
      'automne',
      'Sans titre',
    ]);
    expect(lignes().map((ligne) => texte(ligne.querySelector('.ligne__meta')))).toEqual([
      'Cartes · Préparation « Loup » · 7 décembre 2026',
      'Planche de catégorisation · Fiche thématique : automne, GS · 5 décembre 2026',
      'Liste illustrée · Sélection de 12 images · 30 novembre 2026',
    ]);
    expect(lignes().map((ligne) => refaire(ligne).getAttribute('aria-label'))).toEqual([
      'Refaire Loup, 7 décembre 2026',
      'Refaire automne, 5 décembre 2026',
      'Refaire Sans titre, 30 novembre 2026',
    ]);
    expect(lignes().every((ligne) => texte(refaire(ligne)) === 'Refaire')).toBe(true);
    expect(
      lignes().every((ligne) => !refaire(ligne).disabled && refaire(ligne).tabIndex >= 0),
    ).toBe(true);

    const thematique = racine.querySelector<HTMLAnchorElement>('.fiches__actions a')!;
    expect(texte(thematique)).toBe('Fiche thématique');
    expect(thematique.getAttribute('href')).toBe('/fiches/generer?source=thematique');
    expect(
      thematique.compareDocumentPosition(racine.querySelector('.historique')!) &
        Node.DOCUMENT_POSITION_FOLLOWING,
    ).toBeTruthy();
    expect(racine.querySelector('app-etat-vide')).toBeNull();
  });

  it('Vide : État vide « Pas encore de fiche. » avec « Fiche thématique »', async () => {
    await ouvrirAvec([]);
    expect(racine.querySelector('app-etat-vide')?.textContent).toContain('Pas encore de fiche.');
    const lien = [...racine.querySelectorAll<HTMLAnchorElement>('app-etat-vide a')].find(
      (element) => texte(element) === 'Fiche thématique',
    )!;
    expect(lien.getAttribute('href')).toBe('/fiches/generer?source=thematique');
    expect(lignes()).toHaveLength(0);

    lien.click();
    await harnais.fixture.whenStable();
    expect(adresse()).toBe('/fiches/generer?source=thematique');
  });

  it('Source supprimée : phrase liée à « Refaire » indisponible, un clic ne navigue pas', async () => {
    await ouvrirAvec([{ ...LOUP, sourceDisponible: false }]);
    const [ligne] = lignes();
    const phrase = ligne.querySelector('.ligne__indisponible')!;
    expect(texte(phrase)).toBe('Source supprimée');
    expect(texte(ligne.querySelector('.ligne__meta'))).toBe(
      'Cartes · Préparation « Loup » · 7 décembre 2026 · Source supprimée',
    );
    const bouton = refaire(ligne);
    expect(bouton.getAttribute('aria-disabled')).toBe('true');
    expect(bouton.getAttribute('aria-describedby')).toBe(phrase.id);

    bouton.click();
    await stabiliser();
    expect(adresse()).toBe('/fiches');
  });

  it('Échec puis « Réessayer » : Bandeau d’erreur, puis nouvelle lecture et Lignes', async () => {
    await ouvrir();
    serveur
      .expectOne({ method: 'GET', url: URL_HISTORIQUE })
      .flush(null, { status: 503, statusText: 'Service Unavailable' });
    await stabiliser();
    expect(texte(racine.querySelector('app-bandeau-erreur [role="alert"]'))).toBe(
      MESSAGES_PAR_CODE['erreur.interne'],
    );
    expect(lignes()).toHaveLength(0);
    expect(racine.querySelector('app-etat-vide')).toBeNull();

    bouton('Réessayer')!.click();
    await stabiliser();
    expect(racine.querySelector('app-squelette')).not.toBeNull();
    serveur.expectOne({ method: 'GET', url: URL_HISTORIQUE }).flush([LOUP]);
    await stabiliser();
    expect(racine.querySelector('app-bandeau-erreur')).toBeNull();
    expect(lignes()).toHaveLength(1);
  });

  it('Page quittée pendant la lecture : rien n’est écrit', async () => {
    await ouvrir();
    const hote = racine;
    const lecture = serveur.expectOne({ method: 'GET', url: URL_HISTORIQUE });
    await harnais.navigateByUrl('/ailleurs');
    lecture.flush([LOUP]);
    await stabiliser();
    expect(hote.querySelector('.ligne')).toBeNull();
    expect(hote.querySelector('app-bandeau-erreur')).toBeNull();
    expect(harnais.routeNativeElement!.querySelector('.ligne')).toBeNull();
  });

  it('Échec : « Fermer » sans historique laisse le Bandeau et « Réessayer »', async () => {
    await ouvrir();
    serveur
      .expectOne({ method: 'GET', url: URL_HISTORIQUE })
      .flush(null, { status: 503, statusText: 'Service Unavailable' });
    await stabiliser();
    racine.querySelector<HTMLButtonElement>('app-bandeau-erreur [aria-label="Fermer"]')!.click();
    await stabiliser();
    expect(racine.querySelector('app-bandeau-erreur')).not.toBeNull();
    expect(bouton('Réessayer')).toBeDefined();
  });

  it('« Réessayer » répété : la réponse d’une lecture dépassée n’écrit rien', async () => {
    await ouvrir();
    serveur
      .expectOne({ method: 'GET', url: URL_HISTORIQUE })
      .flush(null, { status: 503, statusText: 'Service Unavailable' });
    await stabiliser();
    bouton('Réessayer')!.click();
    bouton('Réessayer')!.click();
    await stabiliser();
    const [ancienne, recente] = serveur.match({ method: 'GET', url: URL_HISTORIQUE });
    recente.flush([LOUP]);
    await stabiliser();
    expect(lignes()).toHaveLength(1);
    expect(racine.querySelector('app-squelette')).toBeNull();
    ancienne.flush([]);
    await stabiliser();
    expect(lignes()).toHaveLength(1);
    expect(racine.querySelector('app-etat-vide')).toBeNull();
  });

  it('Source inutilisable (Préparation sans identifiant, sélection vide) : « Refaire » indisponible', async () => {
    await ouvrirAvec([
      { ...LOUP, source: { type: 'preparation', preparationId: null, libelle: 'Loup' } },
      { ...SELECTION, source: { type: 'selection', imageIds: [] } },
    ]);
    for (const ligne of lignes()) {
      const phrase = ligne.querySelector('.ligne__indisponible')!;
      expect(refaire(ligne).getAttribute('aria-disabled')).toBe('true');
      expect(refaire(ligne).getAttribute('aria-describedby')).toBe(phrase.id);
      refaire(ligne).click();
    }
    await stabiliser();
    expect(adresse()).toBe('/fiches');
  });

  it('Refaire une Préparation : `?preparation=<id>&fiche=<id>`', async () => {
    await ouvrirAvec([LOUP, AUTOMNE, SELECTION]);
    refaire(lignes()[0]).click();
    await stabiliser();
    expect(adresse()).toBe(`/fiches/generer?preparation=${PREPARATION}&fiche=${LOUP.id}`);
  });

  it('Refaire une thématique : adresse de la source et `fiche`', async () => {
    await ouvrirAvec([LOUP, AUTOMNE, SELECTION]);
    refaire(lignes()[1]).click();
    await stabiliser();
    expect(adresse()).toBe(
      `/fiches/generer?source=thematique&provenance=tout&section=gs&themeId=${THEME}&fiche=${AUTOMNE.id}`,
    );
  });

  it('Refaire une sélection : `?images=<ids dans l’ordre>&fiche=<id>`', async () => {
    await ouvrirAvec([LOUP, AUTOMNE, SELECTION]);
    refaire(lignes()[2]).click();
    await stabiliser();
    const router = TestBed.inject(Router);
    const arbre = router.parseUrl(router.url);
    expect(arbre.queryParams).toEqual({ images: IMAGES.join(','), fiche: SELECTION.id });
  });

  it('Geste concurrent : un double clic sur « Refaire » ne navigue qu’une fois', async () => {
    await ouvrirAvec([LOUP]);
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate');
    const bouton = refaire(lignes()[0]);
    bouton.click();
    bouton.click();
    await stabiliser();
    expect(navigate).toHaveBeenCalledTimes(1);
    expect(adresse()).toBe(`/fiches/generer?preparation=${PREPARATION}&fiche=${LOUP.id}`);
  });
});
