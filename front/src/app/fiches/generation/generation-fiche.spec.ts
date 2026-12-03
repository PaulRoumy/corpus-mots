import { LiveAnnouncer } from '@angular/cdk/a11y';
import { provideHttpClient } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
  TestRequest,
} from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MATERIAL_ANIMATIONS } from '@angular/material/core';
import { provideRouter } from '@angular/router';
import { ApercuFicheDto } from '../../api/models/apercu-fiche-dto';
import { ApercuFicheResultatDto } from '../../api/models/apercu-fiche-resultat-dto';
import { CarteFicheDto } from '../../api/models/carte-fiche-dto';
import { MESSAGES_PAR_CODE } from '../../commun/erreurs/message-erreur';
import { provideIcones } from '../../commun/icones';
import {
  annonceRetablissement,
  annonceRetrait,
  GenerationFiche,
  MESSAGE_PREPARATION_ABSENTE,
} from './generation-fiche';

const ID = '0190f0a0-0000-7000-8000-00000000d001';
const URL_APERCU = '/api/fiches/apercu';
const FORMES = ['galette', 'four', 'lapin', 'loup', 'ours', 'renard'];
const idMot = (forme: string) =>
  `0190f0a0-0000-7000-8000-0000000f${String(FORMES.indexOf(forme) + 1).padStart(4, '0')}`;

/** Aperçu de « Roule galette » : les Mots non exclus, en cadres « à illustrer », `cartesParPage` par page. */
function resultat(corps: ApercuFicheDto, ordre: string[] = FORMES): ApercuFicheResultatDto {
  const exclus = new Set(corps.motsExclus ?? []);
  const cartes: CarteFicheDto[] = ordre
    .filter((forme) => !exclus.has(idMot(forme)))
    .map((forme) => ({
      motPreparationId: idMot(forme),
      forme,
      article: forme === 'loup' ? 'le' : null,
      cadreVide: 'a_illustrer',
    }));
  const pages = [];
  for (let debut = 0; debut < cartes.length; debut += corps.cartesParPage) {
    pages.push({
      numero: pages.length + 1,
      cartes: cartes.slice(debut, debut + corps.cartesParPage),
    });
  }
  return {
    titre: 'Roule galette',
    nombreImagesSupprimees: 0,
    credits: [],
    mots: FORMES.map((forme) => ({
      motPreparationId: idMot(forme),
      forme,
      selectionne: !exclus.has(idMot(forme)),
    })),
    pages,
  };
}

describe('GenerationFiche', () => {
  let fixture: ComponentFixture<GenerationFiche>;
  let racine: HTMLElement;
  let serveur: HttpTestingController;
  const announce = vi.fn(() => Promise.resolve());

  const tour = () => new Promise((fin) => setTimeout(fin));

  async function stabiliser() {
    await tour();
    await fixture.whenStable();
    await tour();
  }

  async function monter(preparation: string | null = ID) {
    fixture = TestBed.createComponent(GenerationFiche);
    if (preparation !== null) {
      fixture.componentRef.setInput('preparation', preparation);
    }
    racine = fixture.nativeElement as HTMLElement;
    await stabiliser();
  }

  beforeEach(() => {
    announce.mockClear();
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        provideIcones(),
        { provide: MATERIAL_ANIMATIONS, useValue: { animationsDisabled: true } },
        { provide: LiveAnnouncer, useValue: { announce } },
      ],
    });
    serveur = TestBed.inject(HttpTestingController);
  });

  afterEach(() => serveur.verify());

  const texte = (element: Element | null | undefined) =>
    element?.textContent?.replace(/\s+/g, ' ').trim();
  const requete = () => serveur.expectOne({ method: 'POST', url: URL_APERCU });
  const corps = (attendue: TestRequest) => attendue.request.body as ApercuFicheDto;
  async function repondre(attendue: TestRequest, ordre?: string[]) {
    attendue.flush(resultat(corps(attendue), ordre));
    await stabiliser();
  }
  const pages = () => [...racine.querySelectorAll('.page-export')];
  const bouton = (libelle: string) =>
    [...racine.querySelectorAll<HTMLButtonElement>('button')].find(
      (element) => texte(element) === libelle || element.getAttribute('aria-label') === libelle,
    )!;
  const caseMot = (forme: string) =>
    [...racine.querySelectorAll('mat-checkbox')]
      .find((element) => texte(element) === forme)!
      .querySelector<HTMLInputElement>('input')!;
  const champTitre = () => racine.querySelector<HTMLInputElement>('app-reglages-fiche input')!;
  const titrePage = () => texte(racine.querySelector('.page-export__titre'));
  const bandeau = () => texte(racine.querySelector('app-bandeau-erreur [role="alert"]'));
  const liens = () => [...racine.querySelectorAll('a')].map((lien) => texte(lien));

  async function ouvrir() {
    await monter();
    await repondre(requete());
  }

  async function cliquer(element: HTMLElement) {
    element.click();
    await stabiliser();
  }

  it('Ouverture : demande l’Aperçu par défaut, préremplit le titre et montre deux pages', async () => {
    await monter();
    expect(racine.querySelector('app-squelette')).not.toBeNull();
    const premiere = requete();
    expect(corps(premiere)).toEqual({
      preparationId: ID,
      tri: 'saisie',
      cartesParPage: 4,
      motsExclus: [],
    });
    await repondre(premiere);

    expect(racine.querySelector('app-squelette')).toBeNull();
    expect(texte(racine.querySelector('h1'))).toBe('Générer une fiche');
    expect(liens()).toContain('Retour à la préparation');
    expect(champTitre().value).toBe('Roule galette');
    expect(pages()).toHaveLength(2);
    expect(titrePage()).toBe('Roule galette');
    expect(pages()[1].querySelector('.page-export__titre')).toBeNull();
    expect(bouton('Ordre de saisie').getAttribute('aria-pressed')).toBe('true');
    expect(bouton('4').getAttribute('aria-pressed')).toBe('true');
  });

  it('Réglage : chaque puce relance l’Aperçu avec les réglages courants', async () => {
    await ouvrir();

    await cliquer(bouton('Ordre alphabétique'));
    const alphabetique = requete();
    expect(corps(alphabetique)).toMatchObject({ tri: 'alphabetique', cartesParPage: 4 });
    await repondre(alphabetique);

    await cliquer(bouton('8'));
    const huit = requete();
    expect(corps(huit)).toMatchObject({ tri: 'alphabetique', cartesParPage: 8 });
    await repondre(huit);
    expect(pages()).toHaveLength(1);
    expect(bouton('8').getAttribute('aria-pressed')).toBe('true');
  });

  it('Retrait : exclut le Mot, décoche sa case et l’annonce aussitôt', async () => {
    await ouvrir();

    await cliquer(bouton('Retirer « four » de la fiche'));
    const retrait = requete();
    expect(corps(retrait).motsExclus).toEqual([idMot('four')]);
    expect(caseMot('four').checked).toBe(false);
    expect(announce).toHaveBeenCalledExactlyOnceWith(annonceRetrait('four'), 'polite');
    expect(annonceRetrait('four')).toBe('« four » retiré de la fiche.');
    await repondre(retrait);
    expect(announce).toHaveBeenCalledTimes(1);
    expect(racine.querySelector('[aria-label="Retirer « four » de la fiche"]')).toBeNull();
  });

  it('Retrait : deux retraits rapides sont annoncés tous les deux', async () => {
    await ouvrir();

    bouton('Retirer « four » de la fiche').click();
    bouton('Retirer « loup » de la fiche').click();
    await stabiliser();
    expect(announce.mock.calls).toEqual([
      [annonceRetrait('four'), 'polite'],
      [annonceRetrait('loup'), 'polite'],
    ]);
    const requetes = serveur.match({ method: 'POST', url: URL_APERCU });
    expect(corps(requetes.at(-1)!).motsExclus).toEqual([idMot('four'), idMot('loup')]);
    for (const attendue of requetes) {
      await repondre(attendue);
    }
  });

  it('Rétablir : la case recochée relance l’Aperçu sans le Mot exclu et l’annonce', async () => {
    await ouvrir();
    await cliquer(bouton('Retirer « four » de la fiche'));
    await repondre(requete());
    announce.mockClear();

    await cliquer(caseMot('four'));
    const retablissement = requete();
    expect(corps(retablissement).motsExclus).toEqual([]);
    expect(announce).toHaveBeenCalledExactlyOnceWith(annonceRetablissement('four'), 'polite');
    expect(annonceRetablissement('four')).toBe('« four » remis dans la fiche.');
    await repondre(retablissement);
    expect(caseMot('four').checked).toBe(true);
  });

  it('Geste concurrent : un double clic sur « Retirer » n’exclut le Mot qu’une fois', async () => {
    await ouvrir();

    const retirer = bouton('Retirer « four » de la fiche');
    retirer.click();
    retirer.click();
    await stabiliser();
    const retrait = requete();
    expect(corps(retrait).motsExclus).toEqual([idMot('four')]);
    await repondre(retrait);
  });

  it('Sélection vide : « Aucune image » remplace les pages', async () => {
    await ouvrir();
    for (const forme of FORMES) {
      await cliquer(caseMot(forme));
      await repondre(requete());
    }
    expect(pages()).toHaveLength(0);
    expect(texte(racine.querySelector('app-etat-vide'))).toBe('Aucune image');
  });

  it('Titre : le titre modifié s’affiche sur la première page, sans requête, et survit au rechargement', async () => {
    await ouvrir();
    champTitre().value = 'Les animaux';
    champTitre().dispatchEvent(new Event('input'));
    await stabiliser();
    expect(titrePage()).toBe('Les animaux');
    serveur.expectNone(URL_APERCU);

    await cliquer(bouton('8'));
    await repondre(requete());
    expect(champTitre().value).toBe('Les animaux');
    expect(titrePage()).toBe('Les animaux');
  });

  it('Introuvable : 404, Bandeau sans « Réessayer », lien « Retour aux préparations »', async () => {
    await monter();
    requete().flush({ code: 'ressource.introuvable' }, { status: 404, statusText: 'Not Found' });
    await stabiliser();
    expect(bandeau()).toBe(MESSAGES_PAR_CODE['ressource.introuvable']);
    expect(bouton('Réessayer')).toBeUndefined();
    expect(liens()).toEqual(['Retour aux préparations']);

    await cliquer(bouton('Fermer'));
    expect(bandeau()).toBeUndefined();
    expect(liens()).toEqual(['Retour aux préparations']);
  });

  it('Introuvable : sans paramètre `preparation`, aucune requête et un lien de retour', async () => {
    await monter(null);
    serveur.expectNone(URL_APERCU);
    expect(bandeau()).toBe(MESSAGE_PREPARATION_ABSENTE);
    expect(bouton('Réessayer')).toBeUndefined();
    expect(liens()).toEqual(['Retour aux préparations']);

    await cliquer(bouton('Fermer'));
    expect(liens()).toEqual(['Retour aux préparations']);
  });

  it('Échec au premier chargement : « Fermer » laisse le Bandeau, « Réessayer » reste accessible', async () => {
    await monter();
    requete().flush(null, { status: 503, statusText: 'Service Unavailable' });
    await stabiliser();
    expect(bandeau()).toBe(MESSAGES_PAR_CODE['erreur.interne']);

    await cliquer(bouton('Fermer'));
    expect(bandeau()).toBe(MESSAGES_PAR_CODE['erreur.interne']);
    expect(liens()).toEqual(['Retour à la préparation']);

    await cliquer(bouton('Réessayer'));
    await repondre(requete());
    expect(bandeau()).toBeUndefined();
    expect(pages()).toHaveLength(2);
  });

  it('Réponses croisées : seule la réponse de la dernière requête s’affiche', async () => {
    await ouvrir();
    await cliquer(bouton('Ordre alphabétique'));
    await cliquer(bouton('8'));
    const [alphabetique, huit] = serveur.match({ method: 'POST', url: URL_APERCU });
    expect(racine.querySelector('app-apercu-fiche section')!.getAttribute('aria-busy')).toBe(
      'true',
    );

    await repondre(huit);
    await repondre(alphabetique);
    expect(pages()).toHaveLength(1);
    expect(racine.querySelector('app-apercu-fiche section')!.getAttribute('aria-busy')).toBe(
      'false',
    );
  });

  it('Page quittée : la réponse arrivée après la destruction n’écrit ni n’annonce rien', async () => {
    await ouvrir();
    await cliquer(bouton('8'));
    const huit = requete();
    fixture.destroy();
    huit.flush(resultat(corps(huit)));
    await tour();
    expect(announce).not.toHaveBeenCalled();
    expect(racine.querySelectorAll('.page-export')).toHaveLength(2);
  });

  it('Échec puis Réessayer : la requête rejouée porte les réglages courants', async () => {
    await ouvrir();
    await cliquer(bouton('Ordre alphabétique'));
    requete().flush(null, { status: 503, statusText: 'Service Unavailable' });
    await stabiliser();
    expect(bandeau()).toBe(MESSAGES_PAR_CODE['erreur.interne']);
    expect(pages()).toHaveLength(2);

    await cliquer(bouton('2'));
    requete().flush(null, { status: 503, statusText: 'Service Unavailable' });
    await stabiliser();
    // La grille suit l'Aperçu affiché (4 cartes par page, 2×2), pas le réglage courant.
    const grille = pages()[0].querySelector<HTMLElement>('.page-export__cartes')!;
    expect(grille.style.gridTemplateColumns).toBe('repeat(2, minmax(0, 1fr))');
    expect(grille.style.gridTemplateRows).toBe('repeat(2, minmax(0, 1fr))');

    await cliquer(bouton('Réessayer'));
    const rejouee = requete();
    expect(corps(rejouee)).toMatchObject({ tri: 'alphabetique', cartesParPage: 2 });
    await repondre(rejouee);
    expect(bandeau()).toBeUndefined();
    expect(pages()).toHaveLength(3);
    expect(bouton('2').getAttribute('aria-pressed')).toBe('true');
  });

  /** Lignes de la carte d'un Mot : classe d'Écriture et texte. */
  const lignes = (forme: string) =>
    [
      ...racine
        .querySelector(`[aria-label="Retirer « ${forme} » de la fiche"]`)!
        .closest('figure')!
        .querySelectorAll('.carte-fiche__ligne'),
    ].map(
      (ligne) =>
        `${[...ligne.classList].find((nom) => nom.startsWith('carte-fiche__ligne--'))} ${texte(ligne)}`,
    );
  const interrupteur = () => racine.querySelector<HTMLButtonElement>('[role="switch"]')!;

  it('Écritures : Script et Cursive par défaut, changées sans requête ni article au back', async () => {
    await ouvrir();
    expect(lignes('loup')).toEqual([
      'carte-fiche__ligne--script loup',
      'carte-fiche__ligne--cursive loup',
    ]);
    expect(interrupteur().getAttribute('aria-checked')).toBe('false');

    await cliquer(bouton('Arial'));
    await cliquer(bouton('Capitales'));
    await cliquer(interrupteur());
    serveur.expectNone(URL_APERCU);
    expect(lignes('loup')).toEqual([
      'carte-fiche__ligne--capitales LE LOUP',
      'carte-fiche__ligne--script le loup',
      'carte-fiche__ligne--cursive le loup',
      'carte-fiche__ligne--arial le loup',
    ]);
    expect(lignes('four')).toEqual([
      'carte-fiche__ligne--capitales FOUR',
      'carte-fiche__ligne--script four',
      'carte-fiche__ligne--cursive four',
      'carte-fiche__ligne--arial four',
    ]);
  });

  it('Réglage pendant une requête : une Écriture changée n’ajoute aucune requête et s’applique à l’Aperçu affiché', async () => {
    await ouvrir();
    await cliquer(bouton('Ordre alphabétique'));
    const alphabetique = requete();

    await cliquer(bouton('Cursive'));
    serveur.expectNone(URL_APERCU);
    expect(lignes('loup')).toEqual(['carte-fiche__ligne--script loup']);

    await repondre(alphabetique);
    serveur.expectNone(URL_APERCU);
    expect(lignes('loup')).toEqual(['carte-fiche__ligne--script loup']);
  });

  it('Geste concurrent : un double clic sur « Capitales » la coche puis la décoche, sans requête', async () => {
    await ouvrir();
    const capitales = bouton('Capitales');
    capitales.click();
    capitales.click();
    await stabiliser();
    serveur.expectNone(URL_APERCU);
    expect(capitales.getAttribute('aria-pressed')).toBe('false');
    expect(lignes('loup')).toEqual([
      'carte-fiche__ligne--script loup',
      'carte-fiche__ligne--cursive loup',
    ]);
  });

  it('Sans texte : aucune ligne, puis Script et Cursive remises, sans requête', async () => {
    await ouvrir();
    await cliquer(bouton('Sans texte'));
    serveur.expectNone(URL_APERCU);
    expect(lignes('loup')).toEqual([]);
    expect(racine.querySelector('figcaption')).toBeNull();
    expect(bouton('Script').disabled).toBe(true);

    await cliquer(bouton('Sans texte'));
    expect(lignes('loup')).toEqual([
      'carte-fiche__ligne--script loup',
      'carte-fiche__ligne--cursive loup',
    ]);
  });

  it('Échec puis Réessayer : Écritures et article conservés, la requête ne porte que tri, cartes et exclus', async () => {
    await ouvrir();
    await cliquer(bouton('Capitales'));
    await cliquer(interrupteur());
    await cliquer(bouton('Ordre alphabétique'));
    requete().flush(null, { status: 503, statusText: 'Service Unavailable' });
    await stabiliser();

    await cliquer(bouton('Réessayer'));
    const rejouee = requete();
    expect(Object.keys(corps(rejouee)).sort()).toEqual([
      'cartesParPage',
      'motsExclus',
      'preparationId',
      'tri',
    ]);
    await repondre(rejouee);
    expect(bouton('Capitales').getAttribute('aria-pressed')).toBe('true');
    expect(interrupteur().getAttribute('aria-checked')).toBe('true');
    expect(lignes('loup')).toEqual([
      'carte-fiche__ligne--capitales LE LOUP',
      'carte-fiche__ligne--script le loup',
      'carte-fiche__ligne--cursive le loup',
    ]);
  });
});
