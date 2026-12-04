import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core';
import { CarteFicheDto } from '../../api/models/carte-fiche-dto';
import { PageFicheDto } from '../../api/models/page-fiche-dto';
import { EtatVide } from '../../commun/etat-vide/etat-vide';
import { CarteFiche } from './carte-fiche';
import { ECRITURES_PAR_DEFAUT, EcritureFiche } from './ecritures-fiche';

/** Nom accessible de la vignette de la diapositive de crédits. */
export const LIBELLE_DIAPOSITIVE_CREDITS = 'Diapositive de crédits (PowerPoint)';

/** Titre de la vignette, celui de la diapositive finale du .pptx. */
export const TITRE_DIAPOSITIVE_CREDITS = 'Crédits';

/** Vignette de la diapositive de crédits sans mention, comme la diapositive finale du .pptx. */
export const AUCUNE_MENTION = 'Aucune mention.';

/** Colonnes et rangées de la grille de cartes d'une page : 1 = 1×1, 2 = 1×2, 4 = 2×2, 6 = 2×3, 8 = 2×4. */
export function grilleCartes(cartesParPage: number): { colonnes: number; rangees: number } {
  const colonnes = cartesParPage <= 2 ? 1 : 2;
  return { colonnes, rangees: Math.max(1, Math.ceil(cartesParPage / colonnes)) };
}

/**
 * Aperçu d'une Fiche de cartes (story 4.1, UX-DR-34) : pages A4 portrait blanches, une sous l'autre, le titre en tête de
 * la première, les cartes en grille selon `cartesParPage`, les crédits en pied de chaque page (story 4.3), comme le pied
 * de page du .docx : la grille rapetisse d'autant. Sous la dernière page, la vignette 16:9 de la diapositive finale du
 * .pptx (story 4.4) : « Crédits », puis les mentions, ou « Aucune mention. ». Contrairement à la diapositive, qui reste
 * en 16:9 et réduit ses mentions (de 18 à 8 pt), la vignette garde 18 pt et s'allonge. Sans page, l'État vide
 * « Aucune image », sans vignette.
 * Entrées et sorties seulement : la page de Génération de Fiche lit l'Aperçu et applique les retraits.
 */
@Component({
  selector: 'app-apercu-fiche',
  imports: [CarteFiche, EtatVide],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './apercu-fiche.scss',
  template: `
    <section class="apercu" aria-labelledby="apercu-titre" [attr.aria-busy]="occupe()">
      <h2 id="apercu-titre" class="apercu__titre">Aperçu</h2>
      @if (pages().length === 0) {
        <app-etat-vide icone="image" phrase="Aucune image" />
      } @else {
        @for (page of pages(); track page.numero; let premiere = $first) {
          <div class="page-export" [attr.aria-label]="'Page ' + page.numero" role="group">
            <div class="page-export__contenu">
              @if (premiere && titre()) {
                <p class="page-export__titre">{{ titre() }}</p>
              }
              <div
                class="page-export__cartes"
                [style.grid-template-columns]="'repeat(' + grille().colonnes + ', minmax(0, 1fr))'"
                [style.grid-template-rows]="'repeat(' + grille().rangees + ', minmax(0, 1fr))'"
              >
                @for (carte of page.cartes; track carte.motPreparationId) {
                  <app-carte-fiche
                    [carte]="carte"
                    [retire]="exclus().has(carte.motPreparationId)"
                    [ecritures]="ecritures()"
                    [afficherArticle]="afficherArticle()"
                    (retirer)="retirer.emit($event)"
                  />
                }
              </div>
              @if (credits().length > 0) {
                <ul class="page-export__credits" aria-label="Crédits">
                  @for (mention of credits(); track $index) {
                    <li>{{ mention }}</li>
                  }
                </ul>
              }
            </div>
          </div>
        }
        <div class="diapositive-credits" role="group" [attr.aria-label]="libelleDiapositive">
          <div class="diapositive-credits__contenu">
            <p class="diapositive-credits__titre">{{ titreDiapositive }}</p>
            @if (credits().length > 0) {
              <ul class="diapositive-credits__mentions">
                @for (mention of credits(); track $index) {
                  <li>{{ mention }}</li>
                }
              </ul>
            } @else {
              <p class="diapositive-credits__mentions">{{ aucuneMention }}</p>
            }
          </div>
        </div>
      }
    </section>
  `,
})
export class ApercuFiche {
  readonly titre = input('');
  readonly pages = input.required<readonly PageFicheDto[]>();
  /** Réglage avec lequel les pages ont été calculées : il fixe la grille. */
  readonly cartesParPage = input.required<number>();
  /** Mots déjà retirés de la Fiche, dont la carte reste affichée jusqu'au nouvel Aperçu. */
  readonly motsExclus = input<readonly string[]>([]);
  /** Écritures cochées (story 4.2), appliquées sans nouvel Aperçu ; `[]` pour « Sans texte ». */
  readonly ecritures = input<readonly EcritureFiche[]>(ECRITURES_PAR_DEFAUT);
  /** « Afficher l'article », appliqué sans nouvel Aperçu. */
  readonly afficherArticle = input(false);
  /** Mentions de crédits des Images retenues (story 4.3), en lecture seule ; `[]` : aucun pied de page. */
  readonly credits = input<readonly string[]>([]);
  /** Un nouvel Aperçu est demandé : les pages affichées restent, la région est marquée occupée. */
  readonly occupe = input(false);
  readonly retirer = output<CarteFicheDto>();

  protected readonly libelleDiapositive = LIBELLE_DIAPOSITIVE_CREDITS;
  protected readonly titreDiapositive = TITRE_DIAPOSITIVE_CREDITS;
  protected readonly aucuneMention = AUCUNE_MENTION;
  protected readonly grille = computed(() => grilleCartes(this.cartesParPage()));
  protected readonly exclus = computed(() => new Set(this.motsExclus()));
}
