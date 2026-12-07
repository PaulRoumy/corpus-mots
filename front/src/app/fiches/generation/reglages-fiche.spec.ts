import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MATERIAL_ANIMATIONS } from '@angular/material/core';
import { MotFicheDto } from '../../api/models/mot-fiche-dto';
import { ChangementFiltres } from '../../banque/filtres-banque';
import { Annuaire } from '../../commun/annuaire';
import { CompteCourant } from '../../commun/compte-courant';
import { provideIcones } from '../../commun/icones';
import {
  AIDE_CONSIGNE,
  FormatExport,
  LONGUEUR_MAX_CONSIGNE,
  MESSAGE_FICHE_TRONQUEE,
  ReglagesFiche,
  SelectionMotFiche,
} from './reglages-fiche';

const LOUP = '0190f0a0-0000-7000-8000-0000000f0001';
const FOUR = '0190f0a0-0000-7000-8000-0000000f0002';
const MOTS: MotFicheDto[] = [
  { motPreparationId: LOUP, forme: 'loup', selectionne: true },
  { motPreparationId: FOUR, forme: 'four', selectionne: false },
];

describe('ReglagesFiche', () => {
  let fixture: ComponentFixture<ReglagesFiche>;
  let racine: HTMLElement;
  let selections: SelectionMotFiche[];

  beforeEach(async () => {
    TestBed.configureTestingModule({
      providers: [
        provideIcones(),
        { provide: MATERIAL_ANIMATIONS, useValue: { animationsDisabled: true } },
      ],
    });
    fixture = TestBed.createComponent(ReglagesFiche);
    fixture.componentRef.setInput('titre', 'Roule galette');
    fixture.componentRef.setInput('mots', MOTS);
    selections = [];
    fixture.componentInstance.selectionChange.subscribe((choix) => selections.push(choix));
    racine = fixture.nativeElement as HTMLElement;
    await fixture.whenStable();
  });

  const texte = (element: Element | null | undefined) =>
    element?.textContent?.replace(/\s+/g, ' ').trim();
  const bouton = (libelle: string) =>
    [...racine.querySelectorAll<HTMLButtonElement>('button')].find(
      (element) => texte(element) === libelle,
    )!;
  const groupe = (intitule: string) =>
    [...racine.querySelectorAll('[role="group"]')].find(
      (element) =>
        texte(racine.querySelector(`#${element.getAttribute('aria-labelledby')}`)) === intitule,
    )!;
  const caseMot = (forme: string) =>
    [...racine.querySelectorAll('mat-checkbox')]
      .find((element) => texte(element) === forme)!
      .querySelector<HTMLInputElement>('input')!;
  const champTitre = () => racine.querySelector<HTMLInputElement>('input[type="text"]')!;

  it('Titre : prérempli, modifiable, sans autre effet que la valeur du titre', async () => {
    expect(champTitre().value).toBe('Roule galette');
    champTitre().value = 'Les animaux';
    champTitre().dispatchEvent(new Event('input'));
    await fixture.whenStable();
    expect(fixture.componentInstance.titre()).toBe('Les animaux');
    expect(selections).toEqual([]);
  });

  it('propose le tri et les cartes par page en puces de choix unique, défauts choisis', async () => {
    expect([...groupe('Tri').querySelectorAll('button')].map((element) => texte(element))).toEqual([
      'Ordre de saisie',
      'Ordre alphabétique',
      'Catégorie grammaticale',
    ]);
    expect(
      [...groupe('Cartes par page').querySelectorAll('button')].map((element) => texte(element)),
    ).toEqual(['1', '2', '4', '6', '8']);
    expect(bouton('Ordre de saisie').getAttribute('aria-pressed')).toBe('true');
    expect(bouton('4').getAttribute('aria-pressed')).toBe('true');

    bouton('Catégorie grammaticale').click();
    bouton('6').click();
    await fixture.whenStable();
    expect(fixture.componentInstance.tri()).toBe('categorie');
    expect(fixture.componentInstance.cartesParPage()).toBe(6);
    expect(bouton('Ordre de saisie').getAttribute('aria-pressed')).toBe('false');
    expect(bouton('Catégorie grammaticale').getAttribute('aria-pressed')).toBe('true');
    expect(bouton('6').getAttribute('aria-pressed')).toBe('true');
  });

  it('Modèle : puces de choix unique avant les Écritures, « Cartes » pressée par défaut', async () => {
    const intitules = [...racine.querySelectorAll('[role="group"]')].map((element) =>
      texte(racine.querySelector(`#${element.getAttribute('aria-labelledby')}`)),
    );
    expect(intitules.indexOf('Modèle')).toBe(intitules.indexOf('Écritures') - 1);
    expect(
      [...groupe('Modèle').querySelectorAll('button')].map((element) => texte(element)),
    ).toEqual(['Cartes', 'Liste illustrée', "Fiche d'activité", 'Planche de catégorisation']);
    expect(bouton('Cartes').getAttribute('aria-pressed')).toBe('true');
    expect(bouton('Liste illustrée').getAttribute('aria-pressed')).toBe('false');
    expect(fixture.componentInstance.modele()).toBe('cartes');
  });

  it('Liste illustrée : « Cartes par page » masqué sans perdre sa valeur, de retour avec « Cartes »', async () => {
    bouton('6').click();
    await fixture.whenStable();
    bouton('Liste illustrée').click();
    await fixture.whenStable();
    expect(fixture.componentInstance.modele()).toBe('liste');
    expect(bouton('Liste illustrée').getAttribute('aria-pressed')).toBe('true');
    expect(bouton('Cartes').getAttribute('aria-pressed')).toBe('false');
    expect(groupe('Cartes par page')).toBeUndefined();
    expect(fixture.componentInstance.cartesParPage()).toBe(6);

    bouton('Cartes').click();
    await fixture.whenStable();
    expect(fixture.componentInstance.modele()).toBe('cartes');
    expect(groupe('Cartes par page')).toBeDefined();
    expect(bouton('6').getAttribute('aria-pressed')).toBe('true');
  });

  it('Geste concurrent : un double clic sur « Liste illustrée » la laisse pressée', async () => {
    bouton('Liste illustrée').click();
    bouton('Liste illustrée').click();
    await fixture.whenStable();
    expect(fixture.componentInstance.modele()).toBe('liste');
    expect(bouton('Liste illustrée').getAttribute('aria-pressed')).toBe('true');
  });

  const champConsigne = () =>
    [...racine.querySelectorAll('mat-form-field')]
      .find((element) => texte(element.querySelector('mat-label')) === 'Consigne (facultatif)')
      ?.querySelector<HTMLInputElement>('input');

  it('Planche de catégorisation : « Cartes par page » masqué sans perdre sa valeur, de retour avec « Cartes »', async () => {
    bouton('6').click();
    await fixture.whenStable();
    bouton('Planche de catégorisation').click();
    await fixture.whenStable();
    expect(fixture.componentInstance.modele()).toBe('planche');
    expect(bouton('Planche de catégorisation').getAttribute('aria-pressed')).toBe('true');
    expect(bouton('Cartes').getAttribute('aria-pressed')).toBe('false');
    expect(groupe('Cartes par page')).toBeUndefined();
    expect(champConsigne()).toBeUndefined();
    expect(fixture.componentInstance.cartesParPage()).toBe(6);

    bouton('Cartes').click();
    await fixture.whenStable();
    expect(groupe('Cartes par page')).toBeDefined();
    expect(bouton('6').getAttribute('aria-pressed')).toBe('true');
  });

  it('Geste concurrent : un double clic sur « Planche de catégorisation » la laisse pressée', async () => {
    bouton('Planche de catégorisation').click();
    bouton('Planche de catégorisation').click();
    await fixture.whenStable();
    expect(fixture.componentInstance.modele()).toBe('planche');
    expect(bouton('Planche de catégorisation').getAttribute('aria-pressed')).toBe('true');
  });

  it("Fiche d'activité : champ « Consigne (facultatif) » juste après « Titre », « Cartes par page » visible", async () => {
    expect(champConsigne()).toBeUndefined();
    bouton("Fiche d'activité").click();
    await fixture.whenStable();
    expect(fixture.componentInstance.modele()).toBe('activite');
    expect(bouton("Fiche d'activité").getAttribute('aria-pressed')).toBe('true');
    const champs = [...racine.querySelectorAll('mat-form-field')].map((element) =>
      texte(element.querySelector('mat-label')),
    );
    expect(champs).toEqual(['Titre', 'Consigne (facultatif)']);
    expect(groupe('Cartes par page')).toBeDefined();
    expect(bouton('4').getAttribute('aria-pressed')).toBe('true');
  });

  it('Consigne : nommée par son libellé, focalisable, limite exposée, saisie remontée au modèle', async () => {
    bouton("Fiche d'activité").click();
    await fixture.whenStable();
    const champ = champConsigne()!;
    const libelle = racine.querySelector(`label[for="${champ.id}"]`);
    expect(texte(libelle)).toContain('Consigne (facultatif)');
    expect(champ.getAttribute('maxlength')).toBe(String(LONGUEUR_MAX_CONSIGNE));
    expect(LONGUEUR_MAX_CONSIGNE).toBe(200);
    champ.focus();
    expect(racine.ownerDocument.activeElement).toBe(champ);

    champ.value = 'Colorie les fruits.';
    champ.dispatchEvent(new Event('input'));
    await fixture.whenStable();
    expect(fixture.componentInstance.consigne()).toBe('Colorie les fruits.');
    expect(fixture.componentInstance.titre()).toBe('Roule galette');
    expect(selections).toEqual([]);
  });

  it('Consigne : l’aide « 200 caractères au plus » est reliée au champ', async () => {
    bouton("Fiche d'activité").click();
    await fixture.whenStable();
    const champ = champConsigne()!;
    const aide = racine.querySelector('mat-hint')!;
    expect(AIDE_CONSIGNE).toBe('200 caractères au plus');
    expect(texte(aide)).toBe(AIDE_CONSIGNE);
    expect(champ.getAttribute('aria-describedby')?.split(' ')).toContain(aide.id);
  });

  it('Consigne : 250 caractères collés, le champ et le modèle en gardent 200', async () => {
    bouton("Fiche d'activité").click();
    await fixture.whenStable();
    const champ = champConsigne()!;
    champ.value = 'a'.repeat(250);
    champ.dispatchEvent(new Event('input'));
    await fixture.whenStable();
    expect(champ.value).toBe('a'.repeat(200));
    expect(fixture.componentInstance.consigne()).toBe('a'.repeat(200));
  });

  it('Consigne : un émoji à cheval sur la limite est retiré entier, jamais coupé', async () => {
    bouton("Fiche d'activité").click();
    await fixture.whenStable();
    const champ = champConsigne()!;
    const debut = 'a'.repeat(LONGUEUR_MAX_CONSIGNE - 1);
    champ.value = `${debut}🍎fin`;
    champ.dispatchEvent(new Event('input'));
    await fixture.whenStable();
    expect(champ.value).toBe(debut);
    expect(fixture.componentInstance.consigne()).toBe(debut);
    expect(/[\uD800-\uDFFF]/.test(fixture.componentInstance.consigne())).toBe(false);
  });

  it('Retour aux cartes : champ masqué, consigne intacte en revenant à l’activité', async () => {
    bouton("Fiche d'activité").click();
    await fixture.whenStable();
    champConsigne()!.value = 'Colorie les fruits.';
    champConsigne()!.dispatchEvent(new Event('input'));
    await fixture.whenStable();

    bouton('Cartes').click();
    await fixture.whenStable();
    expect(champConsigne()).toBeUndefined();
    bouton('Liste illustrée').click();
    await fixture.whenStable();
    expect(champConsigne()).toBeUndefined();
    expect(groupe('Cartes par page')).toBeUndefined();
    expect(fixture.componentInstance.consigne()).toBe('Colorie les fruits.');

    bouton("Fiche d'activité").click();
    await fixture.whenStable();
    expect(champConsigne()!.value).toBe('Colorie les fruits.');
  });

  it("Geste concurrent : un double clic sur « Fiche d'activité » la laisse pressée", async () => {
    bouton("Fiche d'activité").click();
    bouton("Fiche d'activité").click();
    await fixture.whenStable();
    expect(fixture.componentInstance.modele()).toBe('activite');
    expect(bouton("Fiche d'activité").getAttribute('aria-pressed')).toBe('true');
  });

  it('Clavier : les puces « Modèle » sont focalisables, leur état exposé', () => {
    for (const libelle of [
      'Cartes',
      'Liste illustrée',
      "Fiche d'activité",
      'Planche de catégorisation',
    ]) {
      const puce = bouton(libelle);
      expect(puce.disabled).toBe(false);
      puce.focus();
      expect(racine.ownerDocument.activeElement).toBe(puce);
      expect(['true', 'false']).toContain(puce.getAttribute('aria-pressed'));
    }
  });

  it('Autre source qu’une Fiche thématique : ni Provenance, ni filtres, ni phrase de troncature', () => {
    expect(groupe('Provenance')).toBeUndefined();
    expect(racine.querySelector('app-barre-filtres')).toBeNull();
    expect(racine.querySelector('.reglages__tronquee')).toBeNull();
  });

  it('Rétablir : une case par Mot, cochée selon la sélection ; la cocher ou la décocher émet le choix', async () => {
    expect(caseMot('loup').checked).toBe(true);
    expect(caseMot('four').checked).toBe(false);

    caseMot('four').click();
    caseMot('loup').click();
    await fixture.whenStable();
    expect(selections).toEqual([
      { motPreparationId: FOUR, selectionne: true },
      { motPreparationId: LOUP, selectionne: false },
    ]);
  });

  const interrupteur = () => racine.querySelector<HTMLButtonElement>('[role="switch"]')!;
  const pressee = (libelle: string) => bouton(libelle).getAttribute('aria-pressed');

  it('Écritures : puces de choix multiple, Script et Cursive pressées, interrupteur désactivé', () => {
    expect(
      [...groupe('Écritures').querySelectorAll('button:not([role="switch"])')].map((element) =>
        texte(element),
      ),
    ).toEqual(['Capitales', 'Script', 'Cursive', 'Arial', 'Sans texte']);
    expect(fixture.componentInstance.ecritures()).toEqual(['script', 'cursive']);
    expect(pressee('Script')).toBe('true');
    expect(pressee('Cursive')).toBe('true');
    expect(pressee('Capitales')).toBe('false');
    expect(pressee('Sans texte')).toBe('false');
    expect(interrupteur().getAttribute('aria-checked')).toBe('false');
    expect(interrupteur().disabled).toBe(false);
    expect(texte(groupe('Écritures').querySelector('mat-slide-toggle'))).toBe("Afficher l'article");
  });

  it('Ordre : Arial puis Capitales donnent capitales, script, cursive, Arial', async () => {
    bouton('Arial').click();
    bouton('Capitales').click();
    await fixture.whenStable();
    expect(fixture.componentInstance.ecritures()).toEqual([
      'capitales',
      'script',
      'cursive',
      'arial',
    ]);
    expect(pressee('Capitales')).toBe('true');
    expect(pressee('Arial')).toBe('true');
  });

  it('Sans texte : autres puces non pressées et disabled, interrupteur disabled ; le décocher remet Script et Cursive', async () => {
    interrupteur().click();
    await fixture.whenStable();
    expect(fixture.componentInstance.afficherArticle()).toBe(true);

    bouton('Sans texte').click();
    await fixture.whenStable();
    expect(fixture.componentInstance.ecritures()).toEqual([]);
    expect(pressee('Sans texte')).toBe('true');
    for (const libelle of ['Capitales', 'Script', 'Cursive', 'Arial']) {
      expect(pressee(libelle)).toBe('false');
      expect(bouton(libelle).disabled).toBe(true);
    }
    expect(interrupteur().disabled).toBe(true);

    bouton('Sans texte').click();
    await fixture.whenStable();
    expect(fixture.componentInstance.ecritures()).toEqual(['script', 'cursive']);
    expect(bouton('Script').disabled).toBe(false);
    expect(interrupteur().disabled).toBe(false);
  });

  it('Dernière décochée : retour à « Sans texte »', async () => {
    bouton('Cursive').click();
    await fixture.whenStable();
    bouton('Script').click();
    await fixture.whenStable();
    expect(fixture.componentInstance.ecritures()).toEqual([]);
    expect(pressee('Sans texte')).toBe('true');
  });

  it('Geste concurrent : un double clic sur « Capitales » la coche puis la décoche', async () => {
    bouton('Capitales').click();
    bouton('Capitales').click();
    await fixture.whenStable();
    expect(fixture.componentInstance.ecritures()).toEqual(['script', 'cursive']);
    expect(pressee('Capitales')).toBe('false');
  });

  it('Clavier : décocher la dernière Écriture met le focus sur « Sans texte », pas sur la page', async () => {
    document.body.appendChild(racine);
    try {
      bouton('Cursive').click();
      await fixture.whenStable();
      bouton('Script').focus();
      bouton('Script').click();
      await fixture.whenStable();
      expect(bouton('Script').disabled).toBe(true);
      expect(document.activeElement).toBe(bouton('Sans texte'));
      expect(interrupteur().getAttribute('role')).toBe('switch');
    } finally {
      racine.remove();
    }
  });

  it('Afficher l’article garde sa valeur à travers « Sans texte »', async () => {
    interrupteur().click();
    await fixture.whenStable();
    bouton('Sans texte').click();
    await fixture.whenStable();
    expect(interrupteur().disabled).toBe(true);

    bouton('Sans texte').click();
    await fixture.whenStable();
    expect(interrupteur().disabled).toBe(false);
    expect(interrupteur().getAttribute('aria-checked')).toBe('true');
    expect(fixture.componentInstance.afficherArticle()).toBe(true);
  });

  const exporter = () => bouton('Exporter en Word');
  const exporterPowerPoint = () => bouton('Exporter en PowerPoint');
  const section = () => racine.querySelector('section')!;

  it('Exporter en Word : en tête des Réglages, avant le titre, indisponible sans carte', async () => {
    const demandes: FormatExport[] = [];
    fixture.componentInstance.exporter.subscribe((format) => demandes.push(format));
    expect(section().querySelector('button')).toBe(exporter());
    expect(
      exporter().compareDocumentPosition(champTitre()) & Node.DOCUMENT_POSITION_FOLLOWING,
    ).toBeTruthy();
    expect(exporter().getAttribute('aria-disabled')).toBe('true');
    exporter().click();
    expect(demandes).toHaveLength(0);

    fixture.componentRef.setInput('exportable', true);
    await fixture.whenStable();
    expect(exporter().getAttribute('aria-disabled')).not.toBe('true');
    exporter().click();
    expect(demandes).toEqual(['word']);
  });

  it('Export en cours : bouton indisponible, progression indéterminée nommée, Réglages occupés', async () => {
    const demandes: FormatExport[] = [];
    fixture.componentInstance.exporter.subscribe((format) => demandes.push(format));
    fixture.componentRef.setInput('exportable', true);
    expect(section().hasAttribute('aria-busy')).toBe(false);
    expect(racine.querySelector('mat-progress-bar')).toBeNull();

    fixture.componentRef.setInput('exportEnCours', 'word');
    await fixture.whenStable();
    expect(exporter().getAttribute('aria-disabled')).toBe('true');
    expect(section().getAttribute('aria-busy')).toBe('true');
    const progression = racine.querySelector('mat-progress-bar')!;
    expect(progression.getAttribute('mode')).toBe('indeterminate');
    expect(progression.getAttribute('aria-label')).toBe('Export Word en cours');
    expect(progression.getAttribute('role')).toBe('progressbar');
    exporter().click();
    expect(demandes).toHaveLength(0);

    fixture.componentRef.setInput('exportEnCours', null);
    await fixture.whenStable();
    expect(racine.querySelector('mat-progress-bar')).toBeNull();
    expect(section().hasAttribute('aria-busy')).toBe(false);
  });

  it('Clavier : les deux boutons restent focalisables, indisponibles ou non, leur état exposé', async () => {
    document.body.appendChild(racine);
    try {
      for (const element of [exporter(), exporterPowerPoint()]) {
        element.focus();
        expect(document.activeElement).toBe(element);
        expect(element.disabled).toBe(false);
        expect(element.getAttribute('aria-disabled')).toBe('true');
      }
      fixture.componentRef.setInput('exportable', true);
      await fixture.whenStable();
      for (const element of [exporter(), exporterPowerPoint()]) {
        expect(element.getAttribute('aria-disabled')).not.toBe('true');
      }
      for (const format of ['powerpoint', 'word'] as const) {
        fixture.componentRef.setInput('exportEnCours', format);
        await fixture.whenStable();
        for (const element of [exporter(), exporterPowerPoint()]) {
          element.focus();
          expect(document.activeElement).toBe(element);
          expect(element.disabled).toBe(false);
          expect(element.getAttribute('aria-disabled')).toBe('true');
        }
      }
    } finally {
      racine.remove();
    }
  });

  it('Exporter en PowerPoint : bouton tonal à côté du bouton plein « Exporter en Word », émet son format', async () => {
    const demandes: FormatExport[] = [];
    fixture.componentInstance.exporter.subscribe((format) => demandes.push(format));
    const boutons = [...section().querySelectorAll('.reglages__export button')];
    expect(boutons).toEqual([exporter(), exporterPowerPoint()]);
    expect(exporter().getAttribute('matButton')).toBe('filled');
    expect(exporterPowerPoint().getAttribute('matButton')).toBe('tonal');
    exporterPowerPoint().click();
    expect(demandes).toEqual([]);

    fixture.componentRef.setInput('exportable', true);
    await fixture.whenStable();
    exporterPowerPoint().click();
    exporter().click();
    expect(demandes).toEqual(['powerpoint', 'word']);
  });

  it('Export PowerPoint en cours : les deux boutons indisponibles, une seule progression « Export PowerPoint en cours »', async () => {
    const demandes: FormatExport[] = [];
    fixture.componentInstance.exporter.subscribe((format) => demandes.push(format));
    fixture.componentRef.setInput('exportable', true);
    fixture.componentRef.setInput('exportEnCours', 'powerpoint');
    await fixture.whenStable();
    expect(exporter().getAttribute('aria-disabled')).toBe('true');
    expect(exporterPowerPoint().getAttribute('aria-disabled')).toBe('true');
    expect(section().getAttribute('aria-busy')).toBe('true');
    const progressions = racine.querySelectorAll('mat-progress-bar');
    expect(progressions).toHaveLength(1);
    expect(progressions[0].getAttribute('aria-label')).toBe('Export PowerPoint en cours');
    exporter().click();
    exporterPowerPoint().click();
    expect(demandes).toEqual([]);
  });
});

describe('ReglagesFiche (Fiche thématique)', () => {
  let fixture: ComponentFixture<ReglagesFiche>;
  let racine: HTMLElement;
  let serveur: HttpTestingController;
  let changements: ChangementFiltres[];
  let effacements: number;

  beforeEach(async () => {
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
    fixture = TestBed.createComponent(ReglagesFiche);
    fixture.componentRef.setInput('filtres', { section: 'gs' });
    changements = [];
    effacements = 0;
    fixture.componentInstance.changerFiltres.subscribe((changement) =>
      changements.push(changement),
    );
    fixture.componentInstance.effacerFiltres.subscribe(() => effacements++);
    racine = fixture.nativeElement as HTMLElement;
    await fixture.whenStable();
  });

  afterEach(() => {
    document.querySelectorAll('.cdk-overlay-container').forEach((surcouche) => surcouche.remove());
    serveur.verify();
  });

  const texte = (element: Element | null | undefined) =>
    element?.textContent?.replace(/\s+/g, ' ').trim();
  const intitules = () =>
    [...racine.querySelectorAll('[role="group"][aria-labelledby]')].map((element) =>
      texte(racine.querySelector(`#${element.getAttribute('aria-labelledby')}`)),
    );
  const puceProvenance = (libelle: string) =>
    [
      ...racine.querySelectorAll<HTMLButtonElement>(
        '[aria-labelledby="reglages-provenance"] button',
      ),
    ].find((element) => texte(element) === libelle)!;
  const tronquee = () => racine.querySelector('.reglages__tronquee')!;

  it('Provenance avant le Modèle, puis la barre réduite à Section, Thème et catégorie', () => {
    expect(intitules().slice(0, 2)).toEqual(['Provenance', 'Modèle']);
    expect(
      [...racine.querySelectorAll('[aria-labelledby="reglages-provenance"] button')].map(
        (element) => texte(element),
      ),
    ).toEqual(['Mes mots', "Banque de l'école", 'Tout']);
    expect(puceProvenance('Tout').getAttribute('aria-pressed')).toBe('true');
    expect(puceProvenance('Mes mots').getAttribute('aria-pressed')).toBe('false');
    expect(
      [...racine.querySelectorAll('app-barre-filtres [data-filtre]')].map((element) =>
        element.getAttribute('data-filtre'),
      ),
    ).toEqual(['section', 'themeId', 'categorie']);
    const provenance = racine.querySelector('[aria-labelledby="reglages-provenance"]')!;
    const barre = racine.querySelector('app-barre-filtres')!;
    expect(
      provenance.compareDocumentPosition(barre) & Node.DOCUMENT_POSITION_FOLLOWING,
    ).toBeTruthy();
  });

  it('Clavier : puces Provenance et filtres atteignables, leur état exposé', () => {
    const puces = [
      ...racine.querySelectorAll<HTMLButtonElement>(
        '[aria-labelledby="reglages-provenance"] button, app-barre-filtres button[data-filtre]',
      ),
    ];
    expect(puces).toHaveLength(6);
    for (const puce of puces) {
      expect(puce.disabled).toBe(false);
      puce.focus();
      expect(racine.ownerDocument.activeElement).toBe(puce);
    }
    for (const puce of puces.slice(0, 3)) {
      expect(['true', 'false']).toContain(puce.getAttribute('aria-pressed'));
    }
    expect(
      racine
        .querySelector('app-barre-filtres button[data-filtre="section"]')!
        .getAttribute('aria-haspopup'),
    ).toBe('menu');
    expect(texte(racine.querySelector('button[data-filtre="section"]'))).toBe('Section : GS');
  });

  it('Provenance choisie : le modèle suit, la puce est pressée', async () => {
    puceProvenance('Mes mots').click();
    await fixture.whenStable();
    expect(fixture.componentInstance.provenance()).toBe('mes-mots');
    expect(puceProvenance('Mes mots').getAttribute('aria-pressed')).toBe('true');
    expect(puceProvenance('Tout').getAttribute('aria-pressed')).toBe('false');
  });

  it('Filtres : retirer et effacer sont relayés', async () => {
    racine.querySelector<HTMLButtonElement>('[aria-label="Retirer le filtre Section"]')!.click();
    const effacer = [
      ...racine.querySelectorAll<HTMLButtonElement>('app-barre-filtres button'),
    ].find((element) => texte(element) === 'Effacer les filtres')!;
    effacer.click();
    await fixture.whenStable();
    expect(changements).toEqual([{ section: null }]);
    expect(effacements).toBe(1);
  });

  it('Tronquée : la phrase paraît dans une région `status`, absente sinon', async () => {
    expect(tronquee().getAttribute('role')).toBe('status');
    expect(texte(tronquee())).toBe('');
    fixture.componentRef.setInput('tronquee', true);
    await fixture.whenStable();
    expect(texte(tronquee())).toBe(MESSAGE_FICHE_TRONQUEE);
    expect(MESSAGE_FICHE_TRONQUEE).toBe(
      'Seules les 100 premières images sont retenues. Précisez les filtres.',
    );
  });
});
