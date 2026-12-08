import {
  ChangeDetectionStrategy,
  Component,
  computed,
  inject,
  input,
  linkedSignal,
} from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import { Api } from '../api/api';
import { fichierPaireImport } from '../api/fn/imports-resource/fichier-paire-import';
import { ImportPaireDto } from '../api/models/import-paire-dto';
import { ChargementImage, ImageSecurisee } from '../commun/image-securisee/image-securisee';

let numeroCarte = 0;

/** Mot proposé vide : texte affiché en italique à sa place. */
export const AUCUN_MOT_PROPOSE = 'Aucun mot proposé';

/**
 * Carte de vérification d'Import (story 5.1, DESIGN.md › carte-verification-import), en lecture : miniature de la paire
 * (servie par le client généré, `taille: 'miniature'`), Mot proposé en cursive, ou « Aucun mot proposé » en italique,
 * et nom du fichier d'origine. La correction du Mot, la détection et la sélection viendront avec les stories 5.2 et 5.3.
 */
@Component({
  selector: 'app-carte-verification',
  imports: [ImageSecurisee, MatIconModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './carte-verification.scss',
  template: `
    <article class="carte-verification" [attr.aria-labelledby]="idMot">
      <span class="carte-verification__photo">
        @if (echec()) {
          <mat-icon class="carte-verification__repli" svgIcon="image" aria-hidden="true" />
          <span class="cm-visuellement-masque">{{ alternative() }}</span>
        } @else {
          <img
            class="carte-verification__image"
            [appImageSecurisee]="charger()"
            [alt]="alternative()"
            (echec)="echec.set(true)"
          />
        }
      </span>
      @if (paire().motPropose) {
        <p class="carte-verification__mot" [id]="idMot">{{ paire().motPropose }}</p>
      } @else {
        <p class="carte-verification__mot carte-verification__mot--absent" [id]="idMot">
          {{ aucunMot }}
        </p>
      }
      <p class="carte-verification__fichier">
        <span class="cm-visuellement-masque">Fichier d'origine : </span>{{ nomFichier() }}
      </p>
    </article>
  `,
})
export class CarteVerification {
  /** Brouillon d'Import qui porte la paire. */
  readonly brouillonId = input.required<string>();
  readonly paire = input.required<ImportPaireDto>();
  /** Nom du fichier d'où la paire a été extraite. */
  readonly nomFichier = input.required<string>();

  private readonly api = inject(Api);
  private readonly paireId = computed(() => this.paire().id);

  protected readonly aucunMot = AUCUN_MOT_PROPOSE;
  /** Identifiant du Mot proposé, nom accessible de la carte ; unique dans la page. */
  protected readonly idMot = `carte-verification-mot-${++numeroCarte}`;

  /** Chargement de la miniature, d'identité stable tant que la paire ne change pas. */
  protected readonly charger = computed<ChargementImage>(() => {
    const id = this.brouillonId();
    const paireId = this.paireId();
    return () => this.api.invoke(fichierPaireImport, { id, paireId, taille: 'miniature' });
  });
  /** Vrai si la miniature n'a pas pu être chargée ; revient à faux quand la paire change. */
  protected readonly echec = linkedSignal({ source: this.paireId, computation: () => false });
  /** Alternative de la miniature : le Mot proposé, ou « Image sans mot proposé ». */
  protected readonly alternative = computed(() =>
    this.paire().motPropose ? `Image de « ${this.paire().motPropose} »` : 'Image sans mot proposé',
  );
}
