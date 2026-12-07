import {
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  inject,
  signal,
} from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { Params, Router, RouterLink } from '@angular/router';
import { Api } from '../api/api';
import { historiqueFiches } from '../api/fn/fiches-resource/historique-fiches';
import { FicheHistoriqueDto } from '../api/models/fiche-historique-dto';
import { BandeauErreur } from '../commun/bandeau-erreur/bandeau-erreur';
import { messageErreur } from '../commun/erreurs/message-erreur';
import { EtatVide } from '../commun/etat-vide/etat-vide';
import { Squelette } from '../commun/squelette/squelette';
import {
  libelleDateFiche,
  libelleModele,
  libelleSource,
  parametresSource,
  SOURCE_SUPPRIMEE,
  titreFiche,
} from './source-fiche';

/** Ligne d'historique affichée : la Fiche et ses libellés. */
interface LigneHistorique {
  readonly fiche: FicheHistoriqueDto;
  readonly titre: string;
  readonly modele: string;
  readonly source: string;
  readonly date: string;
  /** Paramètres d'adresse de « Refaire » ; `null` : source supprimée ou inutilisable, « Refaire » indisponible. */
  readonly parametres: Params | null;
  /** Identifiant de la phrase « Source supprimée », liée à « Refaire » par `aria-describedby`. */
  readonly idIndisponible: string;
}

/**
 * Rubrique Fiches (stories 4.6 et 4.7, FR-29, UX-DR-33) : historique des 50 dernières Fiches exportées, la plus récente
 * d'abord, en Lignes (titre, Modèle, source, date, bouton tonal « Refaire »), sous le bouton « Fiche thématique ».
 * Squelette de liste pendant la lecture, Bandeau d'erreur avec « Réessayer » en échec ; sans Fiche, l'État vide avec
 * « Fiche thématique ». « Refaire » ouvre la Génération de Fiche sur la source de la Fiche et `fiche=<id>` ; il est
 * indisponible quand la source a été supprimée ou est inutilisable. Une seule navigation à la fois ; la page quittée n'écrit plus rien.
 */
@Component({
  selector: 'app-fiches',
  imports: [BandeauErreur, EtatVide, MatButtonModule, RouterLink, Squelette],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrls: ['../commun/page-rubrique.scss', './fiches.scss'],
  template: `
    <div class="page">
      <h1 class="page__titre">Fiches</h1>
      @if (erreur(); as message) {
        <app-bandeau-erreur [message]="message" (reessayer)="charger()" (fermer)="fermerErreur()" />
      }
      @if (lignes(); as liste) {
        @if (liste.length === 0) {
          <app-etat-vide icone="fiche" phrase="Pas encore de fiche.">
            <a matButton="filled" routerLink="/fiches/generer" [queryParams]="thematique">
              Fiche thématique
            </a>
          </app-etat-vide>
        } @else {
          <div class="fiches__actions">
            <a matButton="filled" routerLink="/fiches/generer" [queryParams]="thematique">
              Fiche thématique
            </a>
          </div>
          <ul class="historique" aria-label="Historique des fiches">
            @for (ligne of liste; track ligne.fiche.id) {
              <li class="ligne">
                <span class="ligne__corps">
                  <span class="ligne__titre">{{ ligne.titre }}</span>
                  <span class="ligne__meta">
                    <span>{{ ligne.modele }}</span> · <span>{{ ligne.source }}</span> ·
                    <span>{{ ligne.date }}</span>
                    @if (ligne.parametres === null) {
                      ·
                      <span class="ligne__indisponible" [id]="ligne.idIndisponible">{{
                        sourceSupprimee
                      }}</span>
                    }
                  </span>
                </span>
                <button
                  matButton="tonal"
                  class="ligne__refaire"
                  type="button"
                  disabledInteractive
                  [disabled]="ligne.parametres === null"
                  [attr.aria-label]="'Refaire ' + ligne.titre + ', ' + ligne.date"
                  [attr.aria-describedby]="ligne.parametres === null ? ligne.idIndisponible : null"
                  (click)="refaire(ligne)"
                >
                  Refaire
                </button>
              </li>
            }
          </ul>
        }
      } @else if (chargement()) {
        <div aria-busy="true">
          <app-squelette forme="ligne" [nombre]="3" />
        </div>
      }
    </div>
  `,
})
export class Fiches {
  private readonly api = inject(Api);
  private readonly router = inject(Router);

  protected readonly thematique = { source: 'thematique' };
  protected readonly sourceSupprimee = SOURCE_SUPPRIMEE;

  /** `null` tant qu'aucun historique n'a été reçu. */
  protected readonly fiches = signal<readonly FicheHistoriqueDto[] | null>(null);
  protected readonly chargement = signal(false);
  protected readonly erreur = signal<string | null>(null);

  protected readonly lignes = computed<readonly LigneHistorique[] | null>(
    () =>
      this.fiches()?.map((fiche) => ({
        fiche,
        titre: titreFiche(fiche),
        modele: libelleModele(fiche.modele),
        source: libelleSource(fiche.source),
        date: libelleDateFiche(fiche.exporteeLe),
        parametres: fiche.sourceDisponible ? parametresSource(fiche.source) : null,
        idIndisponible: `fiche-indisponible-${fiche.id}`,
      })) ?? null,
  );

  /** Vrai pendant la navigation de « Refaire » : un double clic ne navigue qu'une fois. */
  private navigationEnCours = false;
  /** Numéro de la dernière lecture : la réponse d'une lecture dépassée (« Réessayer » répété) n'écrit rien. */
  private derniereLecture = 0;
  private detruite = false;

  constructor() {
    inject(DestroyRef).onDestroy(() => {
      this.detruite = true;
      this.derniereLecture++;
    });
    void this.charger();
  }

  /** Lit l'historique (aussi « Réessayer »). */
  async charger(): Promise<void> {
    const lecture = ++this.derniereLecture;
    this.chargement.set(true);
    try {
      const fiches = await this.api.invoke(historiqueFiches);
      if (lecture !== this.derniereLecture) {
        return;
      }
      this.fiches.set(fiches);
      this.erreur.set(null);
      this.chargement.set(false);
    } catch (erreur) {
      if (lecture !== this.derniereLecture) {
        return;
      }
      this.erreur.set(messageErreur(erreur));
      this.chargement.set(false);
    }
  }

  /** « Fermer » du Bandeau : sans historique reçu, le Bandeau reste, pour que « Réessayer » demeure une issue. */
  protected fermerErreur(): void {
    if (this.fiches() !== null) {
      this.erreur.set(null);
    }
  }

  /**
   * « Refaire » : la Génération de Fiche sur la source de la Fiche et `fiche=<id>`. Indisponible (le bouton
   * `disabledInteractive` reçoit encore le clic) quand la source a été supprimée ; une seule navigation à la fois, et
   * une navigation refusée ou en échec permet de recommencer.
   */
  protected refaire(ligne: LigneHistorique): void {
    if (this.navigationEnCours || ligne.parametres === null) {
      return;
    }
    this.navigationEnCours = true;
    void this.router
      .navigate(['/fiches/generer'], {
        queryParams: { ...ligne.parametres, fiche: ligne.fiche.id },
      })
      .catch(() => false)
      .finally(() => (this.navigationEnCours = false));
  }
}
