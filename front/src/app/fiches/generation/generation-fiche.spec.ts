import { LiveAnnouncer } from '@angular/cdk/a11y';
import { provideHttpClient } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
  TestRequest,
} from '@angular/common/http/testing';
import { signal, WritableSignal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MATERIAL_ANIMATIONS } from '@angular/material/core';
import { provideRouter, Router, withComponentInputBinding } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { ApercuFicheDto } from '../../api/models/apercu-fiche-dto';
import { ApercuFicheResultatDto } from '../../api/models/apercu-fiche-resultat-dto';
import { CarteFicheDto } from '../../api/models/carte-fiche-dto';
import { INDICATION_FICHE_TROP_GRANDE } from '../../banque/banque';
import { MESSAGE_RESEAU, MESSAGES_PAR_CODE } from '../../commun/erreurs/message-erreur';
import { provideIcones } from '../../commun/icones';
import { Annuaire } from '../../commun/annuaire';
import { CompteCourant } from '../../commun/compte-courant';
import { ExportFicheDto } from '../../api/models/export-fiche-dto';
import { FicheHistoriqueDto } from '../../api/models/fiche-historique-dto';
import {
  AUCUNE_MENTION,
  LIBELLE_DIAPOSITIVE_CREDITS,
  LIGNES_PAR_PAGE_LISTE,
  LIGNES_PAR_PAGE_PLANCHE,
  TITRE_DIAPOSITIVE_CREDITS,
} from './apercu-fiche';
import {
  ANNONCE_EXPORT_POWERPOINT,
  ANNONCE_EXPORT_WORD,
  annonceRetablissement,
  DELAI_REVOCATION_URL_EXPORT_MS,
  annonceRetrait,
  GenerationFiche,
  imagesDeLUrl,
  MESSAGE_SOURCE_ABSENTE,
  provenanceFicheDeLUrl,
  NOM_FICHIER_POWERPOINT_PAR_DEFAUT,
  nomFichierExport,
} from './generation-fiche';
import { MESSAGE_FICHE_TRONQUEE } from './reglages-fiche';

const ID = '0190f0a0-0000-7000-8000-00000000d001';
const URL_APERCU = '/api/fiches/apercu';
const URL_HISTORIQUE = '/api/fiches';
const FORMES = ['galette', 'four', 'lapin', 'loup', 'ours', 'renard'];
const idMot = (forme: string) =>
  `0190f0a0-0000-7000-8000-0000000f${String(FORMES.indexOf(forme) + 1).padStart(4, '0')}`;

/**
 * Aperçu de « Roule galette » : les Mots non exclus, en cadres « à illustrer », `cartesParPage` par page
 * (`LIGNES_PAR_PAGE_LISTE` pour la liste illustrée).
 */
function resultat(corps: ApercuFicheDto, ordre: string[] = FORMES): ApercuFicheResultatDto {
  const exclus = new Set(corps.motsExclus ?? []);
  const cartes: CarteFicheDto[] = ordre
    .filter((forme) => !exclus.has(idMot(forme)))
    .map((forme) => ({
      motPreparationId: idMot(forme),
      forme,
      article: forme === 'loup' ? 'le' : null,
      cadreVide: 'a_illustrer',
      autresImages: [],
    }));
  const parPage =
    corps.modele === 'liste'
      ? LIGNES_PAR_PAGE_LISTE
      : corps.modele === 'planche'
        ? LIGNES_PAR_PAGE_PLANCHE
        : corps.cartesParPage;
  const pages = [];
  for (let debut = 0; debut < cartes.length; debut += parPage) {
    pages.push({
      numero: pages.length + 1,
      cartes: cartes.slice(debut, debut + parPage),
    });
  }
  return {
    titre: 'Roule galette',
    nombreImagesSupprimees: 0,
    tronquee: false,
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

  /** Monte la page ; l'historique (story 4.7) répond `historique`, ou reste en attente avec `null`. */
  async function monter(
    preparation: string | null = ID,
    historique: FicheHistoriqueDto[] | null = [],
    fiche?: string,
  ) {
    fixture = TestBed.createComponent(GenerationFiche);
    if (preparation !== null) {
      fixture.componentRef.setInput('preparation', preparation);
    }
    if (fiche !== undefined) {
      fixture.componentRef.setInput('fiche', fiche);
    }
    racine = fixture.nativeElement as HTMLElement;
    await stabiliser();
    if (historique !== null) {
      serveur.expectOne({ method: 'GET', url: URL_HISTORIQUE }).flush(historique);
      await stabiliser();
    }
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
      modele: 'cartes',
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
    expect(bandeau()).toBe(MESSAGE_SOURCE_ABSENTE);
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

  it('Échec puis Réessayer : Écritures et article conservés, la requête ne porte que Modèle, tri, cartes et exclus', async () => {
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
      'modele',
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

  describe('Modèle (liste illustrée)', () => {
    const groupeCartesParPage = () => racine.querySelector('#reglages-cartes');
    const grille = () => pages()[0].querySelector<HTMLElement>('.page-export__cartes')!;
    const figures = () => [...racine.querySelectorAll('app-apercu-fiche figure')];
    const enLignes = () =>
      figures().length > 0 &&
      figures().every((figure) => figure.classList.contains('carte-fiche--ligne'));

    async function choisirListe() {
      await cliquer(bouton('Liste illustrée'));
      const liste = requete();
      expect(corps(liste).modele).toBe('liste');
      await repondre(liste);
    }

    it('Défaut : « Cartes » pressée, Aperçu des cartes, « Cartes par page » visible', async () => {
      await monter();
      const premiere = requete();
      expect(corps(premiere).modele).toBe('cartes');
      await repondre(premiere);
      expect(bouton('Cartes').getAttribute('aria-pressed')).toBe('true');
      expect(bouton('Liste illustrée').getAttribute('aria-pressed')).toBe('false');
      expect(groupeCartesParPage()).not.toBeNull();
      expect(enLignes()).toBe(false);
    });

    it('Choisir la liste : nouvel Aperçu `liste`, « Cartes par page » masqué, une colonne de 8 lignes', async () => {
      await ouvrir();
      await choisirListe();
      expect(bouton('Liste illustrée').getAttribute('aria-pressed')).toBe('true');
      expect(bouton('Cartes').getAttribute('aria-pressed')).toBe('false');
      expect(groupeCartesParPage()).toBeNull();
      expect(bouton('4')).toBeUndefined();
      expect(pages()).toHaveLength(1);
      expect(grille().style.gridTemplateColumns).toBe('repeat(1, minmax(0, 1fr))');
      expect(grille().style.gridTemplateRows).toBe('repeat(8, minmax(0, 1fr))');
      expect(figures()).toHaveLength(FORMES.length);
      expect(enLignes()).toBe(true);
    });

    it('Retour aux cartes : `cartesParPage` choisi avant conservé, « Cartes par page » de nouveau visible', async () => {
      await ouvrir();
      await cliquer(bouton('6'));
      await repondre(requete());
      await choisirListe();
      expect(groupeCartesParPage()).toBeNull();

      await cliquer(bouton('Cartes'));
      const cartes = requete();
      expect(corps(cartes)).toMatchObject({ modele: 'cartes', cartesParPage: 6 });
      await repondre(cartes);
      expect(groupeCartesParPage()).not.toBeNull();
      expect(bouton('6').getAttribute('aria-pressed')).toBe('true');
      expect(grille().style.gridTemplateRows).toBe('repeat(3, minmax(0, 1fr))');
      expect(enLignes()).toBe(false);
    });

    it('Sans texte : Images seules, colonne de droite vide', async () => {
      await ouvrir();
      await choisirListe();
      await cliquer(bouton('Sans texte'));
      serveur.expectNone(URL_APERCU);
      expect(enLignes()).toBe(true);
      expect(racine.querySelectorAll('app-apercu-fiche figcaption')).toHaveLength(0);
      expect(racine.querySelectorAll('app-apercu-fiche .carte-fiche__zone')).toHaveLength(
        FORMES.length,
      );
    });

    it('Retrait : « Retirer » sur une ligne, annonce et nouvel Aperçu de liste', async () => {
      await ouvrir();
      await choisirListe();
      announce.mockClear();

      await cliquer(bouton('Retirer « four » de la fiche'));
      const retrait = requete();
      expect(corps(retrait)).toMatchObject({ modele: 'liste', motsExclus: [idMot('four')] });
      expect(announce).toHaveBeenCalledExactlyOnceWith(annonceRetrait('four'), 'polite');
      await repondre(retrait);
      expect(figures()).toHaveLength(FORMES.length - 1);
      expect(enLignes()).toBe(true);
    });

    it('Modèle changé pendant une requête : seul le dernier Aperçu s’affiche, en lignes', async () => {
      await ouvrir();
      await cliquer(bouton('8'));
      await cliquer(bouton('Liste illustrée'));
      const [huit, liste] = serveur.match({ method: 'POST', url: URL_APERCU });
      expect(corps(huit)).toMatchObject({ modele: 'cartes', cartesParPage: 8 });
      expect(corps(liste)).toMatchObject({ modele: 'liste', cartesParPage: 8 });

      await repondre(liste);
      await repondre(huit);
      expect(enLignes()).toBe(true);
      expect(grille().style.gridTemplateRows).toBe('repeat(8, minmax(0, 1fr))');
      expect(grille().style.gridTemplateColumns).toBe('repeat(1, minmax(0, 1fr))');
    });

    it('Échec puis Réessayer : la requête rejouée porte le Modèle du moment', async () => {
      await ouvrir();
      await cliquer(bouton('Liste illustrée'));
      requete().flush(null, { status: 503, statusText: 'Service Unavailable' });
      await stabiliser();
      expect(bandeau()).toBe(MESSAGES_PAR_CODE['erreur.interne']);
      // La grille suit l'Aperçu affiché (des cartes), pas le Modèle courant.
      expect(enLignes()).toBe(false);
      expect(grille().style.gridTemplateColumns).toBe('repeat(2, minmax(0, 1fr))');

      await cliquer(bouton('Réessayer'));
      const rejouee = requete();
      expect(corps(rejouee).modele).toBe('liste');
      await repondre(rejouee);
      expect(bandeau()).toBeUndefined();
      expect(enLignes()).toBe(true);
    });

    it('Geste concurrent : un double clic sur « Liste illustrée » ne fait qu’une requête, la puce reste pressée', async () => {
      await ouvrir();
      const liste = bouton('Liste illustrée');
      liste.click();
      liste.click();
      await stabiliser();
      const attendue = requete();
      expect(corps(attendue).modele).toBe('liste');
      await repondre(attendue);
      expect(bouton('Liste illustrée').getAttribute('aria-pressed')).toBe('true');
      serveur.expectNone(URL_APERCU);
    });

    it('Clavier : les puces « Modèle » sont des boutons focalisables, dans un groupe nommé, état exposé', async () => {
      await ouvrir();
      const groupe = racine.querySelector('[aria-labelledby="reglages-modele"]')!;
      expect(groupe.getAttribute('role')).toBe('group');
      expect(texte(racine.querySelector('#reglages-modele'))).toBe('Modèle');
      const puces = [...groupe.querySelectorAll<HTMLButtonElement>('button')];
      expect(puces.map((puce) => texte(puce))).toEqual([
        'Cartes',
        'Liste illustrée',
        "Fiche d'activité",
        'Planche de catégorisation',
      ]);
      for (const puce of puces) {
        expect(puce.disabled).toBe(false);
        expect(puce.tabIndex).toBe(0);
        puce.focus();
        expect(racine.ownerDocument.activeElement).toBe(puce);
        expect(puce.hasAttribute('aria-pressed')).toBe(true);
      }
      // Les Modèles précèdent les Écritures.
      const ecritures = racine.querySelector('[aria-labelledby="reglages-ecritures"]')!;
      expect(
        groupe.compareDocumentPosition(ecritures) & Node.DOCUMENT_POSITION_FOLLOWING,
      ).toBeTruthy();
    });
  });

  describe("Modèle (fiche d'activité)", () => {
    const groupeCartesParPage = () => racine.querySelector('#reglages-cartes');
    const grille = () => pages()[0].querySelector<HTMLElement>('.page-export__cartes')!;
    const champConsigne = () =>
      [...racine.querySelectorAll('app-reglages-fiche mat-form-field')]
        .find((champ) => texte(champ.querySelector('mat-label')) === 'Consigne (facultatif)')
        ?.querySelector<HTMLInputElement>('input');
    const bandeauxConsigne = () => [...racine.querySelectorAll('.page-export__consigne')];
    const enLignes = () =>
      racine.querySelector('app-apercu-fiche figure.carte-fiche--ligne') !== null;

    async function choisirActivite() {
      await cliquer(bouton("Fiche d'activité"));
      const activite = requete();
      expect(corps(activite).modele).toBe('activite');
      await repondre(activite);
    }

    async function saisirConsigne(valeur: string) {
      const champ = champConsigne()!;
      champ.value = valeur;
      champ.dispatchEvent(new Event('input'));
      await stabiliser();
    }

    it("Choisir l'activité : nouvel Aperçu `activite`, champ « Consigne », « Cartes par page » visible, bandeau puis grille sur chaque page", async () => {
      await ouvrir();
      expect(champConsigne()).toBeUndefined();
      await cliquer(bouton('6'));
      await repondre(requete());
      await choisirActivite();
      expect(bouton("Fiche d'activité").getAttribute('aria-pressed')).toBe('true');
      expect(champConsigne()).toBeDefined();
      expect(groupeCartesParPage()).not.toBeNull();
      expect(bouton('6').getAttribute('aria-pressed')).toBe('true');
      expect(pages()).toHaveLength(1);
      expect(bandeauxConsigne()).toHaveLength(pages().length);
      for (const page of pages()) {
        const contenu = [...page.querySelector('.page-export__contenu')!.children];
        const rangBandeau = contenu.findIndex((element) =>
          element.classList.contains('page-export__consigne'),
        );
        const rangGrille = contenu.findIndex((element) =>
          element.classList.contains('page-export__cartes'),
        );
        expect(rangBandeau).toBeGreaterThanOrEqual(0);
        expect(rangGrille).toBe(rangBandeau + 1);
      }
      expect(grille().style.gridTemplateColumns).toBe('repeat(2, minmax(0, 1fr))');
      expect(grille().style.gridTemplateRows).toBe('repeat(3, minmax(0, 1fr))');
      expect(enLignes()).toBe(false);
    });

    it('Saisir la consigne : le bandeau de chaque page affiche le texte, sans requête', async () => {
      await ouvrir();
      await choisirActivite();
      await cliquer(bouton('2'));
      await repondre(requete());
      expect(pages()).toHaveLength(3);
      await saisirConsigne('Colorie les fruits.');
      serveur.expectNone(URL_APERCU);
      expect(bandeauxConsigne().map((element) => texte(element))).toEqual([
        'Colorie les fruits.',
        'Colorie les fruits.',
        'Colorie les fruits.',
      ]);
    });

    it('Consigne vide : bandeau vide sur chaque page', async () => {
      await ouvrir();
      await choisirActivite();
      await saisirConsigne('Colorie.');
      await saisirConsigne('');
      serveur.expectNone(URL_APERCU);
      expect(bandeauxConsigne()).toHaveLength(pages().length);
      expect(bandeauxConsigne().every((element) => texte(element) === '')).toBe(true);
    });

    it('Limite : 250 caractères collés, le champ et le bandeau en gardent 200', async () => {
      await ouvrir();
      await choisirActivite();
      expect(champConsigne()!.getAttribute('maxlength')).toBe('200');
      await saisirConsigne('a'.repeat(250));
      expect(champConsigne()!.value).toHaveLength(200);
      expect(texte(bandeauxConsigne()[0])).toBe('a'.repeat(200));
      serveur.expectNone(URL_APERCU);
    });

    it("Retour aux cartes : champ masqué, pas de bandeau ; en revenant à l'activité, la consigne est intacte", async () => {
      await ouvrir();
      await choisirActivite();
      await saisirConsigne('Colorie les fruits.');

      await cliquer(bouton('Cartes'));
      await repondre(requete());
      expect(champConsigne()).toBeUndefined();
      expect(bandeauxConsigne()).toHaveLength(0);

      await choisirActivite();
      expect(champConsigne()!.value).toBe('Colorie les fruits.');
      expect(texte(bandeauxConsigne()[0])).toBe('Colorie les fruits.');
    });

    it("Modèle changé pendant une requête : seul le dernier Aperçu s'affiche, avec les bandeaux", async () => {
      await ouvrir();
      await cliquer(bouton('8'));
      await cliquer(bouton("Fiche d'activité"));
      const [huit, activite] = serveur.match({ method: 'POST', url: URL_APERCU });
      expect(corps(huit)).toMatchObject({ modele: 'cartes', cartesParPage: 8 });
      expect(corps(activite)).toMatchObject({ modele: 'activite', cartesParPage: 8 });

      await repondre(activite);
      // Réponse périmée qui, si elle s'affichait, donnerait 6 pages de cartes sans bandeau.
      huit.flush(resultat({ ...corps(huit), cartesParPage: 1 }));
      await stabiliser();
      expect(pages()).toHaveLength(1);
      expect(bandeauxConsigne()).toHaveLength(1);
      expect(grille().style.gridTemplateRows).toBe('repeat(4, minmax(0, 1fr))');
    });

    it('Échec puis Réessayer : la requête rejouée porte `modele: activite`', async () => {
      await ouvrir();
      await cliquer(bouton("Fiche d'activité"));
      requete().flush(null, { status: 503, statusText: 'Service Unavailable' });
      await stabiliser();
      expect(bandeau()).toBe(MESSAGES_PAR_CODE['erreur.interne']);
      // Le bandeau suit l'Aperçu affiché (des cartes), pas le Modèle courant.
      expect(bandeauxConsigne()).toHaveLength(0);

      await cliquer(bouton('Réessayer'));
      const rejouee = requete();
      expect(corps(rejouee).modele).toBe('activite');
      await repondre(rejouee);
      expect(bandeau()).toBeUndefined();
      expect(bandeauxConsigne()).toHaveLength(pages().length);
    });

    it("Geste concurrent : un double clic sur « Fiche d'activité » ne fait qu'une requête, la puce reste pressée", async () => {
      await ouvrir();
      const activite = bouton("Fiche d'activité");
      activite.click();
      activite.click();
      await stabiliser();
      const attendue = requete();
      expect(corps(attendue).modele).toBe('activite');
      await repondre(attendue);
      expect(bouton("Fiche d'activité").getAttribute('aria-pressed')).toBe('true');
      serveur.expectNone(URL_APERCU);
    });
  });

  describe('Modèle (planche de catégorisation)', () => {
    const MOI = '0190f0a0-0000-7000-8000-00000000e001';
    const image = (rang: number) => ({
      id: `0190f0a0-0000-7000-8000-00000000100${rang}`,
      proprietaireId: MOI,
      etat: 'versee' as const,
      reutilisable: true,
    });
    const urlFichier = (rang: number) => `/api/images/${image(rang).id}/fichier?taille=grande`;
    const original = { creer: URL.createObjectURL, revoquer: URL.revokeObjectURL };
    const groupeCartesParPage = () => racine.querySelector('#reglages-cartes');
    const grille = () => pages()[0].querySelector<HTMLElement>('.page-export__cartes')!;
    const figures = () => [...racine.querySelectorAll('app-apercu-fiche figure')];
    const enRangees = () =>
      figures().length > 0 &&
      figures().every((figure) => figure.classList.contains('carte-fiche--rangee'));
    const rangee = (forme: string) =>
      figures().find((figure) => texte(figure.querySelector('figcaption'))?.includes(forme))!;

    beforeEach(() => {
      URL.createObjectURL = vi.fn(() => 'blob:http://localhost/grande');
      URL.revokeObjectURL = vi.fn();
    });

    afterEach(() => {
      URL.createObjectURL = original.creer;
      URL.revokeObjectURL = original.revoquer;
    });

    /** Répond à un Aperçu de planche en remplaçant la carte de `forme` par `remplacement`. */
    async function repondreAvec(
      attendue: TestRequest,
      forme: string,
      remplacement: Partial<CarteFicheDto>,
    ) {
      const reponse = resultat(corps(attendue));
      for (const page of reponse.pages) {
        page.cartes = page.cartes.map((carte) =>
          carte.forme === forme ? { ...carte, ...remplacement } : carte,
        );
      }
      attendue.flush(reponse);
      await stabiliser();
    }

    async function choisirPlanche() {
      await cliquer(bouton('Planche de catégorisation'));
      const planche = requete();
      expect(corps(planche).modele).toBe('planche');
      return planche;
    }

    it('Choisir la planche : nouvel Aperçu `planche`, « Cartes par page » masqué, une colonne de 4 rangées', async () => {
      await ouvrir();
      await repondre(await choisirPlanche());
      expect(bouton('Planche de catégorisation').getAttribute('aria-pressed')).toBe('true');
      expect(bouton('Cartes').getAttribute('aria-pressed')).toBe('false');
      expect(groupeCartesParPage()).toBeNull();
      expect(pages()).toHaveLength(2);
      expect(grille().style.gridTemplateColumns).toBe('repeat(1, minmax(0, 1fr))');
      expect(grille().style.gridTemplateRows).toBe(
        `repeat(${LIGNES_PAR_PAGE_PLANCHE}, minmax(0, 1fr))`,
      );
      expect(pages().map((page) => page.querySelectorAll('figure').length)).toEqual([4, 2]);
      expect(enRangees()).toBe(true);
    });

    it('Rangée complète : le Mot à gauche, puis les 4 Images dans l’ordre, la liée d’abord, sans texte dessous', async () => {
      await ouvrir();
      await repondreAvec(await choisirPlanche(), 'four', {
        image: image(1),
        cadreVide: null,
        autresImages: [image(2), image(3), image(4)],
      });
      for (const rang of [1, 2, 3, 4]) {
        serveur.expectOne(urlFichier(rang)).flush(new Blob(['png'], { type: 'image/png' }));
      }
      await stabiliser();
      const four = rangee('four');
      expect(four.firstElementChild!.tagName).toBe('FIGCAPTION');
      expect(texte(four.querySelector('figcaption'))).toBe('four four');
      const images = [...four.querySelectorAll<HTMLImageElement>('.carte-fiche__cases img')];
      expect(images).toHaveLength(4);
      expect(images.every((element) => element.alt === 'four')).toBe(true);
      expect(texte(four.querySelector('.carte-fiche__cases'))).toBe('');
      expect(four.querySelector('.carte-fiche__cadre, .image-carte-fiche__cadre')).toBeNull();
    });

    it('Sans Image liée : les 2 autres Images, sans cadre vide', async () => {
      await ouvrir();
      await repondreAvec(await choisirPlanche(), 'four', {
        image: null,
        cadreVide: 'a_illustrer',
        autresImages: [image(2), image(3)],
      });
      serveur.expectOne(urlFichier(2)).flush(new Blob(['png'], { type: 'image/png' }));
      serveur.expectOne(urlFichier(3)).flush(new Blob(['png'], { type: 'image/png' }));
      await stabiliser();
      const four = rangee('four');
      expect(four.querySelectorAll('.carte-fiche__cases img')).toHaveLength(2);
      expect(four.querySelector('.carte-fiche__cadre')).toBeNull();
    });

    it('Rien à montrer : un cadre vide légendé « image supprimée »', async () => {
      await ouvrir();
      await repondreAvec(await choisirPlanche(), 'four', {
        image: null,
        cadreVide: 'image_supprimee',
        autresImages: [],
      });
      const four = rangee('four');
      expect(four.querySelectorAll('.carte-fiche__cadre')).toHaveLength(1);
      expect(texte(four.querySelector('.carte-fiche__legende'))).toBe('image supprimée');
      expect(four.querySelector('img')).toBeNull();
    });

    it('Fichier en échec : cadre vide sans légende dans la 3e case seulement', async () => {
      await ouvrir();
      await repondreAvec(await choisirPlanche(), 'four', {
        image: image(1),
        cadreVide: null,
        autresImages: [image(2), image(3), image(4)],
      });
      for (const rang of [1, 2, 4]) {
        serveur.expectOne(urlFichier(rang)).flush(new Blob(['png'], { type: 'image/png' }));
      }
      serveur
        .expectOne(urlFichier(3))
        .flush(new Blob(), { status: 503, statusText: 'Service Unavailable' });
      await stabiliser();
      const cases = [...rangee('four').querySelectorAll('.carte-fiche__case')];
      expect(cases).toHaveLength(4);
      expect(cases.map((element) => element.querySelector('img') !== null)).toEqual([
        true,
        true,
        false,
        true,
      ]);
      expect(cases[2].querySelector('.image-carte-fiche__cadre')).not.toBeNull();
      expect(rangee('four').querySelector('.carte-fiche__legende')).toBeNull();
    });

    it('Retour aux cartes : « Cartes par page » de nouveau visible, à 6, Aperçu avec `cartesParPage: 6`', async () => {
      await ouvrir();
      await cliquer(bouton('6'));
      await repondre(requete());
      await repondre(await choisirPlanche());
      expect(groupeCartesParPage()).toBeNull();

      await cliquer(bouton('Cartes'));
      const cartes = requete();
      expect(corps(cartes)).toMatchObject({ modele: 'cartes', cartesParPage: 6 });
      await repondre(cartes);
      expect(groupeCartesParPage()).not.toBeNull();
      expect(bouton('6').getAttribute('aria-pressed')).toBe('true');
      expect(enRangees()).toBe(false);
    });

    it("Planche puis fiche d'activité : bandeau sur chaque page, « Cartes par page » de retour avec sa valeur", async () => {
      await ouvrir();
      await cliquer(bouton('6'));
      await repondre(requete());
      await repondre(await choisirPlanche());
      expect(racine.querySelector('.page-export__consigne')).toBeNull();

      await cliquer(bouton("Fiche d'activité"));
      const activite = requete();
      expect(corps(activite)).toMatchObject({ modele: 'activite', cartesParPage: 6 });
      await repondre(activite);
      expect(groupeCartesParPage()).not.toBeNull();
      expect(bouton('6').getAttribute('aria-pressed')).toBe('true');
      expect(racine.querySelectorAll('.page-export__consigne')).toHaveLength(pages().length);
      expect(grille().style.gridTemplateRows).toBe('repeat(3, minmax(0, 1fr))');
      expect(enRangees()).toBe(false);
    });

    it('Retrait : « Retirer » sur une rangée, annonce et nouvel Aperçu de planche', async () => {
      await ouvrir();
      await repondre(await choisirPlanche());
      announce.mockClear();

      await cliquer(bouton('Retirer « four » de la fiche'));
      const retrait = requete();
      expect(corps(retrait)).toMatchObject({ modele: 'planche', motsExclus: [idMot('four')] });
      expect(announce).toHaveBeenCalledExactlyOnceWith(annonceRetrait('four'), 'polite');
      await repondre(retrait);
      expect(figures()).toHaveLength(FORMES.length - 1);
      expect(enRangees()).toBe(true);
    });

    it('Modèle changé pendant une requête : seul le dernier Aperçu s’affiche, en rangées', async () => {
      await ouvrir();
      await cliquer(bouton('8'));
      await cliquer(bouton('Planche de catégorisation'));
      const [huit, planche] = serveur.match({ method: 'POST', url: URL_APERCU });
      expect(corps(huit)).toMatchObject({ modele: 'cartes', cartesParPage: 8 });
      expect(corps(planche).modele).toBe('planche');

      await repondre(planche);
      await repondre(huit);
      expect(enRangees()).toBe(true);
      expect(grille().style.gridTemplateRows).toBe(
        `repeat(${LIGNES_PAR_PAGE_PLANCHE}, minmax(0, 1fr))`,
      );
      expect(grille().style.gridTemplateColumns).toBe('repeat(1, minmax(0, 1fr))');
    });

    it('Échec puis Réessayer : la requête rejouée porte `modele: planche`', async () => {
      await ouvrir();
      const planche = await choisirPlanche();
      planche.flush(null, { status: 503, statusText: 'Service Unavailable' });
      await stabiliser();
      expect(bandeau()).toBe(MESSAGES_PAR_CODE['erreur.interne']);
      // La grille suit l'Aperçu affiché (des cartes), pas le Modèle courant.
      expect(enRangees()).toBe(false);

      await cliquer(bouton('Réessayer'));
      const rejouee = requete();
      expect(corps(rejouee).modele).toBe('planche');
      await repondre(rejouee);
      expect(bandeau()).toBeUndefined();
      expect(enRangees()).toBe(true);
    });

    it('Geste concurrent : un double clic sur « Planche de catégorisation » ne fait qu’une requête, la puce reste pressée', async () => {
      await ouvrir();
      const planche = bouton('Planche de catégorisation');
      planche.click();
      planche.click();
      await stabiliser();
      const attendue = requete();
      expect(corps(attendue).modele).toBe('planche');
      await repondre(attendue);
      expect(bouton('Planche de catégorisation').getAttribute('aria-pressed')).toBe('true');
      serveur.expectNone(URL_APERCU);
    });
  });

  describe('Export Word et PowerPoint', () => {
    const URL_EXPORT = '/api/fiches/export-word';
    const DISPOSITION =
      'attachment; filename="Les_animaux_de_l_ecole.docx"; filename*=UTF-8\'\'Les%20animaux%20de%20l%E2%80%99%C3%A9cole.docx';
    const original = { creer: URL.createObjectURL, revoquer: URL.revokeObjectURL };
    const creerUrl = vi.fn<(fichier: Blob) => string>();
    const revoquerUrl = vi.fn<(url: string) => void>();
    let telechargements: { href: string; download: string; fichier?: Blob }[];

    beforeEach(() => {
      telechargements = [];
      creerUrl.mockReset().mockImplementation(() => 'blob:http://localhost/fiche');
      revoquerUrl.mockReset();
      URL.createObjectURL = creerUrl;
      URL.revokeObjectURL = revoquerUrl;
      vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (
        this: HTMLAnchorElement,
      ) {
        telechargements.push({
          href: this.href,
          download: this.download,
          fichier: creerUrl.mock.calls.at(-1)?.[0],
        });
      });
    });

    afterEach(() => {
      URL.createObjectURL = original.creer;
      URL.revokeObjectURL = original.revoquer;
      vi.restoreAllMocks();
    });

    const exporter = () => bouton('Exporter en Word');
    const requeteExport = () => serveur.expectOne({ method: 'POST', url: URL_EXPORT });
    const corpsExport = (attendue: TestRequest) => attendue.request.body as ExportFicheDto;
    const reglages = () => racine.querySelector('app-reglages-fiche section')!;
    const progression = () => racine.querySelector('mat-progress-bar');
    const bandeaux = () =>
      [...racine.querySelectorAll('app-bandeau-erreur [role="alert"]')].map((alerte) =>
        texte(alerte),
      );
    const fichierDocx = () => new Blob(['docx'], { type: 'application/octet-stream' });
    const corpsErreur = (code: string) =>
      new Blob([JSON.stringify({ code, status: 500 })], { type: 'application/problem+json' });

    async function reussir(attendue: TestRequest, disposition: string | null = DISPOSITION) {
      attendue.flush(fichierDocx(), {
        headers: disposition === null ? {} : { 'Content-Disposition': disposition },
      });
      await stabiliser();
    }

    async function echouer(attendue: TestRequest, code = 'erreur.interne', status = 500) {
      attendue.flush(corpsErreur(code), { status, statusText: 'Erreur' });
      await stabiliser();
    }

    it('Export nominal : une requête avec les réglages courants, téléchargement nommé, URL révoquée, annonce', async () => {
      await ouvrir();
      champTitre().value = 'Les animaux de l’école';
      champTitre().dispatchEvent(new Event('input'));
      await cliquer(bouton('Capitales'));
      await cliquer(interrupteur());
      await cliquer(bouton('Retirer « four » de la fiche'));
      await repondre(requete());
      announce.mockClear();

      await cliquer(exporter());
      const attendue = requeteExport();
      serveur.expectNone(URL_APERCU);
      expect(attendue.request.responseType).toBe('blob');
      expect(corpsExport(attendue)).toEqual({
        preparationId: ID,
        modele: 'cartes',
        tri: 'saisie',
        cartesParPage: 4,
        motsExclus: [idMot('four')],
        titre: 'Les animaux de l’école',
        consigne: '',
        ecritures: ['capitales', 'script', 'cursive'],
        afficherArticle: true,
      });
      const revocations: (() => void)[] = [];
      const minuteur = globalThis.setTimeout;
      vi.spyOn(globalThis, 'setTimeout').mockImplementation(((
        rappel: () => void,
        delai?: number,
        ...autres: unknown[]
      ) => {
        if (delai === DELAI_REVOCATION_URL_EXPORT_MS) {
          revocations.push(rappel);
          return 0;
        }
        return minuteur(rappel, delai, ...autres);
      }) as typeof setTimeout);
      await reussir(attendue);

      expect(telechargements).toEqual([
        {
          href: 'blob:http://localhost/fiche',
          download: 'Les animaux de l’école.docx',
          fichier: expect.any(Blob),
        },
      ]);
      expect(DELAI_REVOCATION_URL_EXPORT_MS).toBe(10_000);
      expect(revoquerUrl).not.toHaveBeenCalled();
      expect(revocations).toHaveLength(1);
      revocations[0]();
      expect(revoquerUrl).toHaveBeenCalledExactlyOnceWith('blob:http://localhost/fiche');
      expect(racine.ownerDocument.querySelector('a[download]')).toBeNull();
      expect(announce).toHaveBeenCalledExactlyOnceWith(ANNONCE_EXPORT_WORD, 'polite');
      expect(ANNONCE_EXPORT_WORD).toBe('Fiche Word téléchargée.');
      serveur.expectNone(URL_APERCU);
    });

    it('Progression : bouton indisponible, barre indéterminée et Réglages occupés jusqu’à la réponse', async () => {
      await ouvrir();
      expect(exporter().getAttribute('aria-disabled')).not.toBe('true');
      expect(progression()).toBeNull();

      await cliquer(exporter());
      const attendue = requeteExport();
      expect(exporter().getAttribute('aria-disabled')).toBe('true');
      expect(progression()?.getAttribute('mode')).toBe('indeterminate');
      expect(progression()?.getAttribute('aria-label')).toBe('Export Word en cours');
      expect(reglages().getAttribute('aria-busy')).toBe('true');

      await reussir(attendue);
      expect(exporter().getAttribute('aria-disabled')).not.toBe('true');
      expect(progression()).toBeNull();
      expect(reglages().hasAttribute('aria-busy')).toBe(false);
    });

    it('Aucune image : bouton indisponible quand tous les Mots sont décochés', async () => {
      await ouvrir();
      for (const forme of FORMES.slice(0, -1)) {
        await cliquer(caseMot(forme));
        await repondre(requete());
      }
      expect(exporter().getAttribute('aria-disabled')).not.toBe('true');

      await cliquer(caseMot(FORMES.at(-1)!));
      // Aperçu pas encore reçu : la dernière case décochée suffit.
      expect(exporter().getAttribute('aria-disabled')).toBe('true');
      await repondre(requete());
      expect(pages()).toHaveLength(0);
      expect(exporter().getAttribute('aria-disabled')).toBe('true');
      await cliquer(exporter());
      serveur.expectNone(URL_EXPORT);
    });

    it('Crédits : les mentions reçues en pied de chaque page, aucun pied sans crédits', async () => {
      await monter();
      const premiere = requete();
      premiere.flush({
        ...resultat(corps(premiere)),
        credits: ['Pictogramme : ARASAAC', 'Image : Roule galette'],
      });
      await stabiliser();
      expect(pages()).toHaveLength(2);
      for (const page of pages()) {
        expect(
          [...page.querySelectorAll('.page-export__credits li')].map((mention) => texte(mention)),
        ).toEqual(['Pictogramme : ARASAAC', 'Image : Roule galette']);
      }

      await cliquer(bouton('8'));
      await repondre(requete());
      expect(racine.querySelector('.page-export__credits')).toBeNull();
    });

    it('Échec passager : Bandeau d’export avec le message du code lu dans le Blob et « Réessayer », le reste inchangé', async () => {
      await ouvrir();
      await cliquer(bouton('Capitales'));
      await cliquer(exporter());
      await echouer(requeteExport(), 'arasaac.indisponible', 503);

      expect(bandeaux()).toEqual([MESSAGES_PAR_CODE['arasaac.indisponible']]);
      expect(bouton('Réessayer')).toBeDefined();
      expect(telechargements).toEqual([]);
      expect(announce).not.toHaveBeenCalled();
      expect(pages()).toHaveLength(2);
      expect(bouton('Capitales').getAttribute('aria-pressed')).toBe('true');
      expect(champTitre().value).toBe('Roule galette');
      expect(exporter().getAttribute('aria-disabled')).not.toBe('true');
      serveur.expectNone(URL_APERCU);
    });

    it('Échec réseau : message de connexion impossible et « Réessayer »', async () => {
      await ouvrir();
      await cliquer(exporter());
      requeteExport().error(new ProgressEvent('error'));
      await stabiliser();
      expect(bandeaux()).toEqual([MESSAGE_RESEAU]);
      expect(bouton('Réessayer')).toBeDefined();
    });

    it('Échec d’export avec le Bandeau de l’Aperçu ouvert : les deux Bandeaux coexistent, chacun le sien', async () => {
      await ouvrir();
      await cliquer(bouton('Ordre alphabétique'));
      requete().flush(null, { status: 503, statusText: 'Service Unavailable' });
      await stabiliser();
      await cliquer(exporter());
      await echouer(requeteExport(), 'ressource.introuvable', 404);
      expect(bandeaux()).toEqual([
        MESSAGES_PAR_CODE['erreur.interne'],
        MESSAGES_PAR_CODE['ressource.introuvable'],
      ]);
      expect(liens()).toContain('Retour à la préparation');

      const fermer = [...racine.querySelectorAll<HTMLButtonElement>('[aria-label="Fermer"]')];
      await cliquer(fermer[1]);
      expect(bandeaux()).toEqual([MESSAGES_PAR_CODE['erreur.interne']]);
    });

    it('Refus : 404 `ressource.introuvable` en Blob, Bandeau sans « Réessayer »', async () => {
      await ouvrir();
      await cliquer(exporter());
      await echouer(requeteExport(), 'ressource.introuvable', 404);
      expect(bandeaux()).toEqual([MESSAGES_PAR_CODE['ressource.introuvable']]);
      expect(bouton('Réessayer')).toBeUndefined();
      expect(liens()).toContain('Retour à la préparation');
    });

    it('Échec puis Réessayer : le nouvel export porte les Écritures du moment, Bandeau fermé au succès', async () => {
      await ouvrir();
      await cliquer(exporter());
      await echouer(requeteExport());
      expect(bandeaux()).toEqual([MESSAGES_PAR_CODE['erreur.interne']]);

      await cliquer(bouton('Arial'));
      await cliquer(bouton('Réessayer'));
      const rejouee = requeteExport();
      expect(bandeaux()).toEqual([]);
      expect(corpsExport(rejouee).ecritures).toEqual(['script', 'cursive', 'arial']);
      serveur.expectNone(URL_APERCU);
      await reussir(rejouee);
      expect(bandeaux()).toEqual([]);
      expect(telechargements).toHaveLength(1);
    });

    it('Geste concurrent : un double clic, puis un clic pendant l’export, ne font qu’une requête', async () => {
      await ouvrir();
      exporter().click();
      exporter().click();
      await stabiliser();
      const attendue = requeteExport();
      await cliquer(exporter());
      serveur.expectNone(URL_EXPORT);
      await reussir(attendue);
      expect(telechargements).toHaveLength(1);
    });

    it('Page quittée pendant l’export : ni téléchargement, ni annonce, ni Bandeau', async () => {
      await ouvrir();
      await cliquer(exporter());
      const attendue = requeteExport();
      fixture.destroy();
      attendue.flush(fichierDocx(), { headers: { 'Content-Disposition': DISPOSITION } });
      await tour();
      expect(telechargements).toEqual([]);
      expect(announce).not.toHaveBeenCalled();
    });

    it('Page quittée pendant un export qui échoue : aucun Bandeau', async () => {
      await ouvrir();
      await cliquer(exporter());
      const attendue = requeteExport();
      fixture.destroy();
      attendue.flush(corpsErreur('erreur.interne'), { status: 500, statusText: 'Erreur' });
      await tour();
      await tour();
      expect(racine.querySelector('app-bandeau-erreur')).toBeNull();
    });

    it('Préparation changée pendant l’export : ni téléchargement, ni annonce, ni Bandeau', async () => {
      await ouvrir();
      await cliquer(exporter());
      const succes = requeteExport();
      fixture.componentRef.setInput('preparation', '0190f0a0-0000-7000-8000-00000000d002');
      await stabiliser();
      expect(exporter().getAttribute('aria-disabled')).not.toBe('true');
      expect(progression()).toBeNull();
      expect(reglages().hasAttribute('aria-busy')).toBe(false);
      await repondre(requete());
      await reussir(succes);
      expect(telechargements).toEqual([]);
      expect(announce).not.toHaveBeenCalled();
      expect(exporter().getAttribute('aria-disabled')).not.toBe('true');

      await cliquer(exporter());
      const echec = requeteExport();
      expect(corpsExport(echec).preparationId).toBe('0190f0a0-0000-7000-8000-00000000d002');
      fixture.componentRef.setInput('preparation', ID);
      await stabiliser();
      await repondre(requete());
      await echouer(echec);
      expect(bandeaux()).toEqual([]);
    });

    it('Préparation changée avec le Bandeau d’export ouvert : le Bandeau disparaît', async () => {
      await ouvrir();
      await cliquer(exporter());
      await echouer(requeteExport());
      expect(bandeaux()).toEqual([MESSAGES_PAR_CODE['erreur.interne']]);

      fixture.componentRef.setInput('preparation', '0190f0a0-0000-7000-8000-00000000d002');
      await stabiliser();
      expect(bandeaux()).toEqual([]);
      await repondre(requete());
      expect(bandeaux()).toEqual([]);
      serveur.expectNone(URL_EXPORT);
    });

    it('Échec, puis tous les Mots décochés : « Réessayer » absent, aucun export', async () => {
      await ouvrir();
      await cliquer(exporter());
      await echouer(requeteExport());
      expect(bouton('Réessayer')).toBeDefined();

      for (const forme of FORMES) {
        await cliquer(caseMot(forme));
        await repondre(requete());
      }
      expect(bandeaux()).toEqual([MESSAGES_PAR_CODE['erreur.interne']]);
      expect(bouton('Réessayer')).toBeUndefined();
      await fixture.componentInstance.exporter('word');
      await stabiliser();
      serveur.expectNone(URL_EXPORT);
    });

    it('Réglage changé pendant l’export : le fichier du clic est téléchargé, l’Aperçu se recharge normalement', async () => {
      await ouvrir();
      await cliquer(exporter());
      const attendue = requeteExport();
      expect(corpsExport(attendue).tri).toBe('saisie');

      await cliquer(bouton('Ordre alphabétique'));
      const alphabetique = requete();
      expect(corps(alphabetique).tri).toBe('alphabetique');
      await reussir(attendue, null);
      expect(telechargements.map((fait) => fait.download)).toEqual(['fiche.docx']);
      await repondre(alphabetique);
      expect(bouton('Ordre alphabétique').getAttribute('aria-pressed')).toBe('true');
      serveur.expectNone(URL_EXPORT);
    });

    const URL_POWERPOINT = '/api/fiches/export-powerpoint';
    const DISPOSITION_POWERPOINT =
      'attachment; filename="Les_animaux.pptx"; filename*=UTF-8\'\'Les%20animaux%20de%20l%E2%80%99%C3%A9cole.pptx';
    const exporterPowerPoint = () => bouton('Exporter en PowerPoint');
    const requetePowerPoint = () => serveur.expectOne({ method: 'POST', url: URL_POWERPOINT });
    const indisponibles = () =>
      [exporter(), exporterPowerPoint()].map(
        (element) => element.getAttribute('aria-disabled') === 'true',
      );

    async function reussirPowerPoint(
      attendue: TestRequest,
      disposition: string | null = DISPOSITION_POWERPOINT,
    ) {
      attendue.flush(new Blob(['pptx'], { type: 'application/octet-stream' }), {
        headers: disposition === null ? {} : { 'Content-Disposition': disposition },
      });
      await stabiliser();
    }

    it('PowerPoint, export nominal : une requête avec les réglages courants, téléchargement nommé, URL révoquée, annonce', async () => {
      await ouvrir();
      champTitre().value = 'Les animaux de l’école';
      champTitre().dispatchEvent(new Event('input'));
      await cliquer(bouton('Capitales'));
      await cliquer(interrupteur());
      await cliquer(bouton('Retirer « four » de la fiche'));
      await repondre(requete());
      announce.mockClear();

      await cliquer(exporterPowerPoint());
      const attendue = requetePowerPoint();
      serveur.expectNone(URL_EXPORT);
      serveur.expectNone(URL_APERCU);
      expect(attendue.request.responseType).toBe('blob');
      expect(corpsExport(attendue)).toEqual({
        preparationId: ID,
        modele: 'cartes',
        tri: 'saisie',
        cartesParPage: 4,
        motsExclus: [idMot('four')],
        titre: 'Les animaux de l’école',
        consigne: '',
        ecritures: ['capitales', 'script', 'cursive'],
        afficherArticle: true,
      });
      const revocations: (() => void)[] = [];
      const minuteur = globalThis.setTimeout;
      vi.spyOn(globalThis, 'setTimeout').mockImplementation(((
        rappel: () => void,
        delai?: number,
        ...autres: unknown[]
      ) => {
        if (delai === DELAI_REVOCATION_URL_EXPORT_MS) {
          revocations.push(rappel);
          return 0;
        }
        return minuteur(rappel, delai, ...autres);
      }) as typeof setTimeout);
      await reussirPowerPoint(attendue);

      expect(telechargements).toEqual([
        {
          href: 'blob:http://localhost/fiche',
          download: 'Les animaux de l’école.pptx',
          fichier: expect.any(Blob),
        },
      ]);
      expect(revoquerUrl).not.toHaveBeenCalled();
      expect(revocations).toHaveLength(1);
      revocations[0]();
      expect(revoquerUrl).toHaveBeenCalledExactlyOnceWith('blob:http://localhost/fiche');
      expect(announce).toHaveBeenCalledExactlyOnceWith(ANNONCE_EXPORT_POWERPOINT, 'polite');
      expect(ANNONCE_EXPORT_POWERPOINT).toBe('Fiche PowerPoint téléchargée.');
      serveur.expectNone(URL_APERCU);
    });

    it('PowerPoint, sans `Content-Disposition` : le fichier se nomme fiche.pptx', async () => {
      await ouvrir();
      await cliquer(exporterPowerPoint());
      await reussirPowerPoint(requetePowerPoint(), null);
      expect(NOM_FICHIER_POWERPOINT_PAR_DEFAUT).toBe('fiche.pptx');
      expect(telechargements.map((fait) => fait.download)).toEqual(['fiche.pptx']);
    });

    it('PowerPoint, progression : les deux boutons indisponibles, une seule barre « Export PowerPoint en cours », Réglages occupés', async () => {
      await ouvrir();
      expect(indisponibles()).toEqual([false, false]);

      await cliquer(exporterPowerPoint());
      const attendue = requetePowerPoint();
      expect(indisponibles()).toEqual([true, true]);
      expect(racine.querySelectorAll('mat-progress-bar')).toHaveLength(1);
      expect(progression()?.getAttribute('aria-label')).toBe('Export PowerPoint en cours');
      expect(reglages().getAttribute('aria-busy')).toBe('true');

      await reussirPowerPoint(attendue);
      expect(indisponibles()).toEqual([false, false]);
      expect(progression()).toBeNull();
      expect(reglages().hasAttribute('aria-busy')).toBe(false);
    });

    it('PowerPoint, aucune image : les deux boutons indisponibles quand tous les Mots sont décochés', async () => {
      await ouvrir();
      for (const forme of FORMES) {
        await cliquer(caseMot(forme));
        await repondre(requete());
      }
      expect(pages()).toHaveLength(0);
      expect(indisponibles()).toEqual([true, true]);
      await cliquer(exporterPowerPoint());
      serveur.expectNone(URL_POWERPOINT);
    });

    it('Vignette : la diapositive de crédits sous la dernière page, « Aucune mention. » sans crédits, absente sans page', async () => {
      await monter();
      const premiere = requete();
      premiere.flush({
        ...resultat(corps(premiere)),
        credits: ['Pictogramme : ARASAAC', 'Image : Roule galette'],
      });
      await stabiliser();
      const vignette = () => racine.querySelector(`[aria-label="${LIBELLE_DIAPOSITIVE_CREDITS}"]`);
      expect(pages().at(-1)!.nextElementSibling).toBe(vignette());
      expect(texte(vignette()?.querySelector('.diapositive-credits__titre'))).toBe(
        TITRE_DIAPOSITIVE_CREDITS,
      );
      expect([...vignette()!.querySelectorAll('li')].map((mention) => texte(mention))).toEqual([
        'Pictogramme : ARASAAC',
        'Image : Roule galette',
      ]);

      await cliquer(bouton('8'));
      await repondre(requete());
      expect(texte(vignette()?.querySelector('.diapositive-credits__mentions'))).toBe(
        AUCUNE_MENTION,
      );

      for (const forme of FORMES) {
        await cliquer(caseMot(forme));
        await repondre(requete());
      }
      expect(pages()).toHaveLength(0);
      expect(vignette()).toBeNull();
    });

    it('PowerPoint, geste concurrent : un double clic, puis Word et PowerPoint pendant l’export, ne font qu’une requête', async () => {
      await ouvrir();
      exporterPowerPoint().click();
      exporterPowerPoint().click();
      await stabiliser();
      const attendue = requetePowerPoint();
      await cliquer(exporter());
      await cliquer(exporterPowerPoint());
      serveur.expectNone(URL_EXPORT);
      serveur.expectNone(URL_POWERPOINT);
      await reussirPowerPoint(attendue);
      expect(telechargements).toHaveLength(1);
    });

    it('Word puis PowerPoint pendant l’export Word : une seule requête, Word', async () => {
      await ouvrir();
      exporter().click();
      exporterPowerPoint().click();
      await stabiliser();
      const attendue = requeteExport();
      serveur.expectNone(URL_POWERPOINT);
      expect(progression()?.getAttribute('aria-label')).toBe('Export Word en cours');
      await reussir(attendue);
      expect(telechargements.map((fait) => fait.download)).toEqual(['Les animaux de l’école.docx']);
    });

    it('PowerPoint, échec puis Réessayer : nouvel export PowerPoint avec les Écritures du moment, Bandeau fermé au succès', async () => {
      await ouvrir();
      await cliquer(exporterPowerPoint());
      await echouer(requetePowerPoint());
      expect(bandeaux()).toEqual([MESSAGES_PAR_CODE['erreur.interne']]);
      expect(telechargements).toEqual([]);
      expect(announce).not.toHaveBeenCalled();

      await cliquer(bouton('Arial'));
      await cliquer(bouton('Réessayer'));
      const rejouee = requetePowerPoint();
      serveur.expectNone(URL_EXPORT);
      expect(bandeaux()).toEqual([]);
      expect(corpsExport(rejouee).ecritures).toEqual(['script', 'cursive', 'arial']);
      await reussirPowerPoint(rejouee);
      expect(bandeaux()).toEqual([]);
      expect(telechargements).toHaveLength(1);
      expect(announce).toHaveBeenCalledExactlyOnceWith(ANNONCE_EXPORT_POWERPOINT, 'polite');
    });

    it('Word échoue, puis « Exporter en PowerPoint » : Bandeau fermé, export PowerPoint, nom .pptx et annonce PowerPoint', async () => {
      await ouvrir();
      await cliquer(exporter());
      await echouer(requeteExport());
      expect(bandeaux()).toEqual([MESSAGES_PAR_CODE['erreur.interne']]);

      await cliquer(exporterPowerPoint());
      const attendue = requetePowerPoint();
      serveur.expectNone(URL_EXPORT);
      expect(bandeaux()).toEqual([]);
      await reussirPowerPoint(attendue, null);
      expect(bandeaux()).toEqual([]);
      expect(telechargements.map((fait) => fait.download)).toEqual([
        NOM_FICHIER_POWERPOINT_PAR_DEFAUT,
      ]);
      expect(announce).toHaveBeenCalledExactlyOnceWith(ANNONCE_EXPORT_POWERPOINT, 'polite');
    });

    it('PowerPoint, refus : 404 en Blob, Bandeau sans « Réessayer »', async () => {
      await ouvrir();
      await cliquer(exporterPowerPoint());
      await echouer(requetePowerPoint(), 'ressource.introuvable', 404);
      expect(bandeaux()).toEqual([MESSAGES_PAR_CODE['ressource.introuvable']]);
      expect(bouton('Réessayer')).toBeUndefined();
    });

    it('PowerPoint, page quittée pendant l’export : ni téléchargement, ni annonce, ni Bandeau', async () => {
      await ouvrir();
      await cliquer(exporterPowerPoint());
      const attendue = requetePowerPoint();
      fixture.destroy();
      attendue.flush(corpsErreur('erreur.interne'), { status: 500, statusText: 'Erreur' });
      await tour();
      await tour();
      expect(telechargements).toEqual([]);
      expect(announce).not.toHaveBeenCalled();
      expect(racine.querySelector('app-bandeau-erreur')).toBeNull();
    });

    it('PowerPoint, Préparation changée pendant l’export : ni téléchargement, ni annonce, boutons de nouveau disponibles', async () => {
      await ouvrir();
      await cliquer(exporterPowerPoint());
      const succes = requetePowerPoint();
      fixture.componentRef.setInput('preparation', '0190f0a0-0000-7000-8000-00000000d002');
      await stabiliser();
      expect(indisponibles()).toEqual([false, false]);
      expect(progression()).toBeNull();
      await repondre(requete());
      await reussirPowerPoint(succes);
      expect(telechargements).toEqual([]);
      expect(announce).not.toHaveBeenCalled();
      expect(bandeaux()).toEqual([]);
      expect(indisponibles()).toEqual([false, false]);
    });

    it('Liste illustrée : Word puis PowerPoint portent `modele: liste`', async () => {
      await ouvrir();
      await cliquer(bouton('Liste illustrée'));
      await repondre(requete());

      await cliquer(exporter());
      const word = requeteExport();
      expect(corpsExport(word).modele).toBe('liste');
      await reussir(word);

      await cliquer(exporterPowerPoint());
      const powerpoint = requetePowerPoint();
      expect(corpsExport(powerpoint).modele).toBe('liste');
      await reussirPowerPoint(powerpoint);
      expect(telechargements.map((fait) => fait.download)).toEqual([
        'Les animaux de l’école.docx',
        'Les animaux de l’école.pptx',
      ]);
      serveur.expectNone(URL_APERCU);
    });

    it('Planche de catégorisation : Word puis PowerPoint portent `modele: planche`', async () => {
      await ouvrir();
      await cliquer(bouton('Planche de catégorisation'));
      await repondre(requete());

      await cliquer(exporter());
      const word = requeteExport();
      expect(corpsExport(word).modele).toBe('planche');
      await reussir(word);

      await cliquer(exporterPowerPoint());
      const powerpoint = requetePowerPoint();
      expect(corpsExport(powerpoint).modele).toBe('planche');
      await reussirPowerPoint(powerpoint);
      expect(telechargements).toHaveLength(2);
      serveur.expectNone(URL_APERCU);
    });

    const saisirConsigneExport = async (valeur: string) => {
      const champ = [...racine.querySelectorAll('app-reglages-fiche mat-form-field')]
        .find((element) => texte(element.querySelector('mat-label')) === 'Consigne (facultatif)')!
        .querySelector<HTMLInputElement>('input')!;
      champ.value = valeur;
      champ.dispatchEvent(new Event('input'));
      await stabiliser();
    };

    it("Fiche d'activité : Word puis PowerPoint portent `modele: activite` et la consigne", async () => {
      await ouvrir();
      await cliquer(bouton("Fiche d'activité"));
      await repondre(requete());
      await saisirConsigneExport('Colorie les fruits.');

      await cliquer(exporter());
      const word = requeteExport();
      expect(corpsExport(word)).toMatchObject({
        modele: 'activite',
        consigne: 'Colorie les fruits.',
      });
      await reussir(word);

      await cliquer(exporterPowerPoint());
      const powerpoint = requetePowerPoint();
      expect(corpsExport(powerpoint)).toMatchObject({
        modele: 'activite',
        consigne: 'Colorie les fruits.',
      });
      await reussirPowerPoint(powerpoint);
      expect(telechargements).toHaveLength(2);
      serveur.expectNone(URL_APERCU);
    });

    it("Consigne modifiée pendant l'export : le fichier du clic est téléchargé, l'export suivant porte la nouvelle consigne", async () => {
      await ouvrir();
      await cliquer(bouton("Fiche d'activité"));
      await repondre(requete());
      await saisirConsigneExport('Colorie les fruits.');

      await cliquer(exporter());
      const premier = requeteExport();
      expect(corpsExport(premier).consigne).toBe('Colorie les fruits.');
      await saisirConsigneExport('Entoure les animaux.');
      serveur.expectNone(URL_APERCU);
      await reussir(premier, null);
      expect(telechargements.map((fait) => fait.download)).toEqual(['fiche.docx']);

      await cliquer(exporter());
      const second = requeteExport();
      expect(corpsExport(second).consigne).toBe('Entoure les animaux.');
      await reussir(second, null);
      expect(telechargements).toHaveLength(2);
    });

    it('Modèle changé pendant l’export : le fichier du clic est téléchargé, l’Aperçu se recharge en liste', async () => {
      await ouvrir();
      await cliquer(exporter());
      const attendue = requeteExport();
      expect(corpsExport(attendue).modele).toBe('cartes');

      await cliquer(bouton('Liste illustrée'));
      const liste = requete();
      expect(corps(liste).modele).toBe('liste');
      await reussir(attendue, null);
      expect(telechargements.map((fait) => fait.download)).toEqual(['fiche.docx']);
      await repondre(liste);
      expect(racine.querySelector('app-apercu-fiche figure.carte-fiche--ligne')).not.toBeNull();
      serveur.expectNone(URL_EXPORT);
    });
  });
  describe('Historique (story 4.7)', () => {
    const FICHE = '0190f0a0-0000-7000-8000-0000000b0001';
    const AUTRE = '0190f0a0-0000-7000-8000-0000000b0002';
    const INCONNUE = '0190f0a0-0000-7000-8000-0000000b0099';

    /** Fiche de Préparation « Roule galette » de l'historique, réglages non par défaut. */
    function ficheHistorique(reglages: Partial<FicheHistoriqueDto> = {}): FicheHistoriqueDto {
      return {
        id: FICHE,
        titre: 'Mon loup',
        consigne: 'Entourez le loup.',
        modele: 'activite',
        tri: 'alphabetique',
        cartesParPage: 8,
        ecritures: ['capitales'],
        afficherArticle: true,
        exporteeLe: '2026-12-07T12:00:00Z',
        sourceDisponible: true,
        source: { type: 'preparation', preparationId: ID, libelle: 'Roule galette' },
        ...reglages,
      };
    }
    const etat = <T>(nom: string) =>
      (fixture.componentInstance as unknown as Record<string, () => T>)[nom]();

    it('Attente de l’historique : squelette, aucun Aperçu avant la réponse', async () => {
      await monter(ID, null);
      expect(racine.querySelector('app-squelette')).not.toBeNull();
      serveur.expectNone(URL_APERCU);
      serveur.expectOne({ method: 'GET', url: URL_HISTORIQUE }).flush([]);
      await stabiliser();
      await repondre(requete());
      expect(pages()).toHaveLength(2);
    });

    it('Refaire une Préparation : premier Aperçu aux réglages de la Fiche, Écritures, article, titre et consigne rétablis', async () => {
      await monter(ID, [ficheHistorique({ id: AUTRE, modele: 'liste' }), ficheHistorique()], FICHE);
      const premiere = requete();
      expect(corps(premiere)).toEqual({
        preparationId: ID,
        modele: 'activite',
        tri: 'alphabetique',
        cartesParPage: 8,
        motsExclus: [],
      });
      await repondre(premiere);
      serveur.expectNone(URL_APERCU);
      expect(champTitre().value).toBe('Mon loup');
      expect(etat<string>('consigne')).toBe('Entourez le loup.');
      expect(etat<string[]>('ecritures')).toEqual(['capitales']);
      expect(etat<boolean>('afficherArticle')).toBe(true);
      expect(bouton('Capitales').getAttribute('aria-pressed')).toBe('true');
      expect(bouton('Ordre alphabétique').getAttribute('aria-pressed')).toBe('true');
    });

    it('Refaire une Préparation au nom distinct de l’Album : le titre enregistré est gardé', async () => {
      await monter(
        ID,
        [
          ficheHistorique({
            titre: 'Roule galette',
            source: { type: 'preparation', preparationId: ID, libelle: 'Lecture du jeudi' },
          }),
        ],
        FICHE,
      );
      const premiere = requete();
      premiere.flush({ ...resultat(corps(premiere)), titre: 'Roule galette (nouvelle édition)' });
      await stabiliser();
      expect(champTitre().value).toBe('Roule galette');
    });

    it('Refaire une Préparation au titre vide : le titre de l’Aperçu est prérempli', async () => {
      await monter(ID, [ficheHistorique({ titre: '' })], FICHE);
      await repondre(requete());
      expect(champTitre().value).toBe('Roule galette');
    });

    it('Refaire : une Fiche d’une autre source que l’adresse vaut une nouvelle Fiche', async () => {
      const autrePreparation = '0190f0a0-0000-7000-8000-00000000d002';
      await monter(
        ID,
        [
          ficheHistorique({
            source: { type: 'preparation', preparationId: autrePreparation, libelle: 'Autre' },
          }),
        ],
        FICHE,
      );
      const premiere = requete();
      expect(corps(premiere)).toMatchObject({
        modele: 'activite',
        tri: 'alphabetique',
        cartesParPage: 8,
      });
      await repondre(premiere);
      expect(champTitre().value).toBe('Roule galette');
      expect(etat<string>('consigne')).toBe('');
    });

    it('Valeurs que le front ne propose pas : réglage par défaut pour ce champ', async () => {
      await monter(ID, [
        ficheHistorique({
          modele: 'inconnu' as FicheHistoriqueDto['modele'],
          cartesParPage: 3,
          ecritures: ['gothique' as 'script'],
        }),
      ]);
      expect(corps(requete())).toMatchObject({
        modele: 'cartes',
        tri: 'alphabetique',
        cartesParPage: 4,
      });
      expect(etat<string[]>('ecritures')).toEqual(['script', 'cursive']);
    });

    it('Nouvelle Fiche : Modèle, tri, cartes par page, Écritures et article de la plus récente ; titre et consigne non repris', async () => {
      await monter(ID, [
        ficheHistorique({ modele: 'liste', tri: 'categorie', cartesParPage: 2 }),
        ficheHistorique({ id: AUTRE, modele: 'planche' }),
      ]);
      const premiere = requete();
      expect(corps(premiere)).toMatchObject({
        modele: 'liste',
        tri: 'categorie',
        cartesParPage: 2,
      });
      await repondre(premiere);
      expect(champTitre().value).toBe('Roule galette');
      expect(etat<string>('consigne')).toBe('');
      expect(etat<string[]>('ecritures')).toEqual(['capitales']);
      expect(etat<boolean>('afficherArticle')).toBe(true);
    });

    it('Fiche absente : réglages de la plus récente, titre prérempli', async () => {
      await monter(
        ID,
        [ficheHistorique({ id: AUTRE, modele: 'liste' }), ficheHistorique()],
        INCONNUE,
      );
      const premiere = requete();
      expect(corps(premiere)).toMatchObject({
        modele: 'liste',
        tri: 'alphabetique',
        cartesParPage: 8,
      });
      await repondre(premiere);
      expect(champTitre().value).toBe('Roule galette');
      expect(etat<string>('consigne')).toBe('');
    });

    it('Historique vide : réglages par défaut, Aperçu lancé', async () => {
      await monter(ID, []);
      expect(corps(requete())).toEqual({
        preparationId: ID,
        modele: 'cartes',
        tri: 'saisie',
        cartesParPage: 4,
        motsExclus: [],
      });
    });

    it('Historique en échec : réglages par défaut, Aperçu lancé, aucun Bandeau', async () => {
      await monter(ID, null);
      serveur
        .expectOne({ method: 'GET', url: URL_HISTORIQUE })
        .flush(null, { status: 503, statusText: 'Service Unavailable' });
      await stabiliser();
      const premiere = requete();
      expect(corps(premiere)).toMatchObject({ modele: 'cartes', tri: 'saisie', cartesParPage: 4 });
      await repondre(premiere);
      expect(bandeau()).toBeUndefined();
      expect(etat<string[]>('ecritures')).toEqual(['script', 'cursive']);
    });

    it('Réglage changé avant la réponse : la réponse n’écrase rien, un seul Aperçu avec le Modèle choisi', async () => {
      await monter(ID, null);
      const composant = fixture.componentInstance as unknown as {
        modele: WritableSignal<string>;
        regler: (reglage: WritableSignal<string>, valeur: string) => void;
      };
      composant.regler(composant.modele, 'planche');
      await stabiliser();
      serveur.expectNone(URL_APERCU);
      serveur
        .expectOne({ method: 'GET', url: URL_HISTORIQUE })
        .flush([ficheHistorique({ modele: 'liste', tri: 'categorie' })]);
      await stabiliser();
      const premiere = requete();
      expect(corps(premiere)).toMatchObject({ modele: 'planche', tri: 'saisie', cartesParPage: 4 });
      await repondre(premiere);
      serveur.expectNone(URL_APERCU);
    });

    it('Page quittée avant la réponse de l’historique : aucun Aperçu', async () => {
      await monter(ID, null);
      const lecture = serveur.expectOne({ method: 'GET', url: URL_HISTORIQUE });
      fixture.destroy();
      lecture.flush([ficheHistorique()]);
      await tour();
      serveur.expectNone(URL_APERCU);
    });
  });
});

describe('nomFichierExport', () => {
  it('décode `filename*` en UTF-8, accents compris', () => {
    expect(
      nomFichierExport(
        'attachment; filename="Roule_galette.docx"; filename*=UTF-8\'\'R%C3%B4ule%20galette.docx',
      ),
    ).toBe('Rôule galette.docx');
  });

  it('retombe sur `filename`, puis sur fiche.docx', () => {
    expect(nomFichierExport('attachment; filename="Roule_galette.docx"')).toBe(
      'Roule_galette.docx',
    );
    expect(nomFichierExport('attachment; filename=simple.docx')).toBe('simple.docx');
    expect(nomFichierExport('attachment; filename="a.docx"; filename*=UTF-8\'\'%E9%ZZ')).toBe(
      'a.docx',
    );
    expect(nomFichierExport('attachment')).toBe('fiche.docx');
    expect(nomFichierExport('attachment; filename=""')).toBe('fiche.docx');
    expect(nomFichierExport(null)).toBe('fiche.docx');
  });
});

describe('provenanceFicheDeLUrl et imagesDeLUrl', () => {
  it('provenance : « Tout » par défaut et pour une valeur inconnue', () => {
    expect(provenanceFicheDeLUrl(undefined)).toBe('tout');
    expect(provenanceFicheDeLUrl('autre')).toBe('tout');
    expect(provenanceFicheDeLUrl('mes-mots')).toBe('mes-mots');
    expect(provenanceFicheDeLUrl('banque')).toBe('banque');
  });

  it('images : ordre gardé, mal formés écartés, minuscules, doublons retirés', () => {
    const a = '0190f0a0-0000-7000-8000-00000000a001';
    const b = '0190f0a0-0000-7000-8000-00000000a002';
    expect(imagesDeLUrl(`${b}, ${a.toUpperCase()},abc,,${b}`)).toEqual([b, a]);
    expect(imagesDeLUrl(undefined)).toEqual([]);
    expect(imagesDeLUrl('')).toEqual([]);
  });
});

describe('GenerationFiche (Fiche thématique et sélection)', () => {
  const URL_APERCU = '/api/fiches/apercu';
  const URL_EXPORT = '/api/fiches/export-word';
  const THEME = '0190f0a0-0000-7000-8000-0000000c0001';
  const PREPARATION = '0190f0a0-0000-7000-8000-00000000d001';
  const MOI = '0190f0a0-0000-7000-8000-00000000e001';
  const FORMES = ['feuille', 'châtaigne', 'champignon', 'écureuil', 'hérisson'];
  const idImage = (rang: number) =>
    `0190f0a0-0000-7000-8000-00000000a${String(rang).padStart(3, '0')}`;
  const ficheImage = (rang: number) => ({
    id: idImage(rang),
    proprietaireId: MOI,
    etat: 'versee' as const,
    reutilisable: true,
  });

  let serveur: HttpTestingController;
  let harnais: RouterTestingHarness;
  let racine: HTMLElement;
  const announce = vi.fn(() => Promise.resolve());
  const original = { creer: URL.createObjectURL, revoquer: URL.revokeObjectURL };

  const tour = () => new Promise((fin) => setTimeout(fin));
  async function stabiliser() {
    await tour();
    await harnais.fixture.whenStable();
    await tour();
  }

  beforeEach(() => {
    announce.mockClear();
    URL.createObjectURL = vi.fn(() => 'blob:http://localhost/fichier');
    URL.revokeObjectURL = vi.fn();
    TestBed.configureTestingModule({
      providers: [
        provideRouter(
          [{ path: 'fiches/generer', component: GenerationFiche }],
          withComponentInputBinding(),
        ),
        provideHttpClient(),
        provideHttpClientTesting(),
        provideIcones(),
        { provide: MATERIAL_ANIMATIONS, useValue: { animationsDisabled: true } },
        { provide: LiveAnnouncer, useValue: { announce } },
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
    serveur
      .match((requete) => requete.url.endsWith('/fichier'))
      .forEach((r) => r.flush(new Blob()));
    serveur.verify();
    URL.createObjectURL = original.creer;
    URL.revokeObjectURL = original.revoquer;
    vi.restoreAllMocks();
  });

  /** Ouvre `url` ; l'historique (story 4.7) répond `historique`, ou reste en attente avec `null`. */
  async function ouvrir(url: string, historique: FicheHistoriqueDto[] | null = []) {
    harnais = await RouterTestingHarness.create();
    await harnais.navigateByUrl(url);
    racine = harnais.routeNativeElement!;
    await stabiliser();
    if (historique !== null) {
      serveur.expectOne({ method: 'GET', url: '/api/fiches' }).flush(historique);
      await stabiliser();
    }
  }

  const texte = (element: Element | null | undefined) =>
    element?.textContent?.replace(/\s+/g, ' ').trim();
  const requete = () => serveur.expectOne({ method: 'POST', url: URL_APERCU });
  const corps = (attendue: TestRequest) => attendue.request.body as ApercuFicheDto;
  const adresse = () => TestBed.inject(Router).url;
  const liens = () => [...racine.querySelectorAll('a')].map((lien) => texte(lien));
  const pages = () => [...racine.querySelectorAll('.page-export')];
  const bouton = (libelle: string) =>
    [...racine.querySelectorAll<HTMLButtonElement>('button')].find(
      (element) => texte(element) === libelle || element.getAttribute('aria-label') === libelle,
    );
  const champTitre = () => racine.querySelector<HTMLInputElement>('app-reglages-fiche input')!;
  const tronquee = () => racine.querySelector('.reglages__tronquee');
  const bandeau = () => texte(racine.querySelector('app-bandeau-erreur [role="alert"]'));

  /** Aperçu : une carte par Image non exclue, en cadre « à illustrer » ; `nombre` 0 pour un filtre sans résultat. */
  function resultat(
    attendue: TestRequest,
    { nombre = FORMES.length, titre = '', tronque = false } = {},
  ): ApercuFicheResultatDto {
    const exclus = new Set(corps(attendue).motsExclus ?? []);
    const rangs = Array.from({ length: nombre }, (_, index) => index + 1);
    const cartes: CarteFicheDto[] = rangs
      .filter((rang) => !exclus.has(idImage(rang)))
      .map((rang) => ({
        motPreparationId: idImage(rang),
        forme: FORMES[rang - 1],
        cadreVide: 'a_illustrer',
        autresImages: [],
      }));
    return {
      titre,
      nombreImagesSupprimees: 0,
      tronquee: tronque,
      credits: [],
      mots: rangs.map((rang) => ({
        motPreparationId: idImage(rang),
        forme: FORMES[rang - 1],
        selectionne: !exclus.has(idImage(rang)),
      })),
      pages: cartes.length === 0 ? [] : [{ numero: 1, cartes }],
    };
  }

  async function repondre(attendue: TestRequest, options?: Parameters<typeof resultat>[1]) {
    attendue.flush(resultat(attendue, options));
    await stabiliser();
  }

  async function cliquer(element: HTMLElement) {
    element.click();
    await stabiliser();
  }

  /** Ouvre la puce de filtre `cle` et choisit l'option `libelle` dans son menu. */
  async function filtrer(cle: string, libelle: string, themes = false) {
    await cliquer(racine.querySelector<HTMLButtonElement>(`button[data-filtre="${cle}"]`)!);
    if (themes) {
      serveur.expectOne('/api/themes').flush([{ id: THEME, nom: 'automne' }]);
      await stabiliser();
    }
    const option = [...document.querySelectorAll<HTMLButtonElement>('[role="menuitemradio"]')].find(
      (element) => texte(element) === libelle,
    )!;
    await cliquer(option);
  }

  async function ouvrirThematique() {
    await ouvrir('/fiches/generer?source=thematique');
    const premiere = requete();
    expect(corps(premiere)).toEqual({
      filtres: { provenance: 'tout' },
      modele: 'cartes',
      tri: 'saisie',
      cartesParPage: 4,
      motsExclus: [],
    });
    await repondre(premiere);
  }

  it('Ouvrir : Aperçu `filtres: { provenance: tout }`, Provenance et filtres visibles, « Retour aux fiches »', async () => {
    await ouvrirThematique();
    expect(pages()).toHaveLength(1);
    expect(liens()).toEqual(['Retour aux fiches']);
    expect(racine.querySelector('a.generation__retour')!.getAttribute('href')).toBe('/fiches');
    expect(bouton('Tout')!.getAttribute('aria-pressed')).toBe('true');
    expect(
      [...racine.querySelectorAll('app-barre-filtres [data-filtre]')].map((puce) =>
        puce.getAttribute('data-filtre'),
      ),
    ).toEqual(['section', 'themeId', 'categorie']);
    expect(texte(tronquee())).toBe('');
  });

  it('Filtrer : Thème « automne » puis GS, adresse et Aperçu suivent, titre prérempli « automne »', async () => {
    await ouvrirThematique();

    await filtrer('themeId', 'automne', true);
    expect(adresse()).toBe(`/fiches/generer?source=thematique&themeId=${THEME}`);
    const automne = requete();
    expect(corps(automne).filtres).toEqual({ provenance: 'tout', themeId: THEME });
    await repondre(automne, { titre: 'automne' });
    expect(champTitre().value).toBe('automne');

    await filtrer('section', 'GS');
    expect(adresse()).toBe(`/fiches/generer?source=thematique&themeId=${THEME}&section=gs`);
    const gs = requete();
    expect(corps(gs).filtres).toEqual({ provenance: 'tout', themeId: THEME, section: 'gs' });
    await repondre(gs, { titre: 'automne' });

    await cliquer(bouton('Mes mots')!);
    expect(adresse()).toContain('provenance=mes-mots');
    const mesMots = requete();
    expect(corps(mesMots).filtres).toEqual({
      provenance: 'mes-mots',
      themeId: THEME,
      section: 'gs',
    });
    await repondre(mesMots, { titre: 'automne' });
    expect(bouton('Mes mots')!.getAttribute('aria-pressed')).toBe('true');
  });

  it('Titre modifié : le titre saisi reste quand le Thème change', async () => {
    await ouvrirThematique();
    champTitre().value = 'Mon automne';
    champTitre().dispatchEvent(new Event('input'));
    await stabiliser();

    await filtrer('themeId', 'automne', true);
    await repondre(requete(), { titre: 'automne' });
    expect(champTitre().value).toBe('Mon automne');
    expect(texte(racine.querySelector('.page-export__titre'))).toBe('Mon automne');
  });

  it('Sans résultat : « Aucune image », « Effacer les filtres », exports indisponibles ; effacer garde la provenance', async () => {
    await ouvrir(`/fiches/generer?source=thematique&provenance=banque&section=ps&categorie=verbe`);
    const vide = requete();
    expect(corps(vide).filtres).toEqual({
      provenance: 'banque',
      section: 'ps',
      categorie: 'verbe',
    });
    await repondre(vide, { nombre: 0 });

    const etatVide = racine.querySelector('app-apercu-fiche app-etat-vide')!;
    expect(texte(etatVide.querySelector('.etat-vide__phrase'))).toBe('Aucune image');
    const effacer = etatVide.querySelector<HTMLButtonElement>('button')!;
    expect(texte(effacer)).toBe('Effacer les filtres');
    expect(bouton('Exporter en Word')!.getAttribute('aria-disabled')).toBe('true');
    expect(bouton('Exporter en PowerPoint')!.getAttribute('aria-disabled')).toBe('true');

    await cliquer(effacer);
    expect(adresse()).toBe('/fiches/generer?source=thematique&provenance=banque');
    const relance = requete();
    expect(corps(relance).filtres).toEqual({ provenance: 'banque' });
    await repondre(relance);
    expect(pages()).toHaveLength(1);
    expect(racine.ownerDocument.activeElement).toBe(racine.querySelector('h1'));
  });

  it('Tronquée : la phrase s’affiche (`role="status"`), absente sinon', async () => {
    await ouvrir('/fiches/generer?source=thematique');
    await repondre(requete(), { tronque: true });
    expect(tronquee()!.getAttribute('role')).toBe('status');
    expect(texte(tronquee())).toBe(MESSAGE_FICHE_TRONQUEE);

    await filtrer('section', 'MS');
    await repondre(requete());
    expect(texte(tronquee())).toBe('');
  });

  it('Exports : le corps Word porte les filtres de l’Aperçu affiché, sans `preparationId`', async () => {
    vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => undefined);
    await ouvrir(`/fiches/generer?source=thematique&themeId=${THEME}&section=gs`);
    const apercu = requete();
    await repondre(apercu, { titre: 'automne' });
    // Thème posé par l'adresse : la barre lit les Thèmes pour le nommer.
    serveur.expectOne('/api/themes').flush([{ id: THEME, nom: 'automne' }]);
    await stabiliser();
    expect(texte(racine.querySelector('button[data-filtre="themeId"]'))).toBe('Thème : automne');

    await cliquer(bouton('Exporter en Word')!);
    const exportWord = serveur.expectOne({ method: 'POST', url: URL_EXPORT });
    const corpsExport = exportWord.request.body as ExportFicheDto;
    expect(corpsExport.filtres).toEqual(corps(apercu).filtres);
    expect(corpsExport).not.toHaveProperty('preparationId');
    expect(corpsExport).not.toHaveProperty('imageIds');
    expect(corpsExport).toMatchObject({ titre: 'automne', modele: 'cartes', motsExclus: [] });
    exportWord.flush(new Blob(['docx']));
    await stabiliser();
    expect(announce).toHaveBeenCalledWith(ANNONCE_EXPORT_WORD, 'polite');
  });

  it('Retrait en planche : « Retirer » sur une rangée de 3 Images exclut les 3, annonce et nouvel Aperçu', async () => {
    await ouvrirThematique();
    await cliquer(bouton('Planche de catégorisation')!);
    const planche = requete();
    const reponse = resultat(planche);
    reponse.pages[0].cartes[0] = {
      ...reponse.pages[0].cartes[0],
      image: ficheImage(1),
      cadreVide: null,
      autresImages: [ficheImage(2), ficheImage(3)],
    };
    reponse.pages[0].cartes.splice(1, 2);
    planche.flush(reponse);
    await stabiliser();
    announce.mockClear();

    // Double clic : la rangée n'est exclue qu'une fois.
    const retirer = bouton('Retirer « feuille » de la fiche')!;
    retirer.click();
    retirer.click();
    await stabiliser();
    const retrait = requete();
    expect(corps(retrait)).toMatchObject({
      modele: 'planche',
      motsExclus: [idImage(1), idImage(2), idImage(3)],
    });
    expect(announce).toHaveBeenCalledExactlyOnceWith(annonceRetrait('feuille'), 'polite');
    await repondre(retrait);
    expect(racine.querySelectorAll('app-apercu-fiche figure')).toHaveLength(2);
    serveur.expectNone(URL_APERCU);

    // Rétablir une Image de la rangée la rétablit entière.
    const caseChataigne = [...racine.querySelectorAll('mat-checkbox')]
      .find((element) => texte(element) === 'châtaigne')!
      .querySelector<HTMLInputElement>('input')!;
    expect(caseChataigne.checked).toBe(false);
    announce.mockClear();
    await cliquer(caseChataigne);
    const retablissement = requete();
    expect(corps(retablissement).motsExclus).toEqual([]);
    expect(announce).toHaveBeenCalledExactlyOnceWith(annonceRetablissement('châtaigne'), 'polite');
    await repondre(retablissement);
    expect(
      [...racine.querySelectorAll<HTMLInputElement>('mat-checkbox input')].every(
        (element) => element.checked,
      ),
    ).toBe(true);
  });

  it('Sélection : `images=a,b,c` donne un Aperçu `imageIds` dans l’ordre, « Retour à la Banque »', async () => {
    await ouvrir(`/fiches/generer?images=${idImage(3)},${idImage(1)},${idImage(2)}`);
    const selection = requete();
    expect(corps(selection)).toEqual({
      imageIds: [idImage(3), idImage(1), idImage(2)],
      modele: 'cartes',
      tri: 'saisie',
      cartesParPage: 4,
      motsExclus: [],
    });
    await repondre(selection, { nombre: 3 });
    expect(liens()).toEqual(['Retour à la Banque']);
    expect(racine.querySelector('a.generation__retour')!.getAttribute('href')).toBe('/banque');
    expect(racine.querySelector('app-barre-filtres')).toBeNull();
    expect(bouton('Tout')).toBeUndefined();
    expect(champTitre().value).toBe('');
  });

  it('Une seule source : `preparation` l’emporte sur `source=thematique` et `images`', async () => {
    await ouvrir(
      `/fiches/generer?preparation=${PREPARATION}&source=thematique&images=${idImage(1)}`,
    );
    const attendue = requete();
    expect(corps(attendue)).toEqual({
      preparationId: PREPARATION,
      modele: 'cartes',
      tri: 'saisie',
      cartesParPage: 4,
      motsExclus: [],
    });
    await repondre(attendue);
    expect(liens()).toEqual(['Retour à la préparation']);
  });

  it('Filtre changé pendant une requête : seul le dernier Aperçu s’affiche', async () => {
    await ouvrirThematique();
    await filtrer('section', 'PS');
    await filtrer('section', 'GS');
    const [ps, gs] = serveur.match({ method: 'POST', url: URL_APERCU });
    expect(corps(ps).filtres).toEqual({ provenance: 'tout', section: 'ps' });
    expect(corps(gs).filtres).toEqual({ provenance: 'tout', section: 'gs' });

    await repondre(gs, { nombre: 2, titre: 'GS' });
    await repondre(ps, { nombre: 4, titre: 'PS' });
    expect(racine.querySelectorAll('app-apercu-fiche figure')).toHaveLength(2);
    expect(champTitre().value).toBe('GS');
  });

  it('Échec puis « Réessayer » : la requête rejouée porte les filtres du moment', async () => {
    await ouvrirThematique();
    await filtrer('section', 'PS');
    requete().flush(null, { status: 503, statusText: 'Service Unavailable' });
    await stabiliser();
    await filtrer('categorie', 'nom');
    requete().flush(null, { status: 503, statusText: 'Service Unavailable' });
    await stabiliser();
    expect(bandeau()).toBe(MESSAGES_PAR_CODE['erreur.interne']);

    await cliquer(bouton('Réessayer')!);
    const rejouee = requete();
    expect(corps(rejouee).filtres).toEqual({ provenance: 'tout', section: 'ps', categorie: 'nom' });
    await repondre(rejouee);
    expect(bandeau()).toBeUndefined();
  });

  it('Exclusions : un filtre ou une provenance changés repartent sans exclusion, en une seule requête', async () => {
    await ouvrirThematique();
    await cliquer(bouton('Retirer « feuille » de la fiche')!);
    const retrait = requete();
    expect(corps(retrait).motsExclus).toEqual([idImage(1)]);
    await repondre(retrait);

    await filtrer('section', 'GS');
    const gs = requete();
    expect(corps(gs)).toMatchObject({
      filtres: { provenance: 'tout', section: 'gs' },
      motsExclus: [],
    });
    await repondre(gs);

    await cliquer(bouton('Retirer « feuille » de la fiche')!);
    await repondre(requete());
    await cliquer(bouton('Mes mots')!);
    const mesMots = requete();
    expect(corps(mesMots).motsExclus).toEqual([]);
    await repondre(mesMots);
  });

  it('Exclusions : d’une Préparation à une autre, elles restent (comportement inchangé)', async () => {
    await ouvrir(`/fiches/generer?preparation=${PREPARATION}`);
    await repondre(requete());
    await cliquer(bouton('Retirer « feuille » de la fiche')!);
    await repondre(requete());

    const autre = '0190f0a0-0000-7000-8000-00000000d002';
    await harnais.navigateByUrl(`/fiches/generer?preparation=${autre}`);
    await stabiliser();
    const suivante = requete();
    expect(corps(suivante)).toMatchObject({ preparationId: autre, motsExclus: [idImage(1)] });
    await repondre(suivante);
  });

  it('Titre : un autre genre de source le repréremplit, même modifié', async () => {
    await ouvrirThematique();
    champTitre().value = 'Mon automne';
    champTitre().dispatchEvent(new Event('input'));
    await stabiliser();

    await harnais.navigateByUrl(`/fiches/generer?images=${idImage(2)},${idImage(1)}`);
    await stabiliser();
    const selection = requete();
    expect(corps(selection).imageIds).toEqual([idImage(2), idImage(1)]);
    await repondre(selection, { nombre: 2, titre: '' });
    expect(champTitre().value).toBe('');
    expect(liens()).toEqual(['Retour à la Banque']);
  });

  it('Sans source : `images=` sans identifiant valide, aucune requête, message générique', async () => {
    await ouvrir('/fiches/generer?images=abc,1-2-3');
    serveur.expectNone(URL_APERCU);
    expect(bandeau()).toBe(MESSAGE_SOURCE_ABSENTE);
    expect(MESSAGE_SOURCE_ABSENTE).toContain('Fiche thématique');
    expect(MESSAGE_SOURCE_ABSENTE).toContain('Banque');
    expect(liens()).toEqual(['Retour aux préparations']);
  });

  it('Sélection de plus de 100 Images par l’adresse : aucune requête, « Une fiche compte 100 images au plus. »', async () => {
    const ids = Array.from({ length: 101 }, (_, index) => idImage(index + 1));
    await ouvrir(`/fiches/generer?images=${ids.join(',')}`);
    serveur.expectNone(URL_APERCU);
    expect(bandeau()).toBe(INDICATION_FICHE_TROP_GRANDE);
    expect(bouton('Réessayer')).toBeUndefined();
    expect(liens()).toEqual(['Retour à la Banque']);
  });

  it('« Effacer les filtres » de la barre : le focus reste dans les Réglages', async () => {
    await ouvrir('/fiches/generer?source=thematique&section=gs');
    await repondre(requete());
    const effacer = [
      ...racine.querySelectorAll<HTMLButtonElement>('app-barre-filtres button'),
    ].find((element) => texte(element) === 'Effacer les filtres')!;
    effacer.focus();
    await cliquer(effacer);
    expect(adresse()).toBe('/fiches/generer?source=thematique');
    await repondre(requete());
    expect(racine.ownerDocument.activeElement).not.toBe(racine.querySelector('h1'));
  });

  it('Sans filtre ni résultat : l’État vide dit seulement « Aucune image »', async () => {
    await ouvrir('/fiches/generer?source=thematique');
    await repondre(requete(), { nombre: 0 });
    const etatVide = racine.querySelector('app-apercu-fiche app-etat-vide')!;
    expect(texte(etatVide)).toBe('Aucune image');
    expect(etatVide.querySelector('button')).toBeNull();
  });

  it('Sélection : Word puis PowerPoint envoient `imageIds` dans l’ordre, sans `filtres` ni `preparationId`', async () => {
    vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => undefined);
    const ordre = [idImage(3), idImage(1), idImage(2)];
    await ouvrir(`/fiches/generer?images=${ordre.join(',')}`);
    await repondre(requete(), { nombre: 3 });

    for (const [libelle, url] of [
      ['Exporter en Word', URL_EXPORT],
      ['Exporter en PowerPoint', '/api/fiches/export-powerpoint'],
    ]) {
      await cliquer(bouton(libelle)!);
      const attendue = serveur.expectOne({ method: 'POST', url });
      const corpsExport = attendue.request.body as ExportFicheDto;
      expect(corpsExport.imageIds).toEqual(ordre);
      expect(corpsExport).not.toHaveProperty('filtres');
      expect(corpsExport).not.toHaveProperty('preparationId');
      attendue.flush(new Blob(['fichier']));
      await stabiliser();
    }
  });

  it('Filtre changé pendant un export : le fichier reçu ensuite n’est ni téléchargé ni annoncé', async () => {
    const clic = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => undefined);
    await ouvrirThematique();
    await cliquer(bouton('Exporter en Word')!);
    const exportWord = serveur.expectOne({ method: 'POST', url: URL_EXPORT });
    announce.mockClear();

    await filtrer('section', 'GS');
    const gs = requete();
    exportWord.flush(new Blob(['docx']));
    await stabiliser();
    expect(clic).not.toHaveBeenCalled();
    expect(announce).not.toHaveBeenCalled();
    expect(racine.querySelector('mat-progress-bar')).toBeNull();
    await repondre(gs);
  });

  it('Page quittée : l’Aperçu thématique reçu après la sortie n’écrit ni n’annonce rien', async () => {
    await ouvrirThematique();
    await filtrer('section', 'GS');
    const gs = requete();
    const titreAvant = champTitre().value;
    harnais.fixture.destroy();
    gs.flush(resultat(gs, { nombre: 1, titre: 'GS' }));
    await tour();
    expect(announce).not.toHaveBeenCalled();
    expect(champTitre().value).toBe(titreAvant);
    expect(racine.querySelectorAll('app-apercu-fiche figure')).toHaveLength(FORMES.length);
  });
  describe('Refaire (story 4.7)', () => {
    const FICHE = '0190f0a0-0000-7000-8000-0000000b0001';
    const HIVER = '0190f0a0-0000-7000-8000-0000000c0002';
    const adresseThematique = (theme: string) =>
      `/fiches/generer?source=thematique&provenance=tout&themeId=${theme}&fiche=${FICHE}`;

    function ficheThematique(titre: string): FicheHistoriqueDto {
      return {
        id: FICHE,
        titre,
        consigne: '',
        modele: 'liste',
        tri: 'alphabetique',
        cartesParPage: 2,
        ecritures: ['script'],
        afficherArticle: false,
        exporteeLe: '2026-12-07T12:00:00Z',
        sourceDisponible: true,
        source: {
          type: 'filtres',
          libelle: 'automne',
          filtres: { provenance: 'tout', themeId: THEME },
        },
      };
    }

    async function refaireAutomne(titre: string) {
      await ouvrir(adresseThematique(THEME), [ficheThematique(titre)]);
      const premiere = requete();
      expect(corps(premiere)).toEqual({
        filtres: { provenance: 'tout', themeId: THEME },
        modele: 'liste',
        tri: 'alphabetique',
        cartesParPage: 2,
        motsExclus: [],
      });
      await repondre(premiere, { titre: 'automne' });
      // Thème posé par l'adresse : la barre lit les Thèmes pour le nommer.
      serveur.expectOne('/api/themes').flush([
        { id: THEME, nom: 'automne' },
        { id: HIVER, nom: 'hiver' },
      ]);
      await stabiliser();
      expect(champTitre().value).toBe(titre);
      // `fiche` appliquée : retirée de l'adresse, un rechargement ne la réappliquerait pas.
      expect(adresse()).toBe(`/fiches/generer?source=thematique&provenance=tout&themeId=${THEME}`);
    }

    it('Refaire une thématique « automne » puis Thème « hiver » : nouvel Aperçu, titre « hiver », autres réglages gardés', async () => {
      await refaireAutomne('automne');

      await harnais.navigateByUrl(
        `/fiches/generer?source=thematique&provenance=tout&themeId=${HIVER}`,
      );
      await stabiliser();
      const hiver = requete();
      expect(corps(hiver)).toEqual({
        filtres: { provenance: 'tout', themeId: HIVER },
        modele: 'liste',
        tri: 'alphabetique',
        cartesParPage: 2,
        motsExclus: [],
      });
      await repondre(hiver, { titre: 'hiver' });
      expect(champTitre().value).toBe('hiver');
      serveur.expectNone(URL_APERCU);
    });

    it('Titre saisi : une Fiche refaite au titre « Mes fruits » le garde quand le Thème change', async () => {
      await refaireAutomne('Mes fruits');

      await harnais.navigateByUrl(
        `/fiches/generer?source=thematique&provenance=tout&themeId=${HIVER}`,
      );
      await stabiliser();
      await repondre(requete(), { titre: 'hiver' });
      expect(champTitre().value).toBe('Mes fruits');
    });

    it('Refaire une sélection : les Images dans l’ordre, aux réglages de la Fiche', async () => {
      const ordre = [idImage(3), idImage(1), idImage(2)];
      await ouvrir(`/fiches/generer?images=${ordre.join(',')}&fiche=${FICHE}`, [
        {
          ...ficheThematique('Ma sélection'),
          source: { type: 'selection', imageIds: ordre },
        },
      ]);
      const premiere = requete();
      expect(corps(premiere)).toEqual({
        imageIds: ordre,
        modele: 'liste',
        tri: 'alphabetique',
        cartesParPage: 2,
        motsExclus: [],
      });
      await repondre(premiere);
      expect(champTitre().value).toBe('Ma sélection');
    });
  });
});
