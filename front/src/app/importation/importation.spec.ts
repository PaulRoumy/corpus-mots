import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { LiveAnnouncer } from '@angular/cdk/a11y';
import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MATERIAL_ANIMATIONS } from '@angular/material/core';
import { provideRouter, Router, withComponentInputBinding } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { ImportBrouillonDto } from '../api/models/import-brouillon-dto';
import { ImportFichierDto } from '../api/models/import-fichier-dto';
import { ImportPaireDto } from '../api/models/import-paire-dto';
import { AlbumDto } from '../api/models/album-dto';
import { ThemeDto } from '../api/models/theme-dto';
import { BandeauAnnuler } from '../commun/bandeau-annuler/bandeau-annuler';
import { bandeauLotInterceptor } from '../commun/bandeau-annuler/bandeau-lot-interceptor';
import { MESSAGES_PAR_CODE } from '../commun/erreurs/message-erreur';
import { provideIcones } from '../commun/icones';
import { DELAI_RECHERCHE_ALBUMS_MS } from '../preparations/recherche-albums';
import { ALBUM_REQUIS } from './carte-verification';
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
      imageId: null,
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
        provideHttpClient(withInterceptors([bandeauLotInterceptor])),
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

  describe('Compléter en lot (story 5.3)', () => {
    type Afficher = (
      message: string,
      annuler: () => unknown,
      appelant?: unknown,
      options?: { lot?: boolean },
    ) => void;
    let afficher: ReturnType<typeof vi.fn<Afficher>>;
    let annonceur: ReturnType<typeof vi.fn<(message: string) => Promise<void>>>;
    let paires: ImportPaireDto[];
    let fichierLu: ImportFichierDto;

    const URL_LOT = `/api/imports/${BROUILLON}/paires`;
    const URL_ECART_LOT = `${URL_LOT}/ecart`;
    const ALBUM: AlbumDto = {
      id: '0190f0a0-0000-7000-8000-0000000a1b01',
      titre: "C'est moi le plus fort",
      auteur: 'Mario Ramos',
      createurId: '0190f0a0-0000-7000-8000-0000000a1b99',
      nombreModules: 1,
    };
    const MODULE = {
      id: '0190f0a0-0000-7000-8000-0000000a1b02',
      albumId: ALBUM.id,
      nom: 'Partie 1',
      ordre: 1,
    };
    const AUTOMNE: ThemeDto = { id: '0190f0a0-0000-7000-8000-0000000a1b03', nom: 'automne' };
    const LOUP: ThemeDto = { id: '0190f0a0-0000-7000-8000-0000000a1b04', nom: 'loup' };
    const MOTS = ['loup', 'lune', 'four', 'pomme', 'chat', 'lapin'];

    beforeEach(() => {
      afficher = vi.fn<Afficher>();
      vi.spyOn(TestBed.inject(BandeauAnnuler), 'afficher').mockImplementation(afficher);
      annonceur = vi.fn<(message: string) => Promise<void>>(() => Promise.resolve());
      vi.spyOn(TestBed.inject(LiveAnnouncer), 'announce').mockImplementation(annonceur as never);
    });

    const attendreFrappe = () =>
      new Promise((fin) => setTimeout(fin, DELAI_RECHERCHE_ALBUMS_MS + 50));
    const motDe = (carte: Element) =>
      carte.querySelector<HTMLInputElement>('input.carte-verification__mot')?.value;
    const carteDe = (mot: string) =>
      [...racine().querySelectorAll<HTMLElement>('app-carte-verification')].find(
        (carte) => motDe(carte) === mot,
      )!;
    const caseDe = (mot: string) =>
      carteDe(mot).querySelector<HTMLInputElement>('app-case-selection input[type="checkbox"]')!;
    const selectionnees = () =>
      [...racine().querySelectorAll('app-carte-verification')]
        .filter((carte) => carte.querySelector('.carte-verification--selectionnee'))
        .map((carte) => motDe(carte));
    const nombreBarre = () => texte(racine().querySelector('.barre-actions-lot__nombre'));
    const panneau = () => racine().querySelector<HTMLElement>('app-panneau-lot');
    const boutonPanneau = (debut: string) =>
      [...(panneau()?.querySelectorAll<HTMLButtonElement>('button') ?? [])].find((element) =>
        texte(element)?.startsWith(debut),
      );
    const erreurPanneau = () => panneau()?.querySelector('.panneau-lot__erreur[role="alert"]');
    const option = (debut: string) =>
      [...document.querySelectorAll<HTMLElement>('.cdk-overlay-pane mat-option')].find((element) =>
        texte(element)?.startsWith(debut),
      )!;
    const classementDe = (mot: string) =>
      texte(carteDe(mot).querySelector('.carte-verification__classement')) ?? '';
    const champMot = (mot: string) =>
      carteDe(mot).querySelector<HTMLInputElement>('input.carte-verification__mot')!;
    const boutonEcarterLot = () =>
      racine().querySelector<HTMLButtonElement>('.verification__ecarter-lot');

    async function ouvrirBrouillon(
      mots = MOTS,
      ajout: (fichier: ImportFichierDto) => void = () => undefined,
    ) {
      const lu = extrait('Imagier.docx', mots);
      ajout(lu);
      paires = lu.paires;
      fichierLu = lu;
      await ouvrir(`/importation?brouillon=${BROUILLON}`);
      serveur
        .expectOne({ method: 'GET', url: URL_LECTURE })
        .flush({ id: BROUILLON, etat: 'en_cours', fichiers: [lu] } satisfies ImportBrouillonDto);
      await stabiliser();
    }

    async function cocher(mot: string, plage = false) {
      caseDe(mot).dispatchEvent(
        new MouseEvent('click', { bubbles: true, cancelable: true, shiftKey: plage }),
      );
      await stabiliser();
    }

    async function cliquer(element: HTMLElement | null | undefined) {
      element!.click();
      await stabiliser();
    }

    async function echap(cible: Element) {
      cible.dispatchEvent(
        new KeyboardEvent('keydown', { key: 'Escape', bubbles: true, cancelable: true }),
      );
      await stabiliser();
    }

    async function corrigerMot(mot: string, valeur: string) {
      const champ = champMot(mot);
      champ.focus();
      champ.value = valeur;
      champ.dispatchEvent(new Event('input'));
      champ.dispatchEvent(new Event('blur'));
      await stabiliser();
    }

    /** Paire `index` renvoyée par le back avec `modification`. */
    const renvoyee = (index: number, modification: Partial<ImportPaireDto>): ImportPaireDto => ({
      ...paires[index],
      ...modification,
    });

    async function choisirDansListe(selecteur: string, libelle: string) {
      panneau()!.querySelector<HTMLElement>(`${selecteur} .mat-mdc-select-trigger`)!.click();
      await stabiliser();
      option(libelle).click();
      await stabiliser();
    }

    async function chercherAlbum(saisie: string, albums: AlbumDto[]) {
      const champ = panneau()!.querySelector<HTMLInputElement>('input.panneau-lot__album')!;
      champ.focus();
      champ.value = saisie;
      champ.dispatchEvent(new Event('input'));
      await attendreFrappe();
      await stabiliser();
      serveur
        .expectOne((r) => r.url === '/api/albums' && r.params.get('recherche') === saisie)
        .flush({ elements: albums, total: albums.length });
      await stabiliser();
    }

    async function choisirAlbum(modules: (typeof MODULE)[]) {
      await chercherAlbum('moi', [ALBUM]);
      option("C'est moi le plus fort").click();
      await stabiliser();
      serveur.expectOne(`/api/albums/${ALBUM.id}/modules`).flush(modules);
      await stabiliser();
    }

    /** Sélectionne les quatre premières paires, ouvre « Album et module », choisit l'Album et le Module. */
    async function choisirAlbumEtModule() {
      await cocher('loup');
      await cocher('pomme', true);
      await cliquer(bouton('Album et module'));
      await choisirAlbum([MODULE]);
      await choisirDansListe('.panneau-lot__module', 'Partie 1');
    }

    async function ouvrirThemes(themes: ThemeDto[] = [AUTOMNE, LOUP]) {
      await cliquer(bouton('Thèmes'));
      serveur.expectOne({ method: 'GET', url: '/api/themes' }).flush(themes);
      await stabiliser();
    }

    async function taperTheme(saisie: string) {
      const champ = panneau()!.querySelector<HTMLInputElement>('input.champ-themes__saisie')!;
      champ.focus();
      champ.value = saisie;
      champ.dispatchEvent(new Event('input'));
      await stabiliser();
    }

    /** Relecture du brouillon après un rétablissement en lot : les paires du fichier, `remplacees` comprises. */
    async function relireApresRetablissement(...remplacees: ImportPaireDto[]) {
      const parId = new Map(remplacees.map((paire) => [paire.id, paire]));
      serveur.expectOne({ method: 'GET', url: URL_LECTURE }).flush({
        id: BROUILLON,
        etat: 'en_cours',
        fichiers: [
          { ...fichierLu, paires: fichierLu.paires.map((paire) => parId.get(paire.id) ?? paire) },
        ],
      } satisfies ImportBrouillonDto);
      await stabiliser();
    }

    const titreVerification = () => racine().querySelector('h2.verification__titre');
    const hotes = () => [...racine().querySelectorAll('app-carte-verification')];

    async function saisirSource(valeur: string) {
      const champ = panneau()!.querySelector<HTMLInputElement>('input.panneau-lot__source')!;
      champ.value = valeur;
      champ.dispatchEvent(new Event('input'));
      await stabiliser();
    }

    async function cocherPuce(section: string) {
      panneau()!
        .querySelector<HTMLElement>(
          `.panneau-lot__section--${section} .mdc-evolution-chip__action--primary`,
        )!
        .click();
      await stabiliser();
    }

    it('Plage : case de la carte 2, Maj+clic sur la carte 5, « 4 paires sélectionnées »', async () => {
      await ouvrirBrouillon();
      expect(racine().querySelector('.barre-actions-lot')).toBeNull();
      expect(caseDe('lune').getAttribute('aria-label')).toBe('Sélectionner la paire « lune »');

      await cocher('lune');
      await cocher('chat', true);

      expect(selectionnees()).toEqual(['lune', 'four', 'pomme', 'chat']);
      expect(nombreBarre()).toBe('4 paires sélectionnées');
      expect(caseDe('four').checked).toBe(true);
      expect(caseDe('loup').checked).toBe(false);
      expect(
        hotes().every((hote) => hote.classList.contains('carte-verification--selection-active')),
      ).toBe(true);
    });

    it('Tout sélectionner, puis Échap : toutes les paires non écartées, puis aucune', async () => {
      await ouvrirBrouillon(MOTS, (lu) => {
        lu.paires[5] = { ...lu.paires[5], ecartee: true };
      });
      await cocher('loup');
      await cliquer(bouton('Tout sélectionner'));
      expect(selectionnees()).toEqual(MOTS.slice(0, 5));
      expect(nombreBarre()).toBe('5 paires sélectionnées');

      await echap(caseDe('loup'));
      expect(selectionnees()).toEqual([]);
      expect(racine().querySelector('.barre-actions-lot')).toBeNull();
      expect(
        hotes().some((hote) => hote.classList.contains('carte-verification--selection-active')),
      ).toBe(false);
    });

    it('Clavier : actions nommées, le panneau reçoit le focus, Échap le replie (focus rendu), puis désélectionne', async () => {
      await ouvrirBrouillon();
      await cocher('loup');
      const noms = [
        ...racine().querySelectorAll<HTMLButtonElement>('.barre-actions-lot button'),
      ].map((element) => texte(element));
      expect(noms).toEqual([
        'Tout sélectionner',
        'Désélectionner',
        'Album et module',
        'Thèmes',
        'Sections',
        "Type d'image",
        'Source',
        'Licence',
        'Écarter',
      ]);

      const source = bouton('Source')!;
      await cliquer(source);
      expect(source.getAttribute('aria-expanded')).toBe('true');
      expect(source.getAttribute('aria-controls')).toBe(panneau()!.id);
      const champ = panneau()!.querySelector<HTMLInputElement>('input.panneau-lot__source')!;
      expect(document.activeElement).toBe(champ);
      expect(texte(boutonPanneau('Retirer la source'))).toBe('Retirer la source de 1 paire');

      // Un autre bouton remplace le panneau : un seul à la fois.
      await cliquer(bouton('Licence'));
      expect(racine().querySelectorAll('app-panneau-lot').length).toBe(1);
      expect(texte(panneau()!.querySelector('h3'))).toBe('Licence');
      await cliquer(bouton('Source'));

      await echap(panneau()!.querySelector('input.panneau-lot__source')!);
      expect(panneau()).toBeNull();
      expect(document.activeElement).toBe(bouton('Source'));
      expect(selectionnees()).toEqual(['loup']);

      await echap(bouton('Source')!);
      expect(selectionnees()).toEqual([]);
      expect(document.activeElement).toBe(titreVerification());
    });

    it('Album et Module appliqués à 4 paires : un PATCH, cartes à jour, annonce, sélection gardée', async () => {
      await ouvrirBrouillon();
      await choisirAlbumEtModule();

      await cliquer(boutonPanneau('Appliquer à 4 paires'));
      const lot = serveur.expectOne({ method: 'PATCH', url: URL_LOT });
      expect(lot.request.body).toEqual({
        albumId: ALBUM.id,
        moduleId: MODULE.id,
        paireIds: paires.slice(0, 4).map((paire) => paire.id),
      });
      lot.flush(
        [0, 1, 2, 3].map((index) =>
          renvoyee(index, {
            album: { id: ALBUM.id, titre: ALBUM.titre },
            module: { id: MODULE.id, nom: MODULE.nom },
          }),
        ),
      );
      await stabiliser();

      expect(classementDe('four')).toBe("Album : C'est moi le plus fort · , module : Partie 1");
      expect(classementDe('chat')).toBe('');
      expect(annonce()).toBe('Album et module appliqués à 4 paires.');
      expect(panneau()).toBeNull();
      expect(selectionnees()).toEqual(['loup', 'lune', 'four', 'pomme']);
      expect(document.activeElement).toBe(bouton('Album et module'));
    });

    it('Album requis : type « image d’album » sans Album, cartes « Album d’origine requis » ; Album appliqué ensuite, cartes normales', async () => {
      await ouvrirBrouillon(['loup', 'lune']);
      await cocher('loup');
      await cocher('lune', true);
      await cliquer(bouton("Type d'image"));
      await choisirDansListe('.panneau-lot__type', "image d'album");
      await cliquer(boutonPanneau('Appliquer'));
      const lot = serveur.expectOne({ method: 'PATCH', url: URL_LOT });
      expect(lot.request.body).toEqual({
        typeImage: 'image_album',
        paireIds: paires.map((paire) => paire.id),
      });
      lot.flush(
        [0, 1].map((index) => renvoyee(index, { typeImage: 'image_album', albumRequis: true })),
      );
      await stabiliser();

      expect(texte(carteDe('loup').querySelector('.carte-verification__album-requis'))).toBe(
        ALBUM_REQUIS,
      );
      expect(carteDe('lune').querySelector('.carte-verification--probleme')).not.toBeNull();
      expect(annonce()).toBe(
        "Type d'image appliqué à 2 paires. 2 paires demandent leur album d'origine.",
      );

      await cliquer(bouton('Album et module'));
      await choisirAlbum([]);
      await cliquer(boutonPanneau('Appliquer'));
      const album = serveur.expectOne({ method: 'PATCH', url: URL_LOT });
      expect(album.request.body).toEqual({
        albumId: ALBUM.id,
        paireIds: paires.map((paire) => paire.id),
      });
      album.flush(
        [0, 1].map((index) =>
          renvoyee(index, {
            typeImage: 'image_album',
            albumRequis: false,
            album: { id: ALBUM.id, titre: ALBUM.titre },
          }),
        ),
      );
      await stabiliser();
      expect(racine().querySelector('.carte-verification--probleme')).toBeNull();
      expect(annonce()).toBe('Album appliqué à 2 paires.');
    });

    it('Thème ajouté puis retiré : themeIds, puis retirerThemeIds ; les autres Thèmes des cartes restent', async () => {
      await ouvrirBrouillon(['loup', 'lune']);
      await cocher('loup');
      await cocher('lune', true);
      await ouvrirThemes();
      expect(document.activeElement).toBe(panneau()!.querySelector('input.champ-themes__saisie'));
      await taperTheme('aut');
      option('automne').click();
      await stabiliser();
      await cliquer(boutonPanneau('Ajouter à 2 paires'));
      const ajout = serveur.expectOne({ method: 'PATCH', url: URL_LOT });
      expect(ajout.request.body).toEqual({
        themeIds: [AUTOMNE.id],
        paireIds: paires.map((paire) => paire.id),
      });
      ajout.flush([renvoyee(0, { themes: [AUTOMNE, LOUP] }), renvoyee(1, { themes: [AUTOMNE] })]);
      await stabiliser();
      expect(annonce()).toBe('Thème ajouté à 2 paires.');
      expect(classementDe('loup')).toBe('Thèmes : automne, loup');

      await ouvrirThemes();
      await taperTheme('lo');
      option('loup').click();
      await stabiliser();
      await cliquer(boutonPanneau('Retirer de 2 paires'));
      const retrait = serveur.expectOne({ method: 'PATCH', url: URL_LOT });
      expect(retrait.request.body).toEqual({
        retirerThemeIds: [LOUP.id],
        paireIds: paires.map((paire) => paire.id),
      });
      retrait.flush([renvoyee(0, { themes: [AUTOMNE] }), renvoyee(1, { themes: [AUTOMNE] })]);
      await stabiliser();
      expect(classementDe('loup')).toBe('Thèmes : automne');
      expect(classementDe('lune')).toBe('Thèmes : automne');
      expect(annonce()).toBe('Thème retiré de 2 paires.');
    });

    it('Thème créé dans le Champ à étiquettes : creerTheme, puis Thème proposé à « Ajouter »', async () => {
      await ouvrirBrouillon(['loup']);
      await cocher('loup');
      await ouvrirThemes();
      await taperTheme('neige');
      option('Créer le thème « neige »').click();
      await stabiliser();
      const NEIGE: ThemeDto = { id: '0190f0a0-0000-7000-8000-0000000a1b05', nom: 'neige' };
      const creation = serveur.expectOne({ method: 'POST', url: '/api/themes' });
      expect(creation.request.body).toEqual({ nom: 'neige' });
      creation.flush(NEIGE);
      await stabiliser();

      await cliquer(boutonPanneau('Ajouter à 1 paire'));
      const ajout = serveur.expectOne({ method: 'PATCH', url: URL_LOT });
      expect(ajout.request.body).toEqual({ themeIds: [NEIGE.id], paireIds: [paires[0].id] });
      ajout.flush([renvoyee(0, { themes: [NEIGE] })]);
      await stabiliser();
      expect(classementDe('loup')).toBe('Thèmes : neige');
    });

    it('Album créé dans le panneau : titre proche signalé, puis creerAlbum, Album choisi sans quitter l’Import', async () => {
      await ouvrirBrouillon(['loup']);
      await cocher('loup');
      await cliquer(bouton('Album et module'));
      await chercherAlbum('Le petit loup', []);
      expect(option('Aucun album trouvé')).toBeDefined();
      option("Créer l'album « Le petit loup »").click();
      await stabiliser();

      const titre = panneau()!.querySelector<HTMLInputElement>('input.panneau-lot__titre-album')!;
      expect(titre.value).toBe('Le petit loup');
      expect(document.activeElement).toBe(titre);
      const PROCHE: AlbumDto = {
        ...ALBUM,
        id: '0190f0a0-0000-7000-8000-0000000a1b06',
        titre: 'Petit loup',
      };
      serveur
        .expectOne(
          (r) =>
            r.url === '/api/albums/titres-proches' && r.params.get('titre') === 'Le petit loup',
        )
        .flush([PROCHE]);
      await stabiliser();
      expect(texte(panneau()!.querySelector('.panneau-lot__proches'))).toContain('Petit loup');
      expect(boutonPanneau('Choisir cet album')).toBeDefined();

      const auteur = panneau()!.querySelector<HTMLInputElement>('input.panneau-lot__auteur-album')!;
      auteur.value = 'Mario Ramos';
      auteur.dispatchEvent(new Event('input'));
      await stabiliser();
      await cliquer(panneau()!.querySelector<HTMLButtonElement>('.panneau-lot__creer-album'));
      const creation = serveur.expectOne({ method: 'POST', url: '/api/albums' });
      expect(creation.request.body).toEqual({ titre: 'Le petit loup', auteur: 'Mario Ramos' });
      const CREE: AlbumDto = {
        ...ALBUM,
        id: '0190f0a0-0000-7000-8000-0000000a1b07',
        titre: 'Le petit loup',
        nombreModules: 0,
      };
      creation.flush(CREE, { status: 201, statusText: 'Created' });
      await stabiliser();
      serveur.expectOne(`/api/albums/${CREE.id}/modules`).flush([]);
      await stabiliser();

      expect(panneau()!.querySelector<HTMLInputElement>('input.panneau-lot__album')!.value).toBe(
        'Le petit loup',
      );
      await cliquer(boutonPanneau('Appliquer à 1 paire'));
      const lot = serveur.expectOne({ method: 'PATCH', url: URL_LOT });
      expect(lot.request.body).toEqual({ albumId: CREE.id, paireIds: [paires[0].id] });
      lot.flush([renvoyee(0, { album: { id: CREE.id, titre: CREE.titre } })]);
      await stabiliser();
      expect(classementDe('loup')).toBe('Album : Le petit loup');
    });

    it('Album au titre proche : « Choisir cet album » le choisit à la place d’une création', async () => {
      await ouvrirBrouillon(['loup']);
      await cocher('loup');
      await cliquer(bouton('Album et module'));
      await chercherAlbum('plus fort', []);
      option("Créer l'album « plus fort »").click();
      await stabiliser();
      serveur.expectOne((r) => r.url === '/api/albums/titres-proches').flush([ALBUM]);
      await stabiliser();
      await cliquer(boutonPanneau('Choisir cet album'));
      serveur.expectOne(`/api/albums/${ALBUM.id}/modules`).flush([MODULE]);
      await stabiliser();
      serveur.expectNone({ method: 'POST', url: '/api/albums' });
      expect(panneau()!.querySelector<HTMLInputElement>('input.panneau-lot__album')!.value).toBe(
        ALBUM.titre,
      );
      expect(boutonPanneau('Appliquer')!.disabled).toBe(false);
    });

    it('Sections, type, source, licence : chacun un PATCH qui ne contient que ce champ', async () => {
      await ouvrirBrouillon(['loup']);
      await cocher('loup');
      const attendus: [() => Promise<void>, string, object, string][] = [
        [
          async () => {
            await cliquer(bouton('Sections'));
            await cocherPuce('ms');
          },
          'Ajouter',
          { sections: ['ms'] },
          'Section ajoutée à 1 paire.',
        ],
        [
          async () => {
            await cliquer(bouton('Sections'));
            await cocherPuce('gs');
          },
          'Retirer',
          { retirerSections: ['gs'] },
          'Section retirée de 1 paire.',
        ],
        [
          async () => {
            await cliquer(bouton("Type d'image"));
            await choisirDansListe('.panneau-lot__type', 'image libre');
          },
          'Appliquer',
          { typeImage: 'image_libre' },
          "Type d'image appliqué à 1 paire.",
        ],
        [
          async () => {
            await cliquer(bouton('Source'));
            await saisirSource('  Imagier de la classe ');
          },
          'Appliquer',
          { source: 'Imagier de la classe' },
          'Source appliquée à 1 paire.',
        ],
        [
          async () => {
            await cliquer(bouton('Source'));
          },
          'Retirer la source',
          { source: '' },
          'Source retirée de 1 paire.',
        ],
        [
          async () => {
            await cliquer(bouton('Licence'));
            await choisirDansListe('.panneau-lot__licence', 'domaine public');
          },
          'Appliquer',
          { licence: 'cc0_domaine_public' },
          'Licence appliquée à 1 paire.',
        ],
      ];
      for (const [preparer, envoi, corps, message] of attendus) {
        await preparer();
        await cliquer(boutonPanneau(envoi));
        const lot = serveur.expectOne({ method: 'PATCH', url: URL_LOT });
        expect(lot.request.body).toEqual({ ...corps, paireIds: [paires[0].id] });
        lot.flush([renvoyee(0, {})]);
        await stabiliser();
        expect(annonce()).toBe(message);
        expect(panneau()).toBeNull();
      }
    });

    it('Retirer l’album et le module : retirerAlbum, retirerModule ; lignes de classement sans Album', async () => {
      await ouvrirBrouillon(['loup'], (lu) => {
        lu.paires[0] = {
          ...lu.paires[0],
          album: { id: ALBUM.id, titre: ALBUM.titre },
          module: { id: MODULE.id, nom: MODULE.nom },
        };
      });
      expect(classementDe('loup')).toBe("Album : C'est moi le plus fort · , module : Partie 1");

      await cocher('loup');
      await cliquer(bouton('Album et module'));
      await cliquer(boutonPanneau("Retirer l'album"));
      const lot = serveur.expectOne({ method: 'PATCH', url: URL_LOT });
      expect(lot.request.body).toEqual({ retirerAlbum: true, paireIds: [paires[0].id] });
      lot.flush([renvoyee(0, { album: null })]);
      await stabiliser();
      expect(classementDe('loup')).toBe('Module : Partie 1');
      expect(annonce()).toBe('Album retiré de 1 paire.');

      await cliquer(bouton('Album et module'));
      await cliquer(boutonPanneau('Retirer le module'));
      const module = serveur.expectOne({ method: 'PATCH', url: URL_LOT });
      expect(module.request.body).toEqual({ retirerModule: true, paireIds: [paires[0].id] });
      module.flush([renvoyee(0, { album: null, module: null })]);
      await stabiliser();
      expect(carteDe('loup').querySelector('.carte-verification__classement')).toBeNull();
      expect(annonce()).toBe('Module retiré de 1 paire.');
    });

    it('Refus (400 album_introuvable, 409 brouillon_clos) : message traduit dans le panneau, sans « Réessayer », aucune carte modifiée', async () => {
      await ouvrirBrouillon();
      await choisirAlbumEtModule();
      for (const [statut, code] of [
        [400, 'importation.album_introuvable'],
        [409, 'importation.brouillon_clos'],
      ] as const) {
        await cliquer(boutonPanneau('Appliquer à 4 paires'));
        serveur
          .expectOne({ method: 'PATCH', url: URL_LOT })
          .flush({ code }, { status: statut, statusText: 'Refus' });
        await stabiliser();

        expect(texte(erreurPanneau())).toBe(MESSAGES_PAR_CODE[code]);
        expect(boutonPanneau('Réessayer')).toBeUndefined();
        expect(classementDe('loup')).toBe('');
        expect(selectionnees()).toEqual(['loup', 'lune', 'four', 'pomme']);
      }
      for (const code of [
        'importation.source_invalide',
        'importation.module_introuvable',
        'importation.theme_introuvable',
      ]) {
        expect(MESSAGES_PAR_CODE[code]).toBeDefined();
      }
    });

    it('Échec puis Réessayer : la même requête une fois ; une valeur ou une sélection changée remplace la tentative', async () => {
      await ouvrirBrouillon(['loup', 'lune']);
      await cocher('loup');
      await cliquer(bouton('Source'));
      await saisirSource('Imagier');
      await cliquer(boutonPanneau('Appliquer'));
      serveur
        .expectOne({ method: 'PATCH', url: URL_LOT })
        .flush(null, { status: 500, statusText: 'Erreur' });
      await stabiliser();
      expect(texte(erreurPanneau())).toContain(MESSAGES_PAR_CODE['erreur.interne']);

      await cliquer(boutonPanneau('Réessayer'));
      const reessai = serveur.expectOne({ method: 'PATCH', url: URL_LOT });
      expect(reessai.request.body).toEqual({ source: 'Imagier', paireIds: [paires[0].id] });
      reessai.flush(null, { status: 500, statusText: 'Erreur' });
      await stabiliser();
      expect(boutonPanneau('Réessayer')).toBeDefined();

      await saisirSource('Imagier 2');
      expect(erreurPanneau()).toBeNull();
      serveur.expectNone({ method: 'PATCH', url: URL_LOT });

      // Nouvel échec, puis la sélection change : la tentative disparaît, le panneau suit la sélection courante.
      await cliquer(boutonPanneau('Appliquer'));
      serveur
        .expectOne({ method: 'PATCH', url: URL_LOT })
        .flush(null, { status: 500, statusText: 'Erreur' });
      await stabiliser();
      expect(boutonPanneau('Réessayer')).toBeDefined();
      await cocher('lune');
      expect(erreurPanneau()).toBeNull();
      expect(boutonPanneau('Réessayer')).toBeUndefined();
      expect(texte(boutonPanneau('Appliquer'))).toBe('Appliquer à 2 paires');
      serveur.expectNone({ method: 'PATCH', url: URL_LOT });
    });

    it('Écarter en lot puis Annuler : un PUT, cartes retirées, Bandeau sans minuterie, puis cartes revenues à leur place', async () => {
      await ouvrirBrouillon();
      await cocher('lune');
      await cocher('pomme', true);
      boutonEcarterLot()!.focus();
      await cliquer(boutonEcarterLot());
      const ecart = serveur.expectOne({ method: 'PUT', url: URL_ECART_LOT });
      expect(document.querySelector('mat-dialog-container')).toBeNull();
      expect(ecart.request.body).toEqual({
        paireIds: [paires[1].id, paires[2].id, paires[3].id],
        ecartee: true,
      });
      ecart.flush(null);
      await stabiliser();

      expect(cartes().map((carte) => carte.mot)).toEqual(['loup', 'chat', 'lapin']);
      expect(selectionnees()).toEqual([]);
      expect(racine().querySelector('.barre-actions-lot')).toBeNull();
      expect(afficher).toHaveBeenCalledTimes(1);
      expect(afficher.mock.lastCall![0]).toBe('3 paires écartées.');
      expect(afficher.mock.lastCall![3]).toEqual({ lot: true });
      expect(annonceur).not.toHaveBeenCalledWith('Aucune paire sélectionnée.', 'polite');
      expect(document.activeElement).toBe(
        carteDe('chat').querySelector('.carte-verification__ecarter'),
      );

      (document.activeElement as HTMLElement).blur();
      afficher.mock.lastCall![1]();
      await stabiliser();
      const retablissement = serveur.expectOne({ method: 'PUT', url: URL_ECART_LOT });
      expect(retablissement.request.body).toEqual({
        paireIds: [paires[1].id, paires[2].id, paires[3].id],
        ecartee: false,
      });
      retablissement.flush(null);
      await stabiliser();
      expect(cartes().map((carte) => carte.mot)).toEqual(MOTS);
      expect(annonce()).toBe('3 paires rétablies.');
      await relireApresRetablissement();
      expect(cartes().map((carte) => carte.mot)).toEqual(MOTS);
    });

    it('Bandeau en lot fermé par un autre geste : une correction de Mot le ferme sans annuler', async () => {
      const fermerLot = vi.spyOn(TestBed.inject(BandeauAnnuler), 'fermerLot');
      await ouvrirBrouillon();
      await cocher('loup');
      await cliquer(boutonEcarterLot());
      serveur.expectOne({ method: 'PUT', url: URL_ECART_LOT }).flush(null);
      await stabiliser();
      fermerLot.mockClear();

      await corrigerMot('lune', 'lunes');
      expect(fermerLot).toHaveBeenCalledTimes(1);
      serveur
        .expectOne({ method: 'PATCH', url: `${URL_LOT}/${paires[1].id}` })
        .flush(renvoyee(1, { motPropose: 'lunes' }));
      await stabiliser();
      serveur.expectNone({ method: 'PUT', url: URL_ECART_LOT });
      expect(cartes().map((carte) => carte.mot)).toEqual([
        'lunes',
        'four',
        'pomme',
        'chat',
        'lapin',
      ]);
    });

    it('Échec du rétablissement en lot : Bandeau d’erreur avec « Réessayer », cartes revenues seulement après succès', async () => {
      await ouvrirBrouillon(['loup', 'lune']);
      await cocher('loup');
      await cocher('lune', true);
      await cliquer(boutonEcarterLot());
      serveur.expectOne({ method: 'PUT', url: URL_ECART_LOT }).flush(null);
      await stabiliser();
      expect(cartes()).toEqual([]);

      afficher.mock.lastCall![1]();
      await stabiliser();
      serveur
        .expectOne({ method: 'PUT', url: URL_ECART_LOT })
        .flush(null, { status: 500, statusText: 'Erreur' });
      await stabiliser();
      expect(texte(bandeau())).toContain(MESSAGES_PAR_CODE['erreur.interne']);
      expect(cartes()).toEqual([]);

      await cliquer(bouton('Réessayer'));
      const reessai = serveur.expectOne({ method: 'PUT', url: URL_ECART_LOT });
      expect(reessai.request.body).toEqual({
        paireIds: [paires[0].id, paires[1].id],
        ecartee: false,
      });
      reessai.flush(null);
      await stabiliser();
      expect(bandeau()).toBeNull();
      expect(cartes().map((carte) => carte.mot)).toEqual(['loup', 'lune']);
      await relireApresRetablissement();
    });

    it('Échec de l’écart en lot : cartes et sélection gardées, Bandeau d’erreur sans « Réessayer » pour un refus', async () => {
      await ouvrirBrouillon(['loup', 'lune']);
      await cocher('loup');
      await cliquer(boutonEcarterLot());
      serveur
        .expectOne({ method: 'PUT', url: URL_ECART_LOT })
        .flush({ code: 'importation.brouillon_clos' }, { status: 409, statusText: 'Conflict' });
      await stabiliser();
      expect(cartes().map((carte) => carte.mot)).toEqual(['loup', 'lune']);
      expect(selectionnees()).toEqual(['loup']);
      expect(texte(bandeau())).toContain(MESSAGES_PAR_CODE['importation.brouillon_clos']);
      expect(bouton('Réessayer')).toBeUndefined();
      expect(afficher).not.toHaveBeenCalled();
    });

    it('Sélection et changement de paires : écartée seule, elle sort de la sélection ; corrigée, elle reste', async () => {
      await ouvrirBrouillon(['loup', 'lune', 'four']);
      await cocher('loup');
      await cocher('lune');
      await cliquer(bouton('Écarter la paire « loup »'));
      serveur.expectOne({ method: 'PUT', url: `${URL_LOT}/${paires[0].id}/ecart` }).flush(null);
      await stabiliser();
      expect(selectionnees()).toEqual(['lune']);
      expect(nombreBarre()).toBe('1 paire sélectionnée');

      await corrigerMot('lune', 'lunes');
      serveur
        .expectOne({ method: 'PATCH', url: `${URL_LOT}/${paires[1].id}` })
        .flush(renvoyee(1, { motPropose: 'lunes' }));
      await stabiliser();
      expect(selectionnees()).toEqual(['lunes']);
    });

    it('Page quittée pendant un PATCH de lot : ni carte ni annonce ne changent après la réponse', async () => {
      await ouvrirBrouillon(['loup']);
      await cocher('loup');
      await cliquer(bouton('Source'));
      await saisirSource('Imagier');
      await cliquer(boutonPanneau('Appliquer'));
      const lot = serveur.expectOne({ method: 'PATCH', url: URL_LOT });
      const page = harnais.routeDebugElement!.componentInstance as unknown as {
        annonce: () => string;
        paires: () => readonly { paire: ImportPaireDto }[];
      };
      const annonceAvant = page.annonce();
      const pairesAvant = page.paires();

      await harnais.navigateByUrl('/ailleurs');
      await stabiliser();
      lot.flush([renvoyee(0, { source: 'Imagier' })]);
      await stabiliser();
      expect(texte(harnais.routeNativeElement)).toBe('Ailleurs');
      expect(page.annonce()).toBe(annonceAvant);
      expect(page.paires()).toBe(pairesAvant);
      expect(afficher).not.toHaveBeenCalled();
    });

    it('Geste concurrent : double clic sur « Appliquer » ou « Écarter », une seule requête ; sélection figée pendant le lot', async () => {
      await ouvrirBrouillon(['loup', 'lune']);
      await cocher('loup');
      await cliquer(bouton('Source'));
      boutonPanneau('Retirer la source')!.click();
      boutonPanneau('Retirer la source')!.click();
      await stabiliser();
      const lot = serveur.expectOne({ method: 'PATCH', url: URL_LOT });
      await cocher('lune');
      expect(selectionnees()).toEqual(['loup']);
      expect(caseDe('lune').getAttribute('aria-disabled')).toBe('true');
      // Pendant le lot, l'écart d'une carte ne part pas.
      const ecarterLoup = bouton('Écarter la paire « loup »')!;
      expect(ecarterLoup.getAttribute('aria-disabled')).toBe('true');
      await cliquer(ecarterLoup);
      serveur.expectNone({ method: 'PUT', url: `${URL_LOT}/${paires[0].id}/ecart` });
      lot.flush([renvoyee(0, {})]);
      await stabiliser();

      boutonEcarterLot()!.click();
      boutonEcarterLot()!.click();
      await stabiliser();
      serveur.expectOne({ method: 'PUT', url: URL_ECART_LOT }).flush(null);
      await stabiliser();
      expect(afficher).toHaveBeenCalledTimes(1);
    });

    it('D’une action à l’autre : panneau neuf, Thèmes chargés, focus dans le panneau, aucune erreur héritée', async () => {
      await ouvrirBrouillon(['loup']);
      await cocher('loup');
      await cliquer(bouton('Source'));
      await saisirSource('Imagier');
      await cliquer(boutonPanneau('Appliquer'));
      serveur
        .expectOne({ method: 'PATCH', url: URL_LOT })
        .flush(null, { status: 500, statusText: 'Erreur' });
      await stabiliser();
      expect(erreurPanneau()).not.toBeNull();

      await cliquer(bouton('Thèmes'));
      serveur.expectOne({ method: 'GET', url: '/api/themes' }).flush([AUTOMNE, LOUP]);
      await stabiliser();
      expect(erreurPanneau()).toBeNull();
      expect(boutonPanneau('Réessayer')).toBeUndefined();
      expect(panneau()!.querySelector('app-champ-themes')).not.toBeNull();
      expect(document.activeElement).toBe(panneau()!.querySelector('input.champ-themes__saisie'));
    });

    it('Panneau ouvert, « Désélectionner », nouvelle case cochée : aucun panneau, aria-expanded à faux partout', async () => {
      await ouvrirBrouillon(['loup', 'lune']);
      await cocher('loup');
      await cliquer(bouton('Licence'));
      expect(panneau()).not.toBeNull();
      await cliquer(bouton('Désélectionner'));
      expect(document.activeElement).toBe(titreVerification());
      await cocher('lune');
      expect(panneau()).toBeNull();
      const actions = [...racine().querySelectorAll<HTMLButtonElement>('.verification__action')];
      expect(actions.length).toBe(6);
      expect(actions.every((action) => action.getAttribute('aria-expanded') === 'false')).toBe(
        true,
      );
    });

    it('Annonce : compte les paires renvoyées par le back', async () => {
      await ouvrirBrouillon(['loup', 'lune']);
      await cocher('loup');
      await cocher('lune', true);
      await cliquer(bouton('Licence'));
      await choisirDansListe('.panneau-lot__licence', 'domaine public');
      await cliquer(boutonPanneau('Appliquer à 2 paires'));
      serveur
        .expectOne({ method: 'PATCH', url: URL_LOT })
        .flush([renvoyee(0, { licence: 'cc0_domaine_public' })]);
      await stabiliser();
      expect(annonce()).toBe('Licence appliquée à 1 paire.');
    });

    it('Source vide : « Retirer la source de N paires », Entrée ne retire rien', async () => {
      await ouvrirBrouillon(['loup']);
      await cocher('loup');
      await cliquer(bouton('Source'));
      const champ = panneau()!.querySelector<HTMLInputElement>('input.panneau-lot__source')!;
      expect(champ.value).toBe('');
      expect(boutonPanneau('Retirer la source de 1 paire')).toBeDefined();
      champ.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', bubbles: true }));
      await stabiliser();
      serveur.expectNone({ method: 'PATCH', url: URL_LOT });

      await saisirSource('  ');
      champ.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', bubbles: true }));
      await stabiliser();
      serveur.expectNone({ method: 'PATCH', url: URL_LOT });

      await saisirSource('Imagier');
      expect(boutonPanneau('Appliquer à 1 paire')).toBeDefined();
      champ.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', bubbles: true }));
      await stabiliser();
      const lot = serveur.expectOne({ method: 'PATCH', url: URL_LOT });
      expect(lot.request.body).toEqual({ source: 'Imagier', paireIds: [paires[0].id] });
      lot.flush([renvoyee(0, { source: 'Imagier' })]);
      await stabiliser();
    });

    it('Album : « Appliquer » attend les Modules ; en échec (500) il redevient actif, Bandeau et « Réessayer » relit', async () => {
      await ouvrirBrouillon(['loup']);
      await cocher('loup');
      await cliquer(bouton('Album et module'));
      await chercherAlbum('moi', [ALBUM]);
      option("C'est moi le plus fort").click();
      await stabiliser();
      const lecture = serveur.expectOne(`/api/albums/${ALBUM.id}/modules`);
      const appliquer = boutonPanneau('Appliquer')!;
      expect(appliquer.getAttribute('aria-disabled')).toBe('true');
      await cliquer(appliquer);
      serveur.expectNone({ method: 'PATCH', url: URL_LOT });

      lecture.flush(null, { status: 500, statusText: 'Erreur' });
      await stabiliser();
      const bandeauModules = panneau()!.querySelector('.panneau-lot__erreur-modules');
      expect(texte(bandeauModules)).toContain(MESSAGES_PAR_CODE['erreur.interne']);
      expect(boutonPanneau('Appliquer')!.getAttribute('aria-disabled')).not.toBe('true');

      await cliquer(
        [...bandeauModules!.querySelectorAll<HTMLButtonElement>('button')].find(
          (element) => texte(element) === 'Réessayer',
        ),
      );
      serveur.expectOne(`/api/albums/${ALBUM.id}/modules`).flush([MODULE]);
      await stabiliser();
      expect(panneau()!.querySelector('.panneau-lot__erreur-modules')).toBeNull();
      expect(panneau()!.querySelector('.panneau-lot__module')).not.toBeNull();
    });

    it('Création d’Album en doublon (409 album.deja_existant) : message, titres proches relus, « Réessayer » sans nouveau POST', async () => {
      await ouvrirBrouillon(['loup']);
      await cocher('loup');
      await cliquer(bouton('Album et module'));
      await chercherAlbum('plus fort', []);
      option("Créer l'album « plus fort »").click();
      await stabiliser();
      serveur.expectOne((r) => r.url === '/api/albums/titres-proches').flush([]);
      await stabiliser();
      const auteur = panneau()!.querySelector<HTMLInputElement>('input.panneau-lot__auteur-album')!;
      auteur.value = 'Mario Ramos';
      auteur.dispatchEvent(new Event('input'));
      await stabiliser();

      await cliquer(panneau()!.querySelector<HTMLButtonElement>('.panneau-lot__creer-album'));
      serveur
        .expectOne({ method: 'POST', url: '/api/albums' })
        .flush({ code: 'album.deja_existant' }, { status: 409, statusText: 'Conflict' });
      await stabiliser();
      const bandeauAlbum = panneau()!.querySelector('.panneau-lot__erreur-album');
      expect(texte(bandeauAlbum)).toContain(MESSAGES_PAR_CODE['album.deja_existant']);
      serveur
        .expectOne(
          (r) => r.url === '/api/albums/titres-proches' && r.params.get('titre') === 'plus fort',
        )
        .flush([ALBUM]);
      await stabiliser();
      expect(boutonPanneau('Choisir cet album')).toBeDefined();

      await cliquer(
        [...bandeauAlbum!.querySelectorAll<HTMLButtonElement>('button')].find(
          (element) => texte(element) === 'Réessayer',
        ),
      );
      serveur.expectNone({ method: 'POST', url: '/api/albums' });
      expect(panneau()!.querySelector('.panneau-lot__erreur-album')).toBeNull();
    });

    it('Échec de l’écart en lot puis sélection changée : « Réessayer » renvoie les mêmes paires ; un lot réussi efface le Bandeau', async () => {
      await ouvrirBrouillon(['loup', 'lune']);
      await cocher('loup');
      await cliquer(boutonEcarterLot());
      serveur
        .expectOne({ method: 'PUT', url: URL_ECART_LOT })
        .flush(null, { status: 500, statusText: 'Erreur' });
      await stabiliser();
      await cocher('lune');
      expect(selectionnees()).toEqual(['loup', 'lune']);

      await cliquer(bouton('Réessayer'));
      const reessai = serveur.expectOne({ method: 'PUT', url: URL_ECART_LOT });
      expect(reessai.request.body).toEqual({ paireIds: [paires[0].id], ecartee: true });
      reessai.flush(null, { status: 500, statusText: 'Erreur' });
      await stabiliser();
      expect(bandeau()).not.toBeNull();

      await cliquer(bouton('Licence'));
      await choisirDansListe('.panneau-lot__licence', 'domaine public');
      await cliquer(boutonPanneau('Appliquer'));
      serveur
        .expectOne({ method: 'PATCH', url: URL_LOT })
        .flush([renvoyee(0, {}), renvoyee(1, {})]);
      await stabiliser();
      expect(bandeau()).toBeNull();
    });

    it('Correction en cours puis écart en lot et Annuler : la relecture reprend le Mot corrigé', async () => {
      await ouvrirBrouillon(['loup', 'lune']);
      await corrigerMot('loup', 'loups');
      const correction = serveur.expectOne({
        method: 'PATCH',
        url: `${URL_LOT}/${paires[0].id}`,
      });
      await cocher('loups');
      await cliquer(boutonEcarterLot());
      serveur.expectOne({ method: 'PUT', url: URL_ECART_LOT }).flush(null);
      await stabiliser();
      expect(cartes().map((carte) => carte.mot)).toEqual(['lune']);
      // La carte est détruite : sa réponse est perdue pour la page.
      correction.flush(renvoyee(0, { motPropose: 'loups' }));
      await stabiliser();

      afficher.mock.lastCall![1]();
      await stabiliser();
      serveur.expectOne({ method: 'PUT', url: URL_ECART_LOT }).flush(null);
      await stabiliser();
      expect(cartes().map((carte) => carte.mot)).toEqual(['loup', 'lune']);
      await relireApresRetablissement(renvoyee(0, { motPropose: 'loups' }));
      expect(cartes().map((carte) => carte.mot)).toEqual(['loups', 'lune']);
    });

    it('Relecture en échec après un rétablissement en lot : silencieuse, les cartes restent', async () => {
      await ouvrirBrouillon(['loup']);
      await cocher('loup');
      await cliquer(boutonEcarterLot());
      serveur.expectOne({ method: 'PUT', url: URL_ECART_LOT }).flush(null);
      await stabiliser();
      afficher.mock.lastCall![1]();
      await stabiliser();
      serveur.expectOne({ method: 'PUT', url: URL_ECART_LOT }).flush(null);
      await stabiliser();
      serveur
        .expectOne({ method: 'GET', url: URL_LECTURE })
        .flush(null, { status: 500, statusText: 'Erreur' });
      await stabiliser();
      expect(cartes().map((carte) => carte.mot)).toEqual(['loup']);
      expect(bandeau()).toBeNull();
    });

    it('« Annuler » pendant un autre lot : le rétablissement attend la fin de ce lot, puis part', async () => {
      await ouvrirBrouillon(['loup', 'lune']);
      await cocher('loup');
      await cliquer(boutonEcarterLot());
      serveur.expectOne({ method: 'PUT', url: URL_ECART_LOT }).flush(null);
      await stabiliser();
      const annuler = afficher.mock.lastCall![1];

      await cocher('lune');
      await cliquer(bouton('Licence'));
      await choisirDansListe('.panneau-lot__licence', 'domaine public');
      await cliquer(boutonPanneau('Appliquer'));
      const lot = serveur.expectOne({ method: 'PATCH', url: URL_LOT });
      annuler();
      await stabiliser();
      serveur.expectNone({ method: 'PUT', url: URL_ECART_LOT });

      lot.flush([renvoyee(1, { licence: 'cc0_domaine_public' })]);
      await stabiliser();
      const retablissement = serveur.expectOne({ method: 'PUT', url: URL_ECART_LOT });
      expect(retablissement.request.body).toEqual({ paireIds: [paires[0].id], ecartee: false });
      retablissement.flush(null);
      await stabiliser();
      expect(cartes().map((carte) => carte.mot)).toEqual(['loup', 'lune']);
      await relireApresRetablissement();
    });

    for (const ordre of ['carte puis lot', 'lot puis carte'] as const) {
      it(`Requête de carte en cours : le lot part, réponses appliquées dans l’ordre d’arrivée (${ordre}), chacune sur ses champs`, async () => {
        await ouvrirBrouillon(['loup']);
        await corrigerMot('loup', 'loups');
        const correction = serveur.expectOne({
          method: 'PATCH',
          url: `${URL_LOT}/${paires[0].id}`,
        });

        await cocher('loups');
        await cliquer(bouton("Type d'image"));
        await choisirDansListe('.panneau-lot__type', 'image libre');
        await cliquer(boutonPanneau('Appliquer'));
        const lot = serveur.expectOne({ method: 'PATCH', url: URL_LOT });

        const reponseCarte = () =>
          correction.flush(renvoyee(0, { motPropose: 'loups', typeImage: 'inconnu' }));
        const reponseLot = () =>
          lot.flush([renvoyee(0, { motPropose: 'loup', typeImage: 'image_libre' })]);
        if (ordre === 'carte puis lot') {
          reponseCarte();
          await stabiliser();
          reponseLot();
        } else {
          reponseLot();
          await stabiliser();
          reponseCarte();
        }
        await stabiliser();

        expect(cartes().map((carte) => carte.mot)).toEqual(['loups']);
        expect(texte(carteDe('loups').querySelector('app-badge-type-image'))).toContain(
          'image libre',
        );
      });
    }
  });
});
