import { LiveAnnouncer } from '@angular/cdk/a11y';
import { HttpErrorResponse } from '@angular/common/http';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  effect,
  inject,
  input,
  signal,
  untracked,
} from '@angular/core';
import { RouterLink } from '@angular/router';
import { Api } from '../../api/api';
import { apercuFiche } from '../../api/fn/fiches-resource/apercu-fiche';
import { ApercuFicheResultatDto } from '../../api/models/apercu-fiche-resultat-dto';
import { CarteFicheDto } from '../../api/models/carte-fiche-dto';
import { BandeauErreur } from '../../commun/bandeau-erreur/bandeau-erreur';
import { erreurPassagere, messageErreur } from '../../commun/erreurs/message-erreur';
import { Squelette } from '../../commun/squelette/squelette';
import { ApercuFiche } from './apercu-fiche';
import { ECRITURES_PAR_DEFAUT, EcritureFiche } from './ecritures-fiche';
import { ReglagesFiche, SelectionMotFiche, TriFiche } from './reglages-fiche';

/** Page ouverte sans Préparation (paramètre `preparation` absent). */
export const MESSAGE_PREPARATION_ABSENTE =
  "Aucune préparation n'est indiquée. Ouvrez la génération de fiche depuis une préparation.";

/** Annonce d'un Mot retiré de la Fiche : « « loup » retiré de la fiche. ». */
export function annonceRetrait(forme: string): string {
  return `« ${forme} » retiré de la fiche.`;
}

/** Annonce d'un Mot remis dans la Fiche : « « loup » remis dans la fiche. ». */
export function annonceRetablissement(forme: string): string {
  return `« ${forme} » remis dans la fiche.`;
}

/** Aperçu reçu, avec le nombre de cartes par page qui l'a calculé (la grille suit l'Aperçu affiché). */
interface ApercuAffiche {
  resultat: ApercuFicheResultatDto;
  cartesParPage: number;
}

/** Erreur affichée : message, et « Réessayer » pour une erreur passagère. */
interface ErreurAffichee {
  message: string;
  reessayable: boolean;
}

/**
 * Génération de Fiche (story 4.1, FR-26, FR-27, UX-DR-33) : ouverte depuis une Préparation
 * (`/fiches/generer?preparation=<id>`), Réglages à gauche et Aperçu à droite. Chaque changement de tri, de cartes par
 * page ou de sélection relance `apercuFiche` ; l'Aperçu précédent reste affiché pendant la requête (`aria-busy`), un
 * squelette au premier chargement. Écritures et article changent les lignes des cartes sans requête. Retraits et
 * rétablissements sont annoncés aussitôt. Le titre modifié ne s'affiche que dans l'Aperçu : rien n'est enregistré. Le
 * compteur `derniereLecture` écarte les réponses périmées, et la page quittée n'écrit ni n'annonce plus rien.
 */
@Component({
  selector: 'app-generation-fiche',
  imports: [ApercuFiche, BandeauErreur, ReglagesFiche, RouterLink, Squelette],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrls: ['../../commun/page-rubrique.scss', './generation-fiche.scss'],
  template: `
    <div class="page">
      <div class="generation__entete">
        @if (lienPreparation(); as id) {
          <a class="generation__retour" [routerLink]="['/preparations', id]">
            Retour à la préparation
          </a>
        }
        <h1 class="page__titre">Générer une fiche</h1>
      </div>
      @if (erreur(); as affichee) {
        <app-bandeau-erreur
          [message]="affichee.message"
          [reessayable]="affichee.reessayable"
          (reessayer)="charger()"
          (fermer)="fermerErreur()"
        />
      }
      @if (introuvable()) {
        <a class="generation__retour" routerLink="/preparations">Retour aux préparations</a>
      }
      @if (apercu(); as affiche) {
        <div class="generation">
          <app-reglages-fiche
            class="generation__reglages"
            [(titre)]="titre"
            [(tri)]="tri"
            [(cartesParPage)]="cartesParPage"
            [(ecritures)]="ecritures"
            [(afficherArticle)]="afficherArticle"
            [mots]="mots()"
            (selectionChange)="choisirMot($event)"
          />
          <app-apercu-fiche
            class="generation__apercu"
            [titre]="titre()"
            [pages]="affiche.resultat.pages"
            [cartesParPage]="affiche.cartesParPage"
            [motsExclus]="motsExclus()"
            [ecritures]="ecritures()"
            [afficherArticle]="afficherArticle()"
            [occupe]="chargement()"
            (retirer)="retirer($event)"
          />
        </div>
      } @else if (chargement()) {
        <app-squelette forme="carte" [nombre]="2" />
      }
    </div>
  `,
})
export class GenerationFiche {
  private readonly api = inject(Api);
  private readonly annonceur = inject(LiveAnnouncer);

  /** Préparation source, du paramètre de requête `preparation`. */
  readonly preparation = input<string>();

  protected readonly titre = signal('');
  protected readonly tri = signal<TriFiche>('saisie');
  protected readonly cartesParPage = signal(4);
  /**
   * Écritures et article (story 4.2) : appliqués à l'Aperçu affiché, sans le relancer ni partir au back (4.3 les
   * ajoutera au contrat). Ni l'`effect` ni `charger()` ne les lisent ; « Réessayer » les conserve.
   */
  protected readonly ecritures = signal<readonly EcritureFiche[]>(ECRITURES_PAR_DEFAUT);
  protected readonly afficherArticle = signal(false);
  /** Mots retirés de la Fiche, dans l'ordre des retraits. */
  protected readonly motsExclus = signal<readonly string[]>([]);

  protected readonly apercu = signal<ApercuAffiche | null>(null);
  protected readonly chargement = signal(false);
  protected readonly erreur = signal<ErreurAffichee | null>(null);
  /**
   * Préparation absente ou introuvable (404) : lien « Retour aux préparations » à la place de « Retour à la
   * préparation ». Fermer le Bandeau n'y change rien ; seul un Aperçu reçu l'efface.
   */
  protected readonly introuvable = signal(false);

  /** Préparation du lien « Retour à la préparation » : aucune si elle est absente ou introuvable. */
  protected readonly lienPreparation = computed(() =>
    this.introuvable() ? undefined : this.preparation(),
  );

  /** Mots de la Préparation, cochés selon la sélection courante (avant même la réponse du nouvel Aperçu). */
  protected readonly mots = computed(() => {
    const exclus = new Set(this.motsExclus());
    return (this.apercu()?.resultat.mots ?? []).map((mot) => ({
      ...mot,
      selectionne: !exclus.has(mot.motPreparationId),
    }));
  });

  /** Numéro de la dernière lecture lancée : la réponse d'une lecture dépassée n'écrit rien. */
  private derniereLecture = 0;
  /** Le titre n'est prérempli qu'une fois, avec celui du premier Aperçu reçu. */
  private titrePrerempli = false;
  private detruite = false;

  constructor() {
    inject(DestroyRef).onDestroy(() => {
      this.detruite = true;
      this.derniereLecture++;
    });
    effect(() => {
      this.preparation();
      this.tri();
      this.cartesParPage();
      this.motsExclus();
      untracked(() => void this.charger());
    });
  }

  /** Demande l'Aperçu avec les réglages courants (aussi « Réessayer »). */
  async charger(): Promise<void> {
    const preparationId = this.preparation();
    const lecture = ++this.derniereLecture;
    if (!preparationId) {
      this.chargement.set(false);
      this.erreur.set({ message: MESSAGE_PREPARATION_ABSENTE, reessayable: false });
      this.introuvable.set(true);
      return;
    }
    const cartesParPage = this.cartesParPage();
    this.chargement.set(true);
    try {
      const resultat = await this.api.invoke(apercuFiche, {
        body: {
          preparationId,
          tri: this.tri(),
          cartesParPage,
          motsExclus: [...this.motsExclus()],
        },
      });
      if (lecture !== this.derniereLecture) {
        return;
      }
      if (!this.titrePrerempli) {
        this.titrePrerempli = true;
        this.titre.set(resultat.titre);
      }
      this.apercu.set({ resultat, cartesParPage });
      this.erreur.set(null);
      this.introuvable.set(false);
      this.chargement.set(false);
    } catch (erreur) {
      if (lecture !== this.derniereLecture || this.detruite) {
        return;
      }
      this.chargement.set(false);
      this.erreur.set({
        message: messageErreur(erreur),
        reessayable: erreurPassagere(erreur),
      });
      if (erreur instanceof HttpErrorResponse && erreur.status === 404) {
        this.introuvable.set(true);
      }
    }
  }

  /**
   * « Fermer » du Bandeau : sans Aperçu reçu (et Préparation trouvée), le Bandeau reste, pour que « Réessayer » demeure
   * la seule issue ; le lien « Retour aux préparations » d'une Préparation introuvable reste après la fermeture.
   */
  protected fermerErreur(): void {
    if (this.apercu() === null && !this.introuvable()) {
      return;
    }
    this.erreur.set(null);
  }

  /** Bouton « Retirer « loup » de la fiche » d'une carte : un Mot déjà retiré ne l'est pas deux fois. */
  protected retirer(carte: CarteFicheDto): void {
    this.choisirMot({ motPreparationId: carte.motPreparationId, selectionne: false }, carte.forme);
  }

  /** Case d'un Mot cochée (rétabli) ou décochée (retiré) : annoncé aussitôt, la case montrant déjà le changement. */
  protected choisirMot(choix: SelectionMotFiche, forme?: string): void {
    const exclus = this.motsExclus();
    const dejaExclu = exclus.includes(choix.motPreparationId);
    if (choix.selectionne !== dejaExclu) {
      return;
    }
    const nom =
      forme ??
      this.apercu()?.resultat.mots.find((mot) => mot.motPreparationId === choix.motPreparationId)
        ?.forme ??
      '';
    this.motsExclus.set(
      choix.selectionne
        ? exclus.filter((id) => id !== choix.motPreparationId)
        : [...exclus, choix.motPreparationId],
    );
    void this.annonceur.announce(
      choix.selectionne ? annonceRetablissement(nom) : annonceRetrait(nom),
      'polite',
    );
  }
}
