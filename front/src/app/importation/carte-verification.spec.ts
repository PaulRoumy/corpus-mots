import { provideHttpClient } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
  TestRequest,
} from '@angular/common/http/testing';
import { Component, signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MATERIAL_ANIMATIONS } from '@angular/material/core';
import { ImportPaireDto } from '../api/models/import-paire-dto';
import { MESSAGES_PAR_CODE } from '../commun/erreurs/message-erreur';
import { provideIcones } from '../commun/icones';
import { libellePuceSens } from '../preparations/panneau-detection';
import { BasculeSelection } from '../commun/selection/case-selection';
import {
  ALBUM_REQUIS,
  AUCUN_MOT_PROPOSE,
  CarteVerification,
  ConflitCarte,
  libelleSensImport,
  MOT_TROP_LONG,
  SignauxValidation,
} from './carte-verification';

const BROUILLON = '0190f0a0-0000-7000-8000-0000000b0001';
const MOT_LOUP = '0190f0a0-0000-7000-8000-00000000c001';
const SENS_ANIMAL = '0190f0a0-0000-7000-8000-00000000d001';
const SENS_MECHANT = '0190f0a0-0000-7000-8000-00000000d002';
const SENS_FOUR = '0190f0a0-0000-7000-8000-00000000d003';
const PAIRE: ImportPaireDto = {
  id: '0190f0a0-0000-7000-8000-000000000a01',
  motPropose: 'citrouille',
  ordre: 1,
  largeur: 200,
  hauteur: 150,
  ecartee: false,
  typeImage: 'inconnu',
  motManquant: false,
  sensAChoisir: false,
  themes: [],
  sections: [],
  albumRequis: false,
  imageId: null,
  detection: { forme: 'citrouille', sens: [] },
};
const URL_PAIRE = `/api/imports/${BROUILLON}/paires/${PAIRE.id}`;
const URL_SENS = `${URL_PAIRE}/sens`;
const URL_MINIATURE = `${URL_PAIRE}/fichier`;

/** Paire « loup », Mot existant à deux Sens, Sens à choisir. */
const LOUP: ImportPaireDto = {
  ...PAIRE,
  motPropose: 'loup',
  sensAChoisir: true,
  detection: {
    forme: 'loup',
    motId: MOT_LOUP,
    sens: [
      { id: SENS_ANIMAL, libelle: 'animal', categorie: 'nom', aCompleter: false },
      { id: SENS_MECHANT, libelle: 'méchant', categorie: 'adjectif', aCompleter: false },
    ],
  },
};

/** Hôte qui tient la paire et la remplace par chaque réponse, comme la page d'Import. */
@Component({
  imports: [CarteVerification],
  template: `
    @if (affichee()) {
      <app-carte-verification
        [brouillonId]="brouillon"
        [paire]="paire()"
        nomFichier="Imagier automne.docx"
        (modifiee)="modifiees.push($event); paire.set($event)"
        (ecarter)="ecarts = ecarts + 1"
        [cochee]="cochee()"
        [figee]="figee()"
        (basculer)="bascules.push($event)"
        [lectureSeule]="lectureSeule()"
        [signaux]="signaux()"
        [refus]="refus()"
        (occupee)="occupations.push($event)"
        (conflit)="conflits.push($event)"
      />
    }
  `,
})
class Hote {
  readonly brouillon = BROUILLON;
  readonly paire = signal(PAIRE);
  readonly affichee = signal(true);
  readonly modifiees: ImportPaireDto[] = [];
  readonly cochee = signal(false);
  readonly figee = signal(false);
  readonly bascules: BasculeSelection[] = [];
  readonly lectureSeule = signal(false);
  readonly signaux = signal<SignauxValidation | null>(null);
  readonly refus = signal<string | null>(null);
  readonly occupations: boolean[] = [];
  readonly conflits: ConflitCarte[] = [];
  ecarts = 0;
}

describe('Carte de vérification d’Import', () => {
  let fixture: ComponentFixture<Hote>;
  let serveur: HttpTestingController;
  const original = { creer: URL.createObjectURL, revoquer: URL.revokeObjectURL };

  const tour = () => new Promise((fin) => setTimeout(fin));
  async function stabiliser() {
    await tour();
    await fixture.whenStable();
    await tour();
  }

  beforeEach(() => {
    URL.createObjectURL = vi.fn(() => 'blob:http://localhost/miniature');
    URL.revokeObjectURL = vi.fn();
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

  afterEach(() => {
    serveur
      .match((requete) => requete.url === URL_MINIATURE)
      .forEach((requete) => requete.flush(new Blob()));
    serveur.verify();
    fixture?.destroy();
    URL.createObjectURL = original.creer;
    URL.revokeObjectURL = original.revoquer;
  });

  async function monter(paire: ImportPaireDto = PAIRE) {
    fixture = TestBed.createComponent(Hote);
    fixture.componentInstance.paire.set(paire);
    document.body.appendChild(fixture.nativeElement);
    await stabiliser();
  }

  const hote = () => fixture.componentInstance;
  const racine = () => fixture.nativeElement as HTMLElement;
  const texte = (selecteur: string) =>
    racine().querySelector(selecteur)?.textContent?.replace(/\s+/g, ' ').trim();
  const champ = () => racine().querySelector<HTMLInputElement>('input.carte-verification__mot')!;
  const boutons = () => [...racine().querySelectorAll<HTMLButtonElement>('button')];
  const nom = (element: Element) =>
    element.getAttribute('aria-label') ?? element.textContent?.replace(/\s+/g, ' ').trim();
  const bouton = (libelle: string) => boutons().find((element) => nom(element) === libelle);
  const puces = () => [
    ...racine().querySelectorAll<HTMLButtonElement>('.carte-verification__puce'),
  ];

  async function taper(valeur: string) {
    champ().focus();
    champ().value = valeur;
    champ().dispatchEvent(new Event('input'));
    await stabiliser();
  }

  async function quitter() {
    champ().dispatchEvent(new Event('blur'));
    await stabiliser();
  }

  async function touche(key: string) {
    champ().dispatchEvent(new KeyboardEvent('keydown', { key, bubbles: true, cancelable: true }));
    await stabiliser();
  }

  async function cliquer(element: HTMLElement | undefined) {
    element!.click();
    await stabiliser();
  }

  async function repondre(requete: TestRequest, reponse: ImportPaireDto) {
    requete.flush(reponse);
    await stabiliser();
  }

  it('miniature par le client généré, champ « Mot » prérempli, Badge de type « inconnu », fichier d’origine', async () => {
    await monter();

    const requete = serveur.expectOne((r) => r.url === URL_MINIATURE);
    expect(requete.request.params.get('taille')).toBe('miniature');
    requete.flush(new Blob(['png']));
    await stabiliser();

    const image = racine().querySelector('img')!;
    expect(image.getAttribute('src')).toBe('blob:http://localhost/miniature');
    expect(image.getAttribute('alt')).toBe('Image de « citrouille »');
    expect(champ().value).toBe('citrouille');
    expect(champ().maxLength).toBe(104);
    expect(texte('app-badge-type-image')).toBe('Type : inconnu');
    expect(texte('.carte-verification__fichier')).toBe("Fichier d'origine : Imagier automne.docx");
    const carte = racine().querySelector('article')!;
    expect(texte(`#${carte.getAttribute('aria-labelledby')}`)).toBe('citrouille');
    expect(carte.classList).not.toContain('carte-verification--probleme');
  });

  it('clavier : champ, puces, « Nouveau sens » et « Écarter » atteignables et nommés d’après le Mot', async () => {
    await monter(LOUP);

    expect(champ().getAttribute('aria-label')).toBe('Mot « loup »');
    expect(champ().tabIndex).toBe(0);
    expect(puces().map((puce) => nom(puce))).toEqual([
      'animal (nom), sens de « loup »',
      'méchant (adjectif), sens de « loup »',
    ]);
    puces().forEach((puce) => expect(puce.tabIndex).toBe(0));
    const groupe = racine().querySelector('[role="group"]')!;
    expect(groupe.getAttribute('aria-label')).toBe('Sens de « loup »');
    expect(groupe.querySelector('.creation-sens__ouvrir')).not.toBeNull();
    const ecarter = bouton('Écarter la paire « loup »')!;
    expect(ecarter.textContent?.trim()).toBe('Écarter');
    expect(ecarter.disabled).toBe(false);
  });

  it('Correction : « lou » changé en « loup », puis Tab : un PATCH, « existe déjà » et les Sens de « loup »', async () => {
    await monter({ ...PAIRE, motPropose: 'lou', detection: { forme: 'lou', sens: [] } });
    expect(texte('.carte-verification__etat')).toBe('nouveau mot');

    await taper('loup');
    serveur.expectNone({ method: 'PATCH', url: URL_PAIRE });
    await quitter();

    const correction = serveur.expectOne({ method: 'PATCH', url: URL_PAIRE });
    expect(correction.request.body).toEqual({ motPropose: 'loup' });
    await repondre(correction, LOUP);

    expect(texte('.carte-verification__etat')).toBe('existe déjà');
    expect(puces().map((puce) => puce.textContent?.replace(/\s+/g, ' ').trim())).toEqual([
      'animal (nom), sens de « loup »',
      'méchant (adjectif), sens de « loup »',
    ]);
    expect(hote().modifiees).toEqual([LOUP]);
    expect(champ().value).toBe('loup');
  });

  it('Sans changement : champ quitté sans modification, aucun appel', async () => {
    await monter();
    champ().focus();
    await quitter();
    await taper('citrouille');
    await quitter();
    serveur.expectNone({ method: 'PATCH', url: URL_PAIRE });
  });

  it('Entrée enregistre (un PATCH, pas de second à la sortie) ; Échap rétablit la valeur enregistrée sans appel', async () => {
    await monter();
    await taper('potiron');
    await touche('Enter');
    const correction = serveur.expectOne({ method: 'PATCH', url: URL_PAIRE });
    // Tab juste après Entrée : la même valeur ne repart pas.
    await quitter();
    serveur.expectNone({ method: 'PATCH', url: URL_PAIRE });
    await repondre(correction, {
      ...PAIRE,
      motPropose: 'potiron',
      detection: { forme: 'potiron', sens: [] },
    });

    await taper('potir');
    await touche('Escape');
    expect(champ().value).toBe('potiron');
    await quitter();
    serveur.expectNone({ method: 'PATCH', url: URL_PAIRE });
  });

  it('Mot nouveau : « nouveau mot » et bouton « Nouveau sens »', async () => {
    await monter();
    expect(texte('.carte-verification__etat')).toBe('nouveau mot');
    expect(bouton('Nouveau sens')).toBeDefined();
    expect(puces()).toHaveLength(0);
    expect(racine().querySelector('.carte-verification__a-choisir')).toBeNull();
  });

  it('Sens unique : « Sens : four (nom) », pas de « Sens à choisir »', async () => {
    await monter({
      ...PAIRE,
      motPropose: 'four',
      detection: {
        forme: 'four',
        motId: MOT_LOUP,
        sens: [{ id: SENS_FOUR, libelle: 'four', categorie: 'nom', aCompleter: false }],
      },
      sensChoisi: { sensId: SENS_FOUR },
    });
    expect(texte('.carte-verification__etat')).toBe('existe déjà');
    expect(texte('.carte-verification__sens')).toBe('Sens : four (nom)');
    expect(racine().querySelector('.carte-verification__a-choisir')).toBeNull();
    expect(puces()).toHaveLength(0);
  });

  it('Sens à choisir : libellé et deux puces ; un clic envoie le Sens, le libellé disparaît, la puce est pressée', async () => {
    await monter(LOUP);
    expect(texte('.carte-verification__a-choisir')).toBe('Sens à choisir');
    expect(puces().map((puce) => puce.getAttribute('aria-pressed'))).toEqual(['false', 'false']);

    await cliquer(puces()[1]);
    const choix = serveur.expectOne({ method: 'PUT', url: URL_SENS });
    expect(choix.request.body).toEqual({ sensId: SENS_MECHANT });
    await repondre(choix, { ...LOUP, sensAChoisir: false, sensChoisi: { sensId: SENS_MECHANT } });

    expect(racine().querySelector('.carte-verification__a-choisir')).toBeNull();
    expect(puces().map((puce) => puce.getAttribute('aria-pressed'))).toEqual(['false', 'true']);
    expect(puces()[1].querySelector('mat-icon[svgIcon="coche"]')).not.toBeNull();
    expect(texte('.carte-verification__sens')).toBe('Sens : méchant (adjectif)');
  });

  it('Nouveau Sens : Création de Sens « animal », nom, puis « Nouveau sens : animal (nom) »', async () => {
    await monter(LOUP);
    await cliquer(bouton('Nouveau sens'));
    const libelle = racine().querySelector<HTMLInputElement>('.creation-sens__libelle')!;
    libelle.value = 'bête';
    libelle.dispatchEvent(new Event('input'));
    await stabiliser();
    await cliquer(bouton('Créer le sens'));

    const choix = serveur.expectOne({ method: 'PUT', url: URL_SENS });
    // Catégorie préremplie avec celle du premier Sens visible.
    expect(choix.request.body).toEqual({ nouveauSens: { libelle: 'bête', categorie: 'nom' } });
    await repondre(choix, {
      ...LOUP,
      sensAChoisir: false,
      sensChoisi: { nouveauSens: { libelle: 'bête', categorie: 'nom' } },
    });

    expect(texte('.carte-verification__sens')).toBe('Nouveau sens : bête (nom)');
    expect(racine().querySelector('.creation-sens')).toBeNull();
    expect(document.activeElement).toBe(bouton('Nouveau sens'));
  });

  it('Libellé refusé : 400 sens.libelle_invalide, message sous le champ du libellé', async () => {
    await monter(LOUP);
    await cliquer(bouton('Nouveau sens'));
    const libelle = racine().querySelector<HTMLInputElement>('.creation-sens__libelle')!;
    libelle.value = 'animal';
    libelle.dispatchEvent(new Event('input'));
    await stabiliser();
    await cliquer(bouton('Créer le sens'));

    serveur
      .expectOne({ method: 'PUT', url: URL_SENS })
      .flush({ code: 'sens.libelle_invalide' }, { status: 400, statusText: 'Bad Request' });
    await stabiliser();

    expect(texte('.creation-sens mat-error')).toBe(MESSAGES_PAR_CODE['sens.libelle_invalide']);
    expect(racine().querySelector('.carte-verification__erreur')).toBeNull();
  });

  it('Mot manquant : carte à problème « mot manquant », sans détection ; corriger le Mot la rend normale', async () => {
    await monter({ ...PAIRE, motPropose: '', motManquant: true, detection: undefined });

    const carte = racine().querySelector('article')!;
    expect(carte.classList).toContain('carte-verification--probleme');
    expect(texte('.carte-verification__probleme')).toBe('mot manquant');
    expect(texte(`#${carte.getAttribute('aria-labelledby')}`)).toBe('mot manquant');
    expect(racine().querySelector('.carte-verification__detection')).toBeNull();
    expect(racine().querySelector('app-creation-sens')).toBeNull();
    expect(champ().placeholder).toBe(AUCUN_MOT_PROPOSE);
    expect(champ().getAttribute('aria-label')).toBe('Mot, aucun mot proposé');
    expect(bouton('Écarter la paire sans mot')).toBeDefined();
    expect(racine().querySelector('img')?.getAttribute('alt')).toBe('Image sans mot proposé');

    await taper('lune');
    await quitter();
    await repondre(serveur.expectOne({ method: 'PATCH', url: URL_PAIRE }), {
      ...PAIRE,
      motPropose: 'lune',
      detection: { forme: 'lune', sens: [] },
    });

    expect(carte.classList).not.toContain('carte-verification--probleme');
    expect(racine().querySelector('.carte-verification__probleme')).toBeNull();
    expect(texte('.carte-verification__etat')).toBe('nouveau mot');
  });

  it('Badge : type de la paire, « inconnu » par défaut', async () => {
    await monter({ ...PAIRE, typeImage: 'image_album' });
    expect(texte('app-badge-type-image')).toBe("Type : image d'album");
  });

  it('Écarter : émis vers la page', async () => {
    await monter();
    await cliquer(bouton('Écarter la paire « citrouille »'));
    expect(hote().ecarts).toBe(1);
  });

  it('Échec puis Réessayer : la valeur reste, « Réessayer » renvoie la même valeur une fois ; une frappe remplace la tentative', async () => {
    await monter();
    await taper('potiron');
    await quitter();
    serveur
      .expectOne({ method: 'PATCH', url: URL_PAIRE })
      .flush(null, { status: 500, statusText: 'Erreur' });
    await stabiliser();

    expect(champ().value).toBe('potiron');
    const alerte = racine().querySelector('.carte-verification__erreur')!;
    expect(alerte.getAttribute('role')).toBe('alert');
    expect(alerte.textContent).toContain(MESSAGES_PAR_CODE['erreur.interne']);
    // Le clic sur « Réessayer » fait d'abord quitter le champ : rien ne part, le bouton reste.
    champ().focus();
    await quitter();
    serveur.expectNone({ method: 'PATCH', url: URL_PAIRE });
    await cliquer(bouton('Réessayer pour la paire « citrouille »'));

    const reessai = serveur.expectOne({ method: 'PATCH', url: URL_PAIRE });
    expect(reessai.request.body).toEqual({ motPropose: 'potiron' });
    expect(bouton('Réessayer pour la paire « citrouille »')).toBeUndefined();
    reessai.flush(null, { status: 503, statusText: 'Erreur' });
    await stabiliser();

    await taper('potirons');
    expect(racine().querySelector('.carte-verification__erreur')).toBeNull();
    await quitter();
    const nouvelle = serveur.expectOne({ method: 'PATCH', url: URL_PAIRE });
    expect(nouvelle.request.body).toEqual({ motPropose: 'potirons' });
    await repondre(nouvelle, { ...PAIRE, motPropose: 'potirons' });
    expect(champ().value).toBe('potirons');
  });

  it('Refus : 400 importation.mot_invalide ou 409 importation.brouillon_clos, message traduit sans « Réessayer »', async () => {
    await monter();
    await taper('x'.repeat(101));
    await quitter();
    serveur
      .expectOne({ method: 'PATCH', url: URL_PAIRE })
      .flush({ code: 'importation.mot_invalide' }, { status: 400, statusText: 'Bad Request' });
    await stabiliser();
    expect(texte('.carte-verification__erreur')).toBe(
      MESSAGES_PAR_CODE['importation.mot_invalide'],
    );
    expect(bouton('Réessayer pour la paire « citrouille »')).toBeUndefined();

    await taper('potiron');
    await quitter();
    serveur
      .expectOne({ method: 'PATCH', url: URL_PAIRE })
      .flush({ code: 'importation.brouillon_clos' }, { status: 409, statusText: 'Conflict' });
    await stabiliser();
    expect(texte('.carte-verification__erreur')).toBe(
      MESSAGES_PAR_CODE['importation.brouillon_clos'],
    );
    expect(bouton('Réessayer pour la paire « citrouille »')).toBeUndefined();
  });

  it('Choix de Sens en échec passager : message et « Réessayer », qui renvoie le même Sens une fois', async () => {
    await monter(LOUP);
    await cliquer(puces()[0]);
    serveur
      .expectOne({ method: 'PUT', url: URL_SENS })
      .flush(null, { status: 500, statusText: 'Erreur' });
    await stabiliser();
    expect(texte('.carte-verification__erreur')).toContain(MESSAGES_PAR_CODE['erreur.interne']);

    await cliquer(bouton('Réessayer pour la paire « loup »'));
    const reessai = serveur.expectOne({ method: 'PUT', url: URL_SENS });
    expect(reessai.request.body).toEqual({ sensId: SENS_ANIMAL });
    await repondre(reessai, { ...LOUP, sensAChoisir: false, sensChoisi: { sensId: SENS_ANIMAL } });
    expect(racine().querySelector('.carte-verification__erreur')).toBeNull();
  });

  it('Sens refusé : 400 importation.sens_invalide, message traduit sans « Réessayer »', async () => {
    await monter(LOUP);
    await cliquer(puces()[0]);
    serveur
      .expectOne({ method: 'PUT', url: URL_SENS })
      .flush({ code: 'importation.sens_invalide' }, { status: 400, statusText: 'Bad Request' });
    await stabiliser();
    expect(texte('.carte-verification__erreur')).toBe(
      MESSAGES_PAR_CODE['importation.sens_invalide'],
    );
    expect(bouton('Réessayer pour la paire « loup »')).toBeUndefined();
  });

  it('Carte retirée pendant la requête : la réponse n’est pas affichée, rien n’est émis, aucune erreur', async () => {
    await monter();
    await taper('potiron');
    await quitter();
    const correction = serveur.expectOne({ method: 'PATCH', url: URL_PAIRE });

    hote().affichee.set(false);
    await stabiliser();
    await repondre(correction, { ...PAIRE, motPropose: 'potiron' });

    expect(hote().modifiees).toEqual([]);
    expect(racine().querySelector('app-carte-verification')).toBeNull();
  });

  it('Geste concurrent : double clic sur une puce, une seule requête', async () => {
    await monter(LOUP);
    puces()[0].click();
    puces()[0].click();
    await stabiliser();
    expect(puces()[0].getAttribute('aria-disabled')).toBe('true');
    const choix = serveur.expectOne({ method: 'PUT', url: URL_SENS });
    await repondre(choix, { ...LOUP, sensAChoisir: false, sensChoisi: { sensId: SENS_ANIMAL } });
    expect(puces()[0].getAttribute('aria-disabled')).toBe('false');
  });

  it('Geste concurrent : deux corrections rapprochées, deux PATCH successifs et non parallèles', async () => {
    await monter();
    await taper('potiron');
    await quitter();
    await taper('courge');
    await touche('Enter');
    const premiere = serveur.expectOne({ method: 'PATCH', url: URL_PAIRE });
    expect(premiere.request.body).toEqual({ motPropose: 'potiron' });
    await repondre(premiere, { ...PAIRE, motPropose: 'potiron' });

    // La frappe faite pendant l'envoi reste dans le champ, puis part à son tour.
    expect(champ().value).toBe('courge');
    const seconde = serveur.expectOne({ method: 'PATCH', url: URL_PAIRE });
    expect(seconde.request.body).toEqual({ motPropose: 'courge' });
    await repondre(seconde, { ...PAIRE, motPropose: 'courge' });

    expect(champ().value).toBe('courge');
    expect(hote().modifiees.map((paire) => paire.motPropose)).toEqual(['potiron', 'courge']);
  });

  it('Frappe pendant l’envoi : la réponse ne remplace pas la saisie en cours', async () => {
    await monter();
    await taper('potiron');
    await quitter();
    const correction = serveur.expectOne({ method: 'PATCH', url: URL_PAIRE });
    await taper('potirons');
    await repondre(correction, { ...PAIRE, motPropose: 'potiron' });

    expect(champ().value).toBe('potirons');
    serveur.expectNone({ method: 'PATCH', url: URL_PAIRE });
    await quitter();
    expect(serveur.expectOne({ method: 'PATCH', url: URL_PAIRE }).request.body).toEqual({
      motPropose: 'potirons',
    });
  });

  it('Échap pendant l’envoi : la valeur en cours d’envoi revient, l’attente est abandonnée, aucun appel', async () => {
    await monter();
    await taper('potiron');
    await quitter();
    const correction = serveur.expectOne({ method: 'PATCH', url: URL_PAIRE });
    await taper('courge');
    await quitter();
    await touche('Escape');

    expect(champ().value).toBe('potiron');
    await repondre(correction, { ...PAIRE, motPropose: 'potiron' });
    await quitter();
    serveur.expectNone({ method: 'PATCH', url: URL_PAIRE });
    expect(champ().value).toBe('potiron');
  });

  it('Création de Sens en échec : la promesse rejette, le formulaire reste ouvert avec le message', async () => {
    await monter(LOUP);
    await cliquer(bouton('Nouveau sens'));
    const libelle = racine().querySelector<HTMLInputElement>('.creation-sens__libelle')!;
    libelle.value = 'bête';
    libelle.dispatchEvent(new Event('input'));
    await stabiliser();
    await cliquer(bouton('Créer le sens'));

    serveur
      .expectOne({ method: 'PUT', url: URL_SENS })
      .flush(null, { status: 500, statusText: 'Erreur' });
    await stabiliser();

    expect(racine().querySelector('.creation-sens')).not.toBeNull();
    expect(texte('.creation-sens__erreur')).toBe(MESSAGES_PAR_CODE['erreur.interne']);
    expect(hote().modifiees).toEqual([]);
    expect(puces()[0].getAttribute('aria-disabled')).toBe('false');
  });

  it('Puces et Création de Sens désactivées pendant une correction', async () => {
    await monter(LOUP);
    await taper('loups');
    await quitter();
    const correction = serveur.expectOne({ method: 'PATCH', url: URL_PAIRE });

    expect(puces()[0].getAttribute('aria-disabled')).toBe('true');
    await cliquer(puces()[0]);
    serveur.expectNone({ method: 'PUT', url: URL_SENS });
    expect(bouton('Nouveau sens')!.disabled).toBe(true);
    await repondre(correction, LOUP);
  });

  it('Écarter pendant une correction : émis après la réponse, le clic n’est pas perdu', async () => {
    await monter();
    await taper('potiron');
    await quitter();
    const correction = serveur.expectOne({ method: 'PATCH', url: URL_PAIRE });
    await cliquer(bouton('Écarter la paire « citrouille »'));
    expect(hote().ecarts).toBe(0);

    await repondre(correction, { ...PAIRE, motPropose: 'potiron' });
    expect(hote().modifiees.map((paire) => paire.motPropose)).toEqual(['potiron']);
    expect(hote().ecarts).toBe(1);
  });

  it('Correction qui change la forme : la Création de Sens dépliée pour l’ancien Mot est repliée et vidée', async () => {
    await monter(LOUP);
    await cliquer(bouton('Nouveau sens'));
    const libelle = racine().querySelector<HTMLInputElement>('.creation-sens__libelle')!;
    libelle.value = 'bête';
    libelle.dispatchEvent(new Event('input'));
    await stabiliser();

    await taper('lune');
    await quitter();
    await repondre(serveur.expectOne({ method: 'PATCH', url: URL_PAIRE }), {
      ...PAIRE,
      motPropose: 'lune',
      detection: { forme: 'lune', sens: [] },
    });

    expect(racine().querySelector('.creation-sens')).toBeNull();
    await cliquer(bouton('Nouveau sens'));
    expect(racine().querySelector<HTMLInputElement>('.creation-sens__libelle')!.value).toBe('');
  });

  it('Libellé d’un Sens : même règle que les puces de la Préparation, « à compléter » sans catégorie', async () => {
    const exemples = [
      { id: SENS_ANIMAL, libelle: 'à compléter', aCompleter: true },
      { id: SENS_ANIMAL, libelle: 'animal', categorie: 'nom' as const, aCompleter: false },
      { id: SENS_ANIMAL, libelle: 'vite', categorie: 'adverbe' as const, aCompleter: false },
    ];
    for (const sens of exemples) {
      expect(libelleSensImport(sens)).toBe(libellePuceSens(sens));
    }
    await monter({
      ...LOUP,
      detection: {
        ...LOUP.detection!,
        sens: [LOUP.detection!.sens[0], exemples[0]].map((sens, index) => ({
          ...sens,
          id: index === 0 ? SENS_ANIMAL : SENS_MECHANT,
        })),
      },
    });
    expect(puces()[1].textContent?.replace(/\s+/g, ' ').trim()).toBe(
      'à compléter, sens de « loup »',
    );
  });

  it('miniature en échec : pictogramme de repli, alternative gardée pour les lecteurs d’écran', async () => {
    await monter();
    serveur
      .expectOne((r) => r.url === URL_MINIATURE)
      .flush(new Blob(), { status: 500, statusText: 'Erreur' });
    await stabiliser();

    expect(racine().querySelector('img')).toBeNull();
    expect(racine().querySelector('mat-icon[svgIcon="image"]')).not.toBeNull();
    expect(texte('.carte-verification__photo .cm-visuellement-masque')).toBe(
      'Image de « citrouille »',
    );
  });

  describe('Lot (story 5.3)', () => {
    const caseSelection = () =>
      racine().querySelector<HTMLInputElement>('app-case-selection input[type="checkbox"]')!;
    const classementTexte = () => texte('.carte-verification__classement');

    it('Case de sélection : nommée d’après la paire, première de la carte, émet la bascule et la plage', async () => {
      await monter(LOUP);
      expect(caseSelection().getAttribute('aria-label')).toBe('Sélectionner la paire « loup »');
      const focusables = racine().querySelectorAll('input, button');
      expect(focusables[0]).toBe(caseSelection());

      caseSelection().click();
      caseSelection().dispatchEvent(
        new MouseEvent('click', { bubbles: true, cancelable: true, shiftKey: true }),
      );
      await stabiliser();
      expect(hote().bascules).toEqual([{ plage: false }, { plage: true }]);

      hote().cochee.set(true);
      await stabiliser();
      expect(caseSelection().checked).toBe(true);
      expect(racine().querySelector('.carte-verification--selectionnee')).not.toBeNull();

      hote().figee.set(true);
      await stabiliser();
      caseSelection().click();
      await stabiliser();
      expect(hote().bascules.length).toBe(2);
      expect(caseSelection().getAttribute('aria-disabled')).toBe('true');
    });

    it('Sans mot : « Sélectionner la paire sans mot »', async () => {
      await monter({ ...PAIRE, motPropose: '', motManquant: true, detection: undefined });
      expect(caseSelection().getAttribute('aria-label')).toBe('Sélectionner la paire sans mot');
    });

    it('Ligne de classement : rien quand tout est vide', async () => {
      await monter();
      expect(racine().querySelector('.carte-verification__classement')).toBeNull();
    });

    it('Ligne de classement : Album · Module, Thèmes, Sections, source, licence, préfixes lus', async () => {
      await monter({
        ...PAIRE,
        album: { id: '0190f0a0-0000-7000-8000-0000000a1b01', titre: "C'est moi le plus fort" },
        module: { id: '0190f0a0-0000-7000-8000-0000000a1b02', nom: 'Partie 1' },
        themes: [
          { id: '0190f0a0-0000-7000-8000-0000000a1b03', nom: 'automne' },
          { id: '0190f0a0-0000-7000-8000-0000000a1b04', nom: 'loup' },
        ],
        sections: ['ps', 'gs'],
        source: 'Imagier de la classe',
        licence: 'cc0_domaine_public',
      });
      const liste = racine().querySelector('.carte-verification__classement')!;
      expect(liste.getAttribute('aria-label')).toBe('Classement de « citrouille »');
      expect(texte('.carte-verification__album')).toBe(
        "Album : C'est moi le plus fort · , module : Partie 1",
      );
      expect(texte('.carte-verification__themes')).toBe('Thèmes : automne, loup');
      expect(texte('.carte-verification__sections')).toBe('Section PS Section GS');
      expect(
        racine().querySelectorAll('.carte-verification__sections app-repere-section').length,
      ).toBe(2);
      expect(texte('.carte-verification__source')).toBe('Source : Imagier de la classe');
      expect(texte('.carte-verification__licence')).toBe('Licence : domaine public / CC0');
      expect(classementTexte()).toContain('Partie 1');
    });

    it('Module seul : « Module : … », sans séparateur', async () => {
      await monter({
        ...PAIRE,
        module: { id: '0190f0a0-0000-7000-8000-0000000a1b02', nom: 'Partie 1' },
      });
      expect(texte('.carte-verification__album')).toBe('Module : Partie 1');
    });

    it('Album d’origine requis : carte à problème, libellé et icône ; Album donné ensuite : carte normale', async () => {
      await monter({ ...PAIRE, typeImage: 'image_album', albumRequis: true });
      expect(racine().querySelector('.carte-verification--probleme')).not.toBeNull();
      expect(texte('.carte-verification__album-requis')).toBe(ALBUM_REQUIS);
      const article = racine().querySelector('article')!;
      const decrite = article.getAttribute('aria-describedby')!;
      expect(texte('#' + decrite)).toBe(ALBUM_REQUIS);
      expect(
        racine().querySelector('.carte-verification__album-requis mat-icon[svgIcon="alerte"]'),
      ).not.toBeNull();

      hote().paire.set({
        ...PAIRE,
        typeImage: 'image_album',
        albumRequis: false,
        album: { id: '0190f0a0-0000-7000-8000-0000000a1b01', titre: 'Le loup' },
      });
      await stabiliser();
      expect(racine().querySelector('.carte-verification--probleme')).toBeNull();
      expect(racine().querySelector('.carte-verification__album-requis')).toBeNull();
      expect(racine().querySelector('article')!.hasAttribute('aria-describedby')).toBe(false);
    });
  });

  describe('Validation (story 5.4)', () => {
    const IMAGE = '0190f0a0-0000-7000-8000-0000000d0001';

    it('Paire validée : lecture seule, « Image créée », ni case, ni « Écarter », ni puces, ni Création de Sens', async () => {
      await monter({
        ...LOUP,
        sensAChoisir: false,
        sensChoisi: { sensId: SENS_ANIMAL },
        imageId: IMAGE,
      });

      expect(texte('.carte-verification__creee')).toBe('Image créée');
      expect(
        racine().querySelector('.carte-verification__creee mat-icon[svgIcon="coche"]'),
      ).not.toBeNull();
      expect(racine().querySelector('app-case-selection')).toBeNull();
      expect(bouton('Écarter la paire « loup »')).toBeUndefined();
      expect(puces()).toEqual([]);
      expect(racine().querySelector('app-creation-sens')).toBeNull();
      expect(champ().readOnly).toBe(true);
      expect(texte('.carte-verification__sens')).toBe('Sens : animal (nom)');
      const article = racine().querySelector('article')!;
      expect(texte('#' + article.getAttribute('aria-describedby'))).toBe('Image créée');

      await taper('loups');
      await quitter();
      serveur.expectNone({ method: 'PATCH', url: URL_PAIRE });
    });

    it('Signaux : « Mot existant » et « Déjà illustré dans la préparation » en toutes lettres ; aucun pour une paire liée', async () => {
      await monter({ ...PAIRE, imageId: IMAGE });
      hote().signaux.set({ motExistant: true, preparation: 'non_liee' });
      await stabiliser();
      expect(texte('.carte-verification__mot-existant')).toBe('Mot existant');
      expect(texte('.carte-verification__deja-illustre')).toBe('Déjà illustré dans la préparation');
      expect(texte('#' + racine().querySelector('article')!.getAttribute('aria-describedby'))).toBe(
        'Image créée Mot existant Déjà illustré dans la préparation',
      );

      hote().signaux.set({ motExistant: false, preparation: 'liee' });
      await stabiliser();
      expect(racine().querySelector('.carte-verification__signal')).toBeNull();
    });

    it('Refus de la validation : raison écrite sur la carte, carte à problème décrite par la raison', async () => {
      await monter();
      hote().refus.set('album_requis');
      await stabiliser();
      expect(texte('.carte-verification__refus')).toBe(
        "Album d'origine requis : choisissez l'album de cette image.",
      );
      const article = racine().querySelector('article')!;
      expect(article.classList).toContain('carte-verification--probleme');
      expect(texte('#' + article.getAttribute('aria-describedby'))).toBe(
        "Album d'origine requis : choisissez l'album de cette image.",
      );

      hote().refus.set(null);
      await stabiliser();
      expect(racine().querySelector('.carte-verification__refus')).toBeNull();
      expect(article.classList).not.toContain('carte-verification--probleme');
    });

    it('Mot de plus de 100 caractères une fois normalisé : carte à problème ; l’article retiré ne compte pas', async () => {
      const long = 'x'.repeat(101);
      await monter({ ...PAIRE, motPropose: long, detection: { forme: long, sens: [] } });
      expect(texte('.carte-verification__trop-long')).toBe(MOT_TROP_LONG);
      expect(racine().querySelector('.carte-verification--probleme')).not.toBeNull();

      const cent = 'x'.repeat(100);
      hote().paire.set({
        ...PAIRE,
        motPropose: `le ${cent}`,
        detection: { forme: cent, sens: [] },
      });
      await stabiliser();
      expect(racine().querySelector('.carte-verification__trop-long')).toBeNull();
    });

    it('Lecture seule (validation en cours) : champ, puces, Création de Sens et « Écarter » indisponibles', async () => {
      await monter(LOUP);
      hote().lectureSeule.set(true);
      await stabiliser();

      expect(champ().readOnly).toBe(true);
      await taper('loups');
      await quitter();
      serveur.expectNone({ method: 'PATCH', url: URL_PAIRE });
      expect(puces()[0].getAttribute('aria-disabled')).toBe('true');
      await cliquer(puces()[0]);
      serveur.expectNone({ method: 'PUT', url: URL_SENS });
      expect(bouton('Nouveau sens')!.disabled).toBe(true);
      const ecarter = bouton('Écarter la paire « loup »')!;
      expect(ecarter.getAttribute('aria-disabled')).toBe('true');
      await cliquer(ecarter);
      expect(hote().ecarts).toBe(0);
    });

    it('Occupée : vrai au début d’une requête, faux seulement quand la correction en attente est aussi partie', async () => {
      await monter();
      await taper('potiron');
      await quitter();
      const premiere = serveur.expectOne({ method: 'PATCH', url: URL_PAIRE });
      expect(hote().occupations).toEqual([true]);
      await taper('courge');
      await quitter();
      await repondre(premiere, { ...PAIRE, motPropose: 'potiron' });
      const seconde = serveur.expectOne({ method: 'PATCH', url: URL_PAIRE });
      expect(hote().occupations).toEqual([true, true]);
      await repondre(seconde, { ...PAIRE, motPropose: 'courge' });
      expect(hote().occupations).toEqual([true, true, false]);
    });

    it('Conflit : brouillon clos et paire validée signalés à la page, pas un autre refus', async () => {
      await monter();
      for (const [statut, code] of [
        [400, 'importation.mot_invalide'],
        [409, 'importation.brouillon_clos'],
        [409, 'importation.paire_validee'],
      ] as const) {
        await taper(`mot ${code}`);
        await quitter();
        serveur
          .expectOne({ method: 'PATCH', url: URL_PAIRE })
          .flush({ code }, { status: statut, statusText: 'Refus' });
        await stabiliser();
      }
      expect(hote().conflits).toEqual(['importation.brouillon_clos', 'importation.paire_validee']);
      expect(texte('.carte-verification__erreur')).toBe(
        MESSAGES_PAR_CODE['importation.paire_validee'],
      );
    });

    it('Erreur de carte effacée quand la carte passe en lecture seule ou est validée : plus de « Réessayer »', async () => {
      await monter();
      await taper('potiron');
      await quitter();
      serveur
        .expectOne({ method: 'PATCH', url: URL_PAIRE })
        .flush(null, { status: 500, statusText: 'Erreur' });
      await stabiliser();
      expect(bouton('Réessayer pour la paire « citrouille »')).toBeDefined();

      hote().lectureSeule.set(true);
      await stabiliser();
      expect(racine().querySelector('.carte-verification__erreur')).toBeNull();
      hote().lectureSeule.set(false);
      await stabiliser();
      expect(racine().querySelector('.carte-verification__erreur')).toBeNull();

      await taper('courge');
      await quitter();
      serveur
        .expectOne({ method: 'PATCH', url: URL_PAIRE })
        .flush(null, { status: 500, statusText: 'Erreur' });
      await stabiliser();
      hote().paire.set({ ...PAIRE, imageId: IMAGE });
      await stabiliser();
      expect(racine().querySelector('.carte-verification__erreur')).toBeNull();
    });
  });
});
