import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MATERIAL_ANIMATIONS } from '@angular/material/core';
import { provideRouter, Router, withComponentInputBinding } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { ImportBrouillonDto } from '../api/models/import-brouillon-dto';
import { ImportFichierDto } from '../api/models/import-fichier-dto';
import { ImportPaireDto } from '../api/models/import-paire-dto';
import { BandeauAnnuler } from '../commun/bandeau-annuler/bandeau-annuler';
import { MESSAGES_PAR_CODE } from '../commun/erreurs/message-erreur';
import { provideIcones } from '../commun/icones';
import { Importation, problemes } from './importation';

const BROUILLON = '0190f0a0-0000-7000-8000-0000000b0001';
const URL_CREATION = '/api/imports';
const URL_DEPOT = `/api/imports/${BROUILLON}/fichiers`;
const URL_LECTURE = `/api/imports/${BROUILLON}`;
const MO = 1024 * 1024;

@Component({ template: '<p>Ailleurs</p>' })
class Ailleurs {}

let numeroPaire = 0;

/** Fichier extrait avec les Mots proposés donnés (une paire chacun, dans l'ordre). */
function extrait(nom: string, mots: string[], ordre = 1, imagesIgnorees = 0): ImportFichierDto {
  return {
    id: `0190f0a0-0000-7000-8000-0000000f${String(ordre).padStart(4, '0')}`,
    nom,
    ordre,
    statut: 'extrait',
    imagesIgnorees,
    paires: mots.map((motPropose, index) => ({
      id: `0190f0a0-0000-7000-8000-${String(++numeroPaire).padStart(12, '0')}`,
      motPropose,
      ordre: index + 1,
      largeur: 200,
      hauteur: 150,
      ecartee: false,
      typeImage: 'inconnu',
      motManquant: false,
      sensAChoisir: false,
      themes: [],
      sections: [],
      albumRequis: false,
    })),
  };
}

function enProbleme(
  nom: string,
  codeProbleme: ImportFichierDto['codeProbleme'],
  ordre = 1,
): ImportFichierDto {
  return {
    id: `0190f0a0-0000-7000-8000-0000000e${String(ordre).padStart(4, '0')}`,
    nom,
    ordre,
    statut: 'probleme',
    codeProbleme,
    imagesIgnorees: 0,
    paires: [],
  };
}

function fichier(nom: string, taille = 4): File {
  const choisi = new File([new Uint8Array(4)], nom);
  if (taille !== 4) {
    Object.defineProperty(choisi, 'size', { value: taille });
  }
  return choisi;
}

describe('Page d’Import', () => {
  let serveur: HttpTestingController;
  let harnais: RouterTestingHarness;
  const original = { creer: URL.createObjectURL, revoquer: URL.revokeObjectURL };

  const tour = () => new Promise((fin) => setTimeout(fin));
  async function stabiliser() {
    await tour();
    await harnais.fixture.whenStable();
    await tour();
  }

  beforeEach(() => {
    URL.createObjectURL = vi.fn(() => 'blob:http://localhost/miniature');
    URL.revokeObjectURL = vi.fn();
    TestBed.configureTestingModule({
      providers: [
        provideRouter(
          [
            { path: 'importation', component: Importation },
            { path: 'ailleurs', component: Ailleurs },
          ],
          withComponentInputBinding(),
        ),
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
      .match((requete) => requete.url.endsWith('/fichier'))
      .forEach((requete) => requete.flush(new Blob()));
    serveur.verify();
    URL.createObjectURL = original.creer;
    URL.revokeObjectURL = original.revoquer;
  });

  async function ouvrir(url = '/importation') {
    harnais = await RouterTestingHarness.create();
    await harnais.navigateByUrl(url);
    await stabiliser();
  }

  const racine = () => harnais.fixture.nativeElement as HTMLElement;
  const texte = (element: Element | null | undefined) =>
    element?.textContent?.replace(/\s+/g, ' ').trim();
  const zone = () => racine().querySelector<HTMLElement>('.depot');
  const bouton = (libelle: string) =>
    [...racine().querySelectorAll<HTMLButtonElement>('button')].find(
      (element) => texte(element) === libelle || element.getAttribute('aria-label') === libelle,
    );
  const lignes = () =>
    [...racine().querySelectorAll('.ligne-fichier')].map((ligne) => ({
      nom: texte(ligne.querySelector('.ligne-fichier__nom')),
      etat: texte(ligne.querySelector('.ligne-fichier__etat')),
    }));
  const compteur = () => racine().querySelector('.fichiers__compteur');
  const cartesProbleme = () =>
    [...racine().querySelectorAll('.probleme')].map((carte) => texte(carte));
  const cartes = () =>
    [...racine().querySelectorAll('app-carte-verification')].map((carte) => ({
      mot: carte.querySelector<HTMLInputElement>('input.carte-verification__mot')?.value,
      fichier: texte(carte.querySelector('.carte-verification__fichier')),
    }));
  const bandeau = () => racine().querySelector('app-bandeau-erreur');
  const annonce = () => texte(racine().querySelector('.importation__annonce')) ?? '';

  async function deposer(...fichiers: File[]) {
    const depot = new Event('drop', { bubbles: true, cancelable: true });
    Object.defineProperty(depot, 'dataTransfer', { value: { files: fichiers } });
    zone()!.dispatchEvent(depot);
    await stabiliser();
    return depot;
  }

  async function choisir(...fichiers: File[]) {
    const selecteur = racine().querySelector<HTMLInputElement>('input[type="file"]')!;
    Object.defineProperty(selecteur, 'files', { value: fichiers, configurable: true });
    selecteur.dispatchEvent(new Event('change'));
    await stabiliser();
  }

  async function creer() {
    const creation = serveur.expectOne({ method: 'POST', url: URL_CREATION });
    creation.flush({ id: BROUILLON, etat: 'en_cours', fichiers: [] } satisfies ImportBrouillonDto, {
      status: 201,
      statusText: 'Created',
    });
    await stabiliser();
  }

  /** Répond au dépôt attendu (un seul en vol) ; renvoie le nom du fichier envoyé. */
  async function repondre(reponse: ImportFichierDto): Promise<string> {
    const depot = serveur.expectOne({ method: 'POST', url: URL_DEPOT });
    const corps = depot.request.body as FormData;
    expect(corps).toBeInstanceOf(FormData);
    const nom = (corps.get('fichier') as File).name;
    depot.flush(reponse, { status: 201, statusText: 'Created' });
    await stabiliser();
    return nom;
  }

  async function echouer(statut: number, code?: string): Promise<string> {
    const depot = serveur.expectOne({ method: 'POST', url: URL_DEPOT });
    const nom = ((depot.request.body as FormData).get('fichier') as File).name;
    depot.flush(code ? { code } : null, { status: statut, statusText: 'Erreur' });
    await stabiliser();
    return nom;
  }

  it('Ouverture : titre focalisé, Zone de dépôt nommée avec « Choisir des fichiers », aucun appel', async () => {
    await ouvrir();

    const titre = racine().querySelector('h1')!;
    expect(texte(titre)).toBe('Importer des fichiers');
    expect(document.activeElement).toBe(titre);
    const titreZone = racine().querySelector(`#${zone()!.getAttribute('aria-labelledby')}`);
    expect(texte(titreZone)).toBe('Déposer des fichiers .docx ou .pptx');
    expect(bouton('Choisir des fichiers')).toBeDefined();
    const selecteur = racine().querySelector<HTMLInputElement>('input[type="file"]')!;
    expect(selecteur.multiple).toBe(true);
    expect(selecteur.accept).toBe('.docx,.pptx,.doc,.ppt');
    serveur.expectNone(() => true);
  });

  it('Dépôt multiple : un brouillon, deux envois l’un après l’autre, adresse ?brouillon=, puis la vérification', async () => {
    await ouvrir();
    const depot = await deposer(fichier('Imagier automne.docx'), fichier('Loup.pptx'));
    expect(depot.defaultPrevented).toBe(true);
    expect(zone()).toBeNull();

    await creer();
    expect(TestBed.inject(Router).url).toBe(`/importation?brouillon=${BROUILLON}`);
    // Un seul envoi en vol (`expectOne`) : le second fichier attend la réponse du premier.
    expect(await repondre(extrait('Imagier automne.docx', ['citrouille', 'feuille']))).toBe(
      'Imagier automne.docx',
    );
    expect(await repondre(extrait('Loup.pptx', ['loup'], 2))).toBe('Loup.pptx');
    serveur.expectNone({ method: 'POST', url: URL_CREATION });

    expect(texte(racine().querySelector('.verification__titre'))).toBe('Vérification');
    expect(cartes()).toEqual([
      { mot: 'citrouille', fichier: "Fichier d'origine : Imagier automne.docx" },
      { mot: 'feuille', fichier: "Fichier d'origine : Imagier automne.docx" },
      { mot: 'loup', fichier: "Fichier d'origine : Loup.pptx" },
    ]);
    expect(cartesProbleme()).toEqual([]);
    expect(zone()).toBeNull();
    // Miniature de chaque paire par le client généré.
    const miniatures = serveur.match((requete) => requete.url.endsWith('/fichier'));
    expect(miniatures).toHaveLength(3);
    expect(miniatures[0].request.params.get('taille')).toBe('miniature');
  });

  it('Choisir des fichiers : même parcours que le glisser-déposer', async () => {
    await ouvrir();
    await choisir(fichier('Imagier automne.docx'), fichier('Loup.pptx'));

    await creer();
    await repondre(extrait('Imagier automne.docx', ['citrouille']));
    await repondre(extrait('Loup.pptx', ['loup'], 2));

    expect(cartes().map((carte) => carte.mot)).toEqual(['citrouille', 'loup']);
  });

  it('Progression : lignes « 4 paires » et « Extraction… », « 1 fichier sur 2 » annoncé', async () => {
    await ouvrir();
    await deposer(fichier('Imagier automne.docx'), fichier('Loup.pptx'));
    await creer();
    expect(lignes()).toEqual([
      { nom: 'Imagier automne.docx', etat: 'Extraction…' },
      { nom: 'Loup.pptx', etat: 'En attente' },
    ]);
    expect(texte(compteur())).toBe('0 fichier sur 2');

    await repondre(extrait('Imagier automne.docx', ['a', 'b', 'c', 'd']));

    expect(lignes()).toEqual([
      { nom: 'Imagier automne.docx', etat: '4 paires' },
      { nom: 'Loup.pptx', etat: 'Extraction…' },
    ]);
    expect(texte(compteur())).toBe('1 fichier sur 2');
    expect(annonce()).toBe('« Imagier automne.docx » : 4 paires. 1 fichier sur 2.');
    expect(racine().querySelectorAll('mat-progress-bar')).toHaveLength(1);
    expect(racine().querySelector('mat-progress-bar')?.getAttribute('aria-label')).toBe(
      'Extraction de « Loup.pptx »',
    );
    expect(racine().querySelector('.verification')).toBeNull();

    await repondre(extrait('Loup.pptx', ['loup'], 2));
    expect(texte(compteur())).toBe('2 fichiers sur 2');
    expect(annonce()).toBe(
      '« Loup.pptx » : 1 paire. 2 fichiers sur 2. Vérification : 5 paires à vérifier.',
    );
  });

  it('Annonces : région polie présente et vide dès l’arrivée ; problème, échec et refus annoncés', async () => {
    await ouvrir();
    const region = racine().querySelector('.importation__annonce')!;
    expect(region.getAttribute('aria-live')).toBe('polite');
    expect(annonce()).toBe('');

    await deposer(fichier('lourd.pptx', 21 * MO));
    expect(annonce()).toBe('« lourd.pptx » dépasse 20 Mo.');

    await deposer(fichier('vieux.doc'), fichier('b.docx'));
    await creer();
    await repondre(enProbleme('vieux.doc', 'importation.format_ancien'));
    expect(annonce()).toBe('« vieux.doc » : Problème. 1 fichier sur 2.');
    await echouer(500);
    expect(annonce()).toBe(
      "« b.docx » : Échec de l'envoi. 2 fichiers sur 2. Vérification : aucune paire à vérifier.",
    );
  });

  it('Format ancien : les deux autres sont extraits, carte « Ancien format… »', async () => {
    await ouvrir();
    await deposer(fichier('a.docx'), fichier('vieux.doc'), fichier('b.pptx'));
    await creer();
    await repondre(extrait('a.docx', ['chat']));
    await repondre(enProbleme('vieux.doc', 'importation.format_ancien', 2));
    await repondre(extrait('b.pptx', ['chien'], 3));

    expect(lignes()[1]).toEqual({ nom: 'vieux.doc', etat: 'Problème' });
    expect(cartesProbleme()).toEqual([
      'vieux.doc : Ancien format Word ou PowerPoint : enregistrez « vieux.doc » en .docx ou .pptx, puis déposez-le à nouveau.',
    ]);
    expect(cartes().map((carte) => carte.mot)).toEqual(['chat', 'chien']);
  });

  it('Illisible : carte « « x.docx » n’a pas pu être lu. », les autres continuent', async () => {
    await ouvrir();
    await deposer(fichier('x.docx'), fichier('y.docx'));
    await creer();
    await repondre(enProbleme('x.docx', 'importation.fichier_illisible'));
    await repondre(extrait('y.docx', ['pomme'], 2));

    expect(cartesProbleme()).toEqual([
      "x.docx : « x.docx » n'a pas pu être lu : déposez un fichier .docx ou .pptx.",
    ]);
    expect(cartes().map((carte) => carte.mot)).toEqual(['pomme']);
  });

  it('Images ignorées : carte du fichier « 3 images non reprises… »', async () => {
    await ouvrir();
    await deposer(fichier('x.docx'));
    await creer();
    await repondre(extrait('x.docx', ['pomme'], 1, 3));

    expect(cartesProbleme()).toEqual([
      'x.docx : 3 images non reprises : format non pris en charge.',
    ]);
    expect(problemes.imagesIgnorees(1)).toBe('1 image non reprise : format non pris en charge.');
    expect(cartes()).toHaveLength(1);
  });

  it('Fichier sans paire : carte « Aucune image trouvée dans « x.pptx ». »', async () => {
    await ouvrir();
    await deposer(fichier('x.pptx'));
    await creer();
    await repondre(extrait('x.pptx', []));

    expect(lignes()).toEqual([{ nom: 'x.pptx', etat: 'Aucune paire' }]);
    expect(cartesProbleme()).toEqual(['x.pptx : Aucune image trouvée dans « x.pptx ».']);
    expect(texte(racine().querySelector('.verification__vide'))).toBe(
      'Aucune paire image + mot extraite.',
    );
  });

  it('Trop lourd : un fichier de 21 Mo n’est pas envoyé, carte « « x » dépasse 20 Mo. »', async () => {
    await ouvrir();
    await deposer(fichier('lourd.pptx', 21 * MO), fichier('leger.docx'));
    await creer();
    expect(await repondre(extrait('leger.docx', ['lune']))).toBe('leger.docx');

    expect(lignes()[0]).toEqual({ nom: 'lourd.pptx', etat: 'Non envoyé' });
    expect(cartesProbleme()).toEqual(['lourd.pptx : « lourd.pptx » dépasse 20 Mo.']);
  });

  it('Trop lourd seul : rien n’est créé, la carte s’affiche et la Zone de dépôt reste', async () => {
    await ouvrir();
    await deposer(fichier('lourd.pptx', 21 * MO));

    serveur.expectNone({ method: 'POST', url: URL_CREATION });
    expect(cartesProbleme()).toEqual(['« lourd.pptx » dépasse 20 Mo.']);
    expect(zone()).not.toBeNull();
  });

  it('Plafond : 90 Mo acceptés, le fichier de 15 Mo qui suit n’est pas envoyé', async () => {
    await ouvrir();
    await deposer(
      fichier('a.pptx', 18 * MO),
      fichier('b.pptx', 18 * MO),
      fichier('c.pptx', 18 * MO),
      fichier('d.pptx', 18 * MO),
      fichier('e.pptx', 18 * MO),
      fichier('f.pptx', 15 * MO),
    );
    await creer();
    for (const [index, nom] of ['a.pptx', 'b.pptx', 'c.pptx', 'd.pptx', 'e.pptx'].entries()) {
      expect(await repondre(extrait(nom, [nom], index + 1))).toBe(nom);
    }

    expect(cartesProbleme()).toEqual([
      'f.pptx : « f.pptx » ferait dépasser 100 Mo pour cet import.',
    ]);
    expect(texte(compteur())).toBe('6 fichiers sur 6');
  });

  it('Mot vide : champ vide, « Aucun mot proposé » en texte d’aide', async () => {
    await ouvrir();
    await deposer(fichier('x.docx'));
    await creer();
    await repondre(extrait('x.docx', ['']));

    const mot = racine().querySelector<HTMLInputElement>('input.carte-verification__mot')!;
    expect(mot.value).toBe('');
    expect(mot.placeholder).toBe('Aucun mot proposé');
  });

  it('Rechargement : lireImport, vérification directe, cartes de problème comprises', async () => {
    await ouvrir(`/importation?brouillon=${BROUILLON}`);
    expect(racine().querySelector('app-squelette')).not.toBeNull();
    serveur.expectOne({ method: 'GET', url: URL_LECTURE }).flush({
      id: BROUILLON,
      etat: 'en_cours',
      fichiers: [
        extrait('Loup.pptx', ['loup'], 2),
        enProbleme('vieux.ppt', 'importation.format_ancien', 3),
        extrait('Imagier automne.docx', ['citrouille', 'feuille'], 1),
      ],
    } satisfies ImportBrouillonDto);
    await stabiliser();

    expect(racine().querySelector('app-squelette')).toBeNull();
    expect(zone()).toBeNull();
    expect(cartes().map((carte) => carte.mot)).toEqual(['citrouille', 'feuille', 'loup']);
    expect(cartesProbleme()).toEqual([
      'vieux.ppt : Ancien format Word ou PowerPoint : enregistrez « vieux.ppt » en .docx ou .pptx, puis déposez-le à nouveau.',
    ]);
    expect(texte(compteur())).toBe('3 fichiers sur 3');
  });

  it('Brouillon introuvable : Bandeau traduit sans « Réessayer », « Nouvel import » rouvre la Zone de dépôt', async () => {
    await ouvrir(`/importation?brouillon=${BROUILLON}`);
    serveur
      .expectOne({ method: 'GET', url: URL_LECTURE })
      .flush({ code: 'ressource.introuvable' }, { status: 404, statusText: 'Not Found' });
    await stabiliser();

    expect(texte(bandeau()?.querySelector('[role="alert"]'))).toBe(
      MESSAGES_PAR_CODE['ressource.introuvable'],
    );
    expect(bouton('Réessayer')).toBeUndefined();
    const lien = [...racine().querySelectorAll<HTMLAnchorElement>('a')].find(
      (element) => texte(element) === 'Nouvel import',
    )!;
    expect(lien.getAttribute('href')).toBe('/importation');

    lien.click();
    await stabiliser();
    expect(TestBed.inject(Router).url).toBe('/importation');
    expect(bandeau()).toBeNull();
    expect(zone()).not.toBeNull();
  });

  it('Échec puis Réessayer : la ligne passe en échec, les suivants continuent, un seul renvoi, ordre du rechargement', async () => {
    await ouvrir();
    await deposer(fichier('a.docx'), fichier('b.docx'), fichier('c.docx'));
    await creer();
    await repondre(extrait('a.docx', ['un']));
    expect(await echouer(500)).toBe('b.docx');

    expect(lignes()[1]).toEqual({ nom: 'b.docx', etat: "Échec de l'envoi" });
    expect(
      texte(racine().querySelectorAll('.ligne-fichier')[1].querySelector('.ligne-fichier__erreur')),
    ).toBe(MESSAGES_PAR_CODE['erreur.interne']);
    // Le troisième part quand même.
    expect(await repondre(extrait('c.docx', ['trois'], 2))).toBe('c.docx');
    expect(cartes().map((carte) => carte.mot)).toEqual(['un', 'trois']);

    const reessayer = bouton("Réessayer l'envoi de « b.docx »")!;
    reessayer.click();
    reessayer.click();
    await stabiliser();
    expect(await repondre(extrait('b.docx', ['deux'], 3))).toBe('b.docx');
    serveur.expectNone({ method: 'POST', url: URL_DEPOT });

    expect(lignes()[1]).toEqual({ nom: 'b.docx', etat: '1 paire' });
    // Le back donne au fichier relancé le rang 3 : il passe après « c.docx », comme au rechargement.
    const ordreAffiche = cartes().map((carte) => carte.mot);
    expect(ordreAffiche).toEqual(['un', 'trois', 'deux']);

    await harnais.navigateByUrl('/ailleurs');
    await harnais.navigateByUrl(`/importation?brouillon=${BROUILLON}`);
    await stabiliser();
    serveur.expectOne({ method: 'GET', url: URL_LECTURE }).flush({
      id: BROUILLON,
      etat: 'en_cours',
      fichiers: [
        extrait('a.docx', ['un'], 1),
        extrait('c.docx', ['trois'], 2),
        extrait('b.docx', ['deux'], 3),
      ],
    } satisfies ImportBrouillonDto);
    await stabiliser();
    expect(cartes().map((carte) => carte.mot)).toEqual(ordreAffiche);
  });

  it('Brouillon clos (409) : message traduit, pas de « Réessayer » sur la ligne', async () => {
    await ouvrir();
    await deposer(fichier('a.docx'));
    await creer();
    await echouer(409, 'importation.brouillon_clos');

    expect(texte(racine().querySelector('.ligne-fichier__erreur'))).toBe(
      MESSAGES_PAR_CODE['importation.brouillon_clos'],
    );
    expect(bouton("Réessayer l'envoi de « a.docx »")).toBeUndefined();
  });

  it('Échec de création : Bandeau avec « Réessayer », qui relance la création puis les envois', async () => {
    await ouvrir();
    await deposer(fichier('a.docx'));
    serveur
      .expectOne({ method: 'POST', url: URL_CREATION })
      .flush(null, { status: 500, statusText: 'Erreur' });
    await stabiliser();
    expect(texte(bandeau()?.querySelector('[role="alert"]'))).toBe(
      MESSAGES_PAR_CODE['erreur.interne'],
    );
    expect(lignes()).toEqual([{ nom: 'a.docx', etat: 'En attente' }]);

    bouton('Réessayer')!.click();
    bouton('Réessayer')?.click();
    await stabiliser();
    await creer();
    expect(bandeau()).toBeNull();
    await repondre(extrait('a.docx', ['soleil']));
    expect(cartes().map((carte) => carte.mot)).toEqual(['soleil']);
  });

  it('Échec de création puis Bandeau fermé : les fichiers en attente sont oubliés, la Zone de dépôt revient', async () => {
    await ouvrir();
    await deposer(fichier('a.docx'));
    serveur
      .expectOne({ method: 'POST', url: URL_CREATION })
      .flush(null, { status: 500, statusText: 'Erreur' });
    await stabiliser();

    bouton('Fermer')!.click();
    await stabiliser();

    expect(bandeau()).toBeNull();
    expect(lignes()).toEqual([]);
    expect(zone()).not.toBeNull();
    await deposer(fichier('b.docx'));
    await creer();
    expect(await repondre(extrait('b.docx', ['lune']))).toBe('b.docx');
  });

  it('?brouillon= sans valeur : traité comme absent, Zone de dépôt sans lecture', async () => {
    await ouvrir('/importation?brouillon=');

    serveur.expectNone(() => true);
    expect(zone()).not.toBeNull();
    expect(bandeau()).toBeNull();
  });

  it('Relecture en échec passager : « Réessayer » relit le brouillon, puis la vérification', async () => {
    await ouvrir(`/importation?brouillon=${BROUILLON}`);
    serveur
      .expectOne({ method: 'GET', url: URL_LECTURE })
      .flush(null, { status: 500, statusText: 'Erreur' });
    await stabiliser();
    expect(texte(bandeau()?.querySelector('[role="alert"]'))).toBe(
      MESSAGES_PAR_CODE['erreur.interne'],
    );

    bouton('Réessayer')!.click();
    await stabiliser();
    serveur.expectOne({ method: 'GET', url: URL_LECTURE }).flush({
      id: BROUILLON,
      etat: 'en_cours',
      fichiers: [extrait('a.docx', ['un'], 1, 2)],
    } satisfies ImportBrouillonDto);
    await stabiliser();

    expect(bandeau()).toBeNull();
    expect(cartes().map((carte) => carte.mot)).toEqual(['un']);
    expect(cartesProbleme()).toEqual([
      'a.docx : 2 images non reprises : format non pris en charge.',
    ]);
    expect(annonce()).toBe('Vérification : 1 paire à vérifier.');
  });

  it('Brouillon vide relu : Zone de dépôt, puis dépôt dans ce brouillon sans en créer un autre', async () => {
    await ouvrir(`/importation?brouillon=${BROUILLON}`);
    serveur
      .expectOne({ method: 'GET', url: URL_LECTURE })
      .flush({ id: BROUILLON, etat: 'en_cours', fichiers: [] } satisfies ImportBrouillonDto);
    await stabiliser();
    expect(zone()).not.toBeNull();

    await deposer(fichier('a.docx'));
    serveur.expectNone({ method: 'POST', url: URL_CREATION });
    expect(await repondre(extrait('a.docx', ['un']))).toBe('a.docx');
    expect(cartes().map((carte) => carte.mot)).toEqual(['un']);
  });

  it('Page quittée pendant l’envoi : les fichiers restants ne partent pas, aucune erreur ensuite', async () => {
    await ouvrir();
    await deposer(fichier('a.docx'), fichier('b.docx'), fichier('c.docx'));
    await creer();
    await repondre(extrait('a.docx', ['un']));
    const enVol = serveur.expectOne({ method: 'POST', url: URL_DEPOT });

    await harnais.navigateByUrl('/ailleurs');
    await stabiliser();
    enVol.flush(null, { status: 500, statusText: 'Erreur' });
    await stabiliser();

    serveur.expectNone({ method: 'POST', url: URL_DEPOT });
    expect(texte(harnais.routeNativeElement)).toBe('Ailleurs');
  });

  it('Geste concurrent : la Zone de dépôt disparaît dès le premier dépôt', async () => {
    await ouvrir();
    await deposer(fichier('a.docx'));

    expect(zone()).toBeNull();
    expect(racine().querySelector('input[type="file"]')).toBeNull();
    expect(document.activeElement).toBe(racine().querySelector('h1'));
    await creer();
    await repondre(extrait('a.docx', ['un']));
    expect(zone()).toBeNull();
  });

  it('Zone de dépôt : survol signalé par le texte, maintenu sur ses éléments', async () => {
    await ouvrir();
    const etat = () => texte(racine().querySelector('.depot__etat'));
    expect(etat()).toBe('Glissez-les ici, ou :');
    zone()!.dispatchEvent(new Event('dragover', { bubbles: true, cancelable: true }));
    await stabiliser();
    expect(zone()!.classList).toContain('depot--survol');
    expect(etat()).toBe('Relâchez pour déposer les fichiers');

    const versEnfant = new Event('dragleave', { bubbles: true });
    Object.defineProperty(versEnfant, 'relatedTarget', { value: zone()!.querySelector('h2') });
    zone()!.dispatchEvent(versEnfant);
    await stabiliser();
    expect(zone()!.classList).toContain('depot--survol');

    const dehors = new Event('dragleave', { bubbles: true });
    Object.defineProperty(dehors, 'relatedTarget', { value: document.body });
    zone()!.dispatchEvent(dehors);
    await stabiliser();
    expect(zone()!.classList).not.toContain('depot--survol');
  });
  describe('Vérification des paires (story 5.2)', () => {
    let afficher: ReturnType<typeof vi.fn<(message: string, annuler: () => unknown) => void>>;
    let paires: ImportPaireDto[];

    beforeEach(() => {
      afficher = vi.fn<(message: string, annuler: () => unknown) => void>();
      vi.spyOn(TestBed.inject(BandeauAnnuler), 'afficher').mockImplementation(afficher);
    });

    const urlPaire = (paire: ImportPaireDto) => `/api/imports/${BROUILLON}/paires/${paire.id}`;
    const urlEcart = (paire: ImportPaireDto) => `${urlPaire(paire)}/ecart`;
    const boutonEcarter = (mot: string) => bouton(`Écarter la paire « ${mot} »`);
    const champ = (mot: string) =>
      [...racine().querySelectorAll<HTMLInputElement>('input.carte-verification__mot')].find(
        (element) => element.value === mot,
      )!;

    /** Brouillon relu avec trois paires « loup », « lune », « four » (et les paires données en plus). */
    async function ouvrirBrouillon(ajout: (fichier: ImportFichierDto) => void = () => undefined) {
      const lu = extrait('Imagier.docx', ['loup', 'lune', 'four']);
      ajout(lu);
      paires = lu.paires;
      await ouvrir(`/importation?brouillon=${BROUILLON}`);
      serveur
        .expectOne({ method: 'GET', url: URL_LECTURE })
        .flush({ id: BROUILLON, etat: 'en_cours', fichiers: [lu] } satisfies ImportBrouillonDto);
      await stabiliser();
    }

    async function ecarter(mot: string) {
      boutonEcarter(mot)!.focus();
      boutonEcarter(mot)!.click();
      await stabiliser();
    }

    async function annuler() {
      afficher.mock.lastCall![1]();
      await stabiliser();
    }

    it('Correction : la paire renvoyée remplace l’ancienne dans la page', async () => {
      await ouvrirBrouillon();
      const lune = champ('lune');
      lune.focus();
      lune.value = 'lunes';
      lune.dispatchEvent(new Event('input'));
      lune.dispatchEvent(new Event('blur'));
      await stabiliser();

      const correction = serveur.expectOne({ method: 'PATCH', url: urlPaire(paires[1]) });
      correction.flush({
        ...paires[1],
        motPropose: 'lunettes',
        detection: { forme: 'lunettes', motId: '0190f0a0-0000-7000-8000-00000000c009', sens: [] },
      } satisfies ImportPaireDto);
      await stabiliser();

      expect(cartes().map((carte) => carte.mot)).toEqual(['loup', 'lunettes', 'four']);
      expect(
        texte(
          racine()
            .querySelectorAll('app-carte-verification')[1]
            .querySelector('.carte-verification__etat'),
        ),
      ).toBe('existe déjà');
    });

    it('Écarter puis Annuler : carte retirée, Bandeau « Paire « loup » écartée. », puis carte revenue à sa place', async () => {
      await ouvrirBrouillon();

      await ecarter('loup');
      const ecart = serveur.expectOne({ method: 'PUT', url: urlEcart(paires[0]) });
      // Sans confirmation, et la carte reste jusqu'à la réponse.
      expect(document.querySelector('mat-dialog-container')).toBeNull();
      expect(cartes().map((carte) => carte.mot)).toEqual(['loup', 'lune', 'four']);
      ecart.flush(null);
      await stabiliser();

      expect(cartes().map((carte) => carte.mot)).toEqual(['lune', 'four']);
      expect(afficher).toHaveBeenCalledTimes(1);
      expect(afficher.mock.lastCall![0]).toBe('Paire « loup » écartée.');
      expect(document.activeElement).toBe(boutonEcarter('lune'));

      // Le focus était sur « Annuler » du Bandeau, qui a disparu.
      boutonEcarter('lune')!.blur();
      await annuler();
      serveur.expectOne({ method: 'DELETE', url: urlEcart(paires[0]) }).flush(null);
      await stabiliser();

      expect(cartes().map((carte) => carte.mot)).toEqual(['loup', 'lune', 'four']);
      expect(document.activeElement).toBe(boutonEcarter('loup'));
      expect(annonce()).toBe('Paire « loup » rétablie.');
    });

    it('Écarter la dernière carte : focus sur la précédente ; toutes écartées : message et titre focalisé', async () => {
      await ouvrirBrouillon();
      await ecarter('four');
      serveur.expectOne({ method: 'PUT', url: urlEcart(paires[2]) }).flush(null);
      await stabiliser();
      expect(document.activeElement).toBe(boutonEcarter('lune'));

      for (const [mot, paire] of [
        ['lune', paires[1]],
        ['loup', paires[0]],
      ] as const) {
        await ecarter(mot);
        serveur.expectOne({ method: 'PUT', url: urlEcart(paire) }).flush(null);
        await stabiliser();
      }
      expect(cartes()).toEqual([]);
      expect(texte(racine().querySelector('.verification__vide'))).toBe(
        'Toutes les paires sont écartées.',
      );
      expect(document.activeElement).toBe(racine().querySelector('h2.verification__titre'));
    });

    it('Rechargement : une paire écartée ne s’affiche pas', async () => {
      await ouvrirBrouillon((lu) => {
        lu.paires[1] = { ...lu.paires[1], ecartee: true };
      });
      expect(cartes().map((carte) => carte.mot)).toEqual(['loup', 'four']);
      expect(annonce()).toBe('Vérification : 2 paires à vérifier.');
    });

    it('Échec du rétablissement : Bandeau d’erreur avec « Réessayer », la carte ne revient qu’après succès', async () => {
      await ouvrirBrouillon();
      await ecarter('loup');
      serveur.expectOne({ method: 'PUT', url: urlEcart(paires[0]) }).flush(null);
      await stabiliser();

      await annuler();
      serveur
        .expectOne({ method: 'DELETE', url: urlEcart(paires[0]) })
        .flush(null, { status: 500, statusText: 'Erreur' });
      await stabiliser();

      expect(texte(bandeau())).toContain(MESSAGES_PAR_CODE['erreur.interne']);
      expect(cartes().map((carte) => carte.mot)).toEqual(['lune', 'four']);
      bouton('Réessayer')!.click();
      await stabiliser();
      serveur.expectOne({ method: 'DELETE', url: urlEcart(paires[0]) }).flush(null);
      await stabiliser();

      expect(bandeau()).toBeNull();
      expect(cartes().map((carte) => carte.mot)).toEqual(['loup', 'lune', 'four']);
    });

    it('Échec de l’écart : la carte reste, Bandeau d’erreur ; un refus n’a pas de « Réessayer »', async () => {
      await ouvrirBrouillon();
      await ecarter('loup');
      serveur
        .expectOne({ method: 'PUT', url: urlEcart(paires[0]) })
        .flush({ code: 'importation.brouillon_clos' }, { status: 409, statusText: 'Conflict' });
      await stabiliser();

      expect(cartes().map((carte) => carte.mot)).toEqual(['loup', 'lune', 'four']);
      expect(texte(bandeau())).toContain(MESSAGES_PAR_CODE['importation.brouillon_clos']);
      expect(bouton('Réessayer')).toBeUndefined();
      expect(afficher).not.toHaveBeenCalled();
    });

    it('Carte changée pendant la requête : « Écarter » pendant une correction, la correction est appliquée, puis l’écart part', async () => {
      await ouvrirBrouillon();
      const loup = champ('loup');
      loup.focus();
      loup.value = 'loups';
      loup.dispatchEvent(new Event('input'));
      loup.dispatchEvent(new Event('blur'));
      await stabiliser();
      const correction = serveur.expectOne({ method: 'PATCH', url: urlPaire(paires[0]) });

      await ecarter('loup');
      serveur.expectNone({ method: 'PUT', url: urlEcart(paires[0]) });
      correction.flush({ ...paires[0], motPropose: 'loups' } satisfies ImportPaireDto);
      await stabiliser();
      serveur.expectOne({ method: 'PUT', url: urlEcart(paires[0]) }).flush(null);
      await stabiliser();

      expect(cartes().map((carte) => carte.mot)).toEqual(['lune', 'four']);
      expect(afficher.mock.lastCall![0]).toBe('Paire « loups » écartée.');
      expect(bandeau()).toBeNull();

      await annuler();
      serveur.expectOne({ method: 'DELETE', url: urlEcart(paires[0]) }).flush(null);
      await stabiliser();
      expect(cartes().map((carte) => carte.mot)).toEqual(['loups', 'lune', 'four']);
    });

    it('Bandeau d’erreur d’une paire : écarter une autre paire ne l’efface pas', async () => {
      await ouvrirBrouillon();
      await ecarter('loup');
      serveur
        .expectOne({ method: 'PUT', url: urlEcart(paires[0]) })
        .flush(null, { status: 500, statusText: 'Erreur' });
      await stabiliser();
      expect(bouton('Réessayer')).toBeDefined();

      await ecarter('four');
      serveur.expectOne({ method: 'PUT', url: urlEcart(paires[2]) }).flush(null);
      await stabiliser();

      expect(texte(bandeau())).toContain(MESSAGES_PAR_CODE['erreur.interne']);
      bouton('Réessayer')!.click();
      await stabiliser();
      serveur.expectOne({ method: 'PUT', url: urlEcart(paires[0]) }).flush(null);
      await stabiliser();
      expect(bandeau()).toBeNull();
      expect(cartes().map((carte) => carte.mot)).toEqual(['lune']);
    });

    it('Focus ailleurs pendant l’écart : il n’est pas déplacé', async () => {
      await ouvrirBrouillon();
      await ecarter('loup');
      const ecart = serveur.expectOne({ method: 'PUT', url: urlEcart(paires[0]) });
      const four = champ('four');
      four.focus();
      ecart.flush(null);
      await stabiliser();

      expect(cartes().map((carte) => carte.mot)).toEqual(['lune', 'four']);
      expect(document.activeElement).toBe(four);
    });

    it('Deux rétablissements de la même paire : la région est vidée puis réécrite à chaque fois', async () => {
      await ouvrirBrouillon();
      const region = racine().querySelector('.importation__annonce')!;
      // Valeurs successives du texte de la région, d'après les anciennes valeurs des mutations.
      const anciennes: string[] = [];
      const observateur = new MutationObserver((mutations) =>
        mutations.forEach((mutation) => anciennes.push((mutation.oldValue ?? '').trim())),
      );
      observateur.observe(region, {
        characterData: true,
        characterDataOldValue: true,
        subtree: true,
      });
      for (let fois = 0; fois < 2; fois++) {
        await ecarter('loup');
        serveur.expectOne({ method: 'PUT', url: urlEcart(paires[0]) }).flush(null);
        await stabiliser();
        await annuler();
        serveur.expectOne({ method: 'DELETE', url: urlEcart(paires[0]) }).flush(null);
        await stabiliser();
        expect(annonce()).toBe('Paire « loup » rétablie.');
      }
      observateur.disconnect();
      // Vidée avant chaque écriture : le même message est passé deux fois par une région vide.
      expect(
        anciennes.filter((valeur, index) => valeur === '' && index > 0).length,
      ).toBeGreaterThanOrEqual(2);
      expect(anciennes).toContain('Paire « loup » rétablie.');
    });

    it('Page quittée pendant la requête : ni état ni message ensuite, aucun Bandeau « Annuler »', async () => {
      await ouvrirBrouillon();
      const lune = champ('lune');
      lune.focus();
      lune.value = 'lunes';
      lune.dispatchEvent(new Event('input'));
      lune.dispatchEvent(new Event('blur'));
      await stabiliser();
      const correction = serveur.expectOne({ method: 'PATCH', url: urlPaire(paires[1]) });
      await ecarter('loup');
      const ecart = serveur.expectOne({ method: 'PUT', url: urlEcart(paires[0]) });

      await harnais.navigateByUrl('/ailleurs');
      await stabiliser();
      correction.flush(null, { status: 500, statusText: 'Erreur' });
      ecart.flush(null);
      await stabiliser();

      expect(texte(harnais.routeNativeElement)).toBe('Ailleurs');
      expect(afficher).not.toHaveBeenCalled();
    });

    it('Geste concurrent : double clic sur « Écarter », une seule requête', async () => {
      await ouvrirBrouillon();
      boutonEcarter('loup')!.click();
      boutonEcarter('loup')!.click();
      await stabiliser();
      serveur.expectOne({ method: 'PUT', url: urlEcart(paires[0]) }).flush(null);
      await stabiliser();
      expect(afficher).toHaveBeenCalledTimes(1);
    });
  });
});
