import { inject } from '@angular/core';
import { CanMatchFn, Router, Routes } from '@angular/router';
import { PAGE_PUBLIQUE } from './commun/authentification/authentification';
import { CompteCourant } from './commun/compte-courant';
import { Coquille } from './coquille/coquille';

/** L'Administration n'existe que pour un administrateur (rôle lu par le back dans le jeton) ; sinon, l'accueil. */
export const administrateurSeulement: CanMatchFn = async () => {
  const compteCourant = inject(CompteCourant);
  const accueil = inject(Router).createUrlTree(['/preparations']);
  await compteCourant.charger();
  return compteCourant.administrateur() || accueil;
};

export const routes: Routes = [
  {
    // Publique, hors de la coquille : ni Keycloak ni /api (voir Authentification.demarrer).
    path: PAGE_PUBLIQUE,
    loadComponent: () =>
      import('./compte/donnees-personnelles').then((m) => m.PageDonneesPersonnelles),
    title: 'Données personnelles · corpus-mots',
  },
  {
    path: '',
    component: Coquille,
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'preparations' },
      {
        path: 'preparations',
        // Chargée à la demande, comme la page d'une Préparation : Cartes, Repères et Bandeaux hors du paquet initial.
        loadComponent: () => import('./preparations/preparations').then((m) => m.Preparations),
        title: 'Préparations · corpus-mots',
      },
      {
        path: 'preparations/:id',
        loadComponent: () => import('./preparations/preparation').then((m) => m.Preparation),
        title: 'Préparation · corpus-mots',
      },
      {
        path: 'banque',
        // Chargée à la demande : grille, vignettes et puces hors du paquet initial.
        loadComponent: () => import('./banque/banque').then((m) => m.Banque),
        title: 'Banque · corpus-mots',
      },
      {
        // Génération de Fiche, ouverte depuis une Préparation (`?preparation=<id>`, lu en `input()`) ; chargée à la
        // demande. Avant `fiches` ; le lien « Fiches » de la barre latérale reste actif (correspondance non exacte).
        path: 'fiches/generer',
        loadComponent: () =>
          import('./fiches/generation/generation-fiche').then((m) => m.GenerationFiche),
        title: 'Générer une fiche · corpus-mots',
      },
      {
        path: 'fiches',
        loadComponent: () => import('./fiches/fiches').then((m) => m.Fiches),
        title: 'Fiches · corpus-mots',
      },
      {
        // Import (story 5.1), ouvert par « + › Importer des fichiers » ; `?brouillon=<id>`, lu en `input()`, relit un
        // brouillon. Chargé à la demande : Zone de dépôt et Cartes de vérification hors du paquet initial.
        path: 'importation',
        loadComponent: () => import('./importation/importation').then((m) => m.Importation),
        title: 'Importer des fichiers · corpus-mots',
      },
      {
        path: 'mon-compte',
        // Chargée à la demande : les formulaires Material restent hors du paquet initial.
        loadComponent: () => import('./compte/mon-compte').then((m) => m.MonCompte),
        title: 'Mon compte · corpus-mots',
      },
      {
        path: 'mes-donnees',
        loadComponent: () => import('./compte/donnees-personnelles').then((m) => m.MesDonnees),
        title: 'Mes données · corpus-mots',
      },
      {
        path: 'administration',
        canMatch: [administrateurSeulement],
        children: [
          { path: '', pathMatch: 'full', redirectTo: 'comptes' },
          {
            path: 'comptes',
            // Chargée à la demande : formulaires et table Material restent hors du paquet initial.
            loadComponent: () => import('./administration/comptes/comptes').then((m) => m.Comptes),
            title: 'Comptes · Administration · corpus-mots',
          },
        ],
      },
    ],
  },
  { path: '**', redirectTo: '' },
];
