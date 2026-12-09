import { Type } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import {
  MesDonnees,
  PageDonneesPersonnelles,
  TexteDonneesPersonnelles,
} from './donnees-personnelles';

function rendre<T>(composant: Type<T>): HTMLElement {
  const fixture = TestBed.createComponent(composant);
  fixture.detectChanges();
  return fixture.nativeElement as HTMLElement;
}

const texteDe = (element: HTMLElement) => (element.textContent ?? '').replace(/\s+/g, ' ');

describe('TexteDonneesPersonnelles', () => {
  it('dit quelles données, pourquoi, combien de temps et comment demander l’effacement, en titres de niveau 2', () => {
    const racine = rendre(TexteDonneesPersonnelles);

    expect([...racine.querySelectorAll('h2')].map((titre) => titre.textContent?.trim())).toEqual([
      "Ce que l'application conserve",
      'Pourquoi',
      'Combien de temps',
      "Demander l'effacement",
    ]);
    expect(racine.querySelector('h1')).toBeNull();
    // Les sous-titres suivent les titres : aucun niveau sauté.
    expect(racine.querySelector('h4, h5, h6')).toBeNull();
  });

  it('liste les données du compte, les cookies et les journaux', () => {
    const texte = texteDe(rendre(TexteDonneesPersonnelles));

    for (const donnee of [
      'votre nom affiché',
      'votre adresse e-mail',
      "le prénom et le nom saisis à l'activation du compte",
      'votre mot de passe, protégé',
      'votre rôle',
      'le statut du compte',
      'sa date de création',
      'les Images que vous ajoutez, avec leur auteur',
      'vos Préparations et leurs Mots',
      'vous pouvez supprimer une Préparation : ses Mots la quittent et leurs usages (sens retenus, images liées) sont effacés avec elle ; ses Images ne sont pas supprimées',
      "un Mot tapé rejoint le lexique de l'école, sans nom d'auteur",
      "Les Mots tapés restent dans le lexique de l'école, sans nom d'auteur.",
      "l'historique des Fiches",
      "les brouillons de vos Imports : le nom des fichiers .docx et .pptx déposés, les images qui en sont extraites, réduites et sans métadonnées, et les mots proposés à côté ; le fichier déposé lui-même n'est pas gardé. Vous avez un seul Import en cours à la fois ; un Import non terminé est conservé tant que vous ne l'avez ni validé ni abandonné ; son brouillon est effacé 30 jours après la validation ou l'abandon, et les Images créées en validant restent dans Mes mots",
      'les notifications reçues quand une Image que vous utilisez est retirée de la banque ou supprimée par son propriétaire',
      "vous pouvez supprimer une de vos Images : elle est effacée, sauf si des collègues l'utilisent ; elle est alors gardée dans leurs Préparations, hors de la banque, et effacée quand plus aucun ne l'utilise",
      'les mois au cours desquels vous avez utilisé',
      'cookies de session du service de connexion (Keycloak)',
      'une donnée technique gardée dans le navigateur le temps de la connexion',
      'Aucun autre cookie, aucun autre stockage.',
      'Ils ne contiennent pas votre adresse e-mail.',
    ]) {
      expect(texte).toContain(donnee);
    }
  });

  it('promet : ni publicité, ni traceur, ni mesure d’audience, ni donnée d’élève', () => {
    const texte = texteDe(rendre(TexteDonneesPersonnelles));

    expect(texte).toContain("aucune publicité, aucun traceur, aucune mesure d'audience");
    expect(texte).toContain("aucune donnée d'élève");
  });

  it('dit que les Mots des Préparations sont envoyés à ARASAAC, sans nom ni information du compte', () => {
    const texte = texteDe(rendre(TexteDonneesPersonnelles));

    expect(texte).toContain(
      'le serveur envoie les Mots de vos Préparations à ARASAAC, un service extérieur, sans votre nom ni aucune information de votre compte',
    );
    expect(texte).toContain(
      "Un mot tapé dans « Ajouter un mot » peut aussi lui être envoyé pendant la frappe, avant d'être ajouté.",
    );
    expect(texte).toContain(
      "Un pictogramme que vous choisissez est téléchargé par le serveur et enregistré comme une de vos Images, avec la licence et les mentions d'auteur d'ARASAAC.",
    );
  });

  it('donne les durées, dont les 14 jours des sauvegardes, et la réserve du délégué à la protection des données', () => {
    const texte = texteDe(rendre(TexteDonneesPersonnelles));

    expect(texte).toContain('tant que votre compte existe');
    expect(texte).toContain(
      "un compte sans connexion depuis un an est signalé à l'administrateur de l'école",
    );
    expect(texte).toContain("jusqu'à 14 jours dans les sauvegardes");
    expect(texte).toContain('en cours de validation avec le délégué à la protection des données');
    expect(texte).toContain("Demandez-le à l'administrateur de l'école.");
  });

  it('ne contient aucun lien vers un autre site', () => {
    const racine = rendre(TexteDonneesPersonnelles);

    expect(racine.querySelector('a[href^="http"], a[href^="//"]')).toBeNull();
  });
});

describe('MesDonnees', () => {
  it('affiche le texte sous le titre « Mes données »', () => {
    const racine = rendre(MesDonnees);

    expect(racine.querySelector('h1')?.textContent).toBe('Mes données');
    expect(racine.querySelector('app-texte-donnees-personnelles h2')).not.toBeNull();
  });
});

describe('PageDonneesPersonnelles', () => {
  it('en-tête minimal, lien « Ouvrir corpus-mots » vers la racine, puis le texte sous le titre de la page', () => {
    const racine = rendre(PageDonneesPersonnelles);

    const liens = racine.querySelectorAll<HTMLAnchorElement>('a');
    expect(liens).toHaveLength(1);
    expect(liens[0].textContent?.trim()).toBe('Ouvrir corpus-mots');
    expect(liens[0].getAttribute('href')).toBe('/');
    expect(
      racine.querySelector('header')?.compareDocumentPosition(racine.querySelector('main')!),
    ).toBe(Node.DOCUMENT_POSITION_FOLLOWING);
    expect(racine.querySelector('main h1')?.textContent).toBe('Données personnelles');
    expect(racine.querySelector('main app-texte-donnees-personnelles')).not.toBeNull();
  });
});
