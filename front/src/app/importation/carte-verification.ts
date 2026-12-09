import {
  afterNextRender,
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  inject,
  Injector,
  input,
  linkedSignal,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { Api } from '../api/api';
import { choisirSensPaireImport } from '../api/fn/imports-resource/choisir-sens-paire-import';
import { corrigerPaireImport } from '../api/fn/imports-resource/corriger-paire-import';
import { fichierPaireImport } from '../api/fn/imports-resource/fichier-paire-import';
import { ImportChoixSensDto } from '../api/models/import-choix-sens-dto';
import { ImportPaireDto } from '../api/models/import-paire-dto';
import { ImportSensDetecteDto } from '../api/models/import-sens-detecte-dto';
import { BadgeTypeImage } from '../commun/badge-type-image/badge-type-image';
import { CreationSens, NouveauSens } from '../commun/creation-sens/creation-sens';
import { erreurPassagere, messageErreur } from '../commun/erreurs/message-erreur';
import { ChargementImage, ImageSecurisee } from '../commun/image-securisee/image-securisee';
import { LIBELLES_LICENCE } from '../commun/libelles-images';
import { RepereSection } from '../commun/repere-section/repere-section';
import { BasculeSelection, CaseSelection } from '../commun/selection/case-selection';
import { LONGUEUR_MAX_SAISIE } from '../preparations/longueurs-mot';

let numeroCarte = 0;

/** Mot proposé vide : texte d'aide du champ « Mot ». */
export const AUCUN_MOT_PROPOSE = 'Aucun mot proposé';

/** Libellé d'une carte dont le Mot manque (DESIGN.md › carte-verification-import). */
export const MOT_MANQUANT = 'mot manquant';

/** Libellé d'une image d'album sans Album (story 5.3) : la carte est à problème, comme « mot manquant ». */
export const ALBUM_REQUIS = "Album d'origine requis";

/**
 * Libellé d'un Sens : libellé, puis catégorie entre parenthèses si le Sens en a une (« chute (nom) », « méchant » ; le
 * Sens par défaut, sans catégorie, donne « à compléter »). Exactement la règle de `libellePuceSens` du Panneau de
 * détection, recopiée ici pour ne pas charger la Préparation dans le morceau différé de l'Import.
 */
export function libelleSensImport(sens: {
  readonly libelle: string;
  readonly categorie?: string;
}): string {
  return sens.categorie ? `${sens.libelle} (${sens.categorie})` : sens.libelle;
}

/** « « loup » », ou « sans mot » : la paire dans les noms accessibles et les messages. */
export function nomPaire(paire: ImportPaireDto): string {
  return paire.motPropose ? `« ${paire.motPropose} »` : 'sans mot';
}

interface ErreurCarte {
  readonly message: string;
  /** Renvoie la même requête, une fois ; absent pour un refus du back. */
  readonly reessayer?: () => void;
}

/**
 * Carte de vérification d'Import (stories 5.1 et 5.2 ; DESIGN.md › carte-verification-import, UX-DR-32) : miniature de
 * la paire (client généré, `taille: 'miniature'`), champ « Mot », détection, Sens, Badge de type, fichier d'origine et
 * « Écarter ».
 *
 * Le Mot se corrige dans le champ : quitter le champ, ou Entrée, envoie `corrigerPaireImport` si la valeur a changé
 * (rien pendant la frappe) ; Échap rétablit la dernière valeur enregistrée. Sous le champ, la détection rendue par le
 * back (jamais filtrée ici) : « existe déjà » ou « nouveau mot », le Sens choisi (« Sens : … » ou « Nouveau sens : … »),
 * « Sens à choisir », une puce par Sens pour un Mot à plusieurs Sens (`choisirSensPaireImport` avec `sensId`) et la
 * Création de Sens dépliée sur place (`nouveauSens`). Une paire sans Mot est une carte à problème (`error-container`,
 * « mot manquant »), sans détection ni Sens.
 *
 * Chaque réponse est émise par `modifiee`, et la page remplace la paire. Les requêtes d'une carte partent une à une :
 * une correction demandée pendant une requête attend (seule la dernière valeur est gardée) et part après ; puces et
 * Création de Sens restent désactivées pendant toute requête. À la réponse, le champ ne prend le Mot renvoyé que s'il
 * contient encore la valeur envoyée ; Échap pendant un envoi remet la valeur en cours d'envoi et abandonne l'attente.
 * Rien n'est écrit ni émis une fois la carte détruite (page quittée). Un échec s'annonce sous la carte
 * (`role="alert"`) ; une erreur passagère propose « Réessayer », seul moyen de renvoyer la valeur en échec (quitter le
 * champ ne la renvoie pas), et une nouvelle frappe remplace la tentative.
 *
 * « Écarter » émet `ecarter` une fois la requête en cours (et la correction en attente) terminée : la page écarte la
 * paire, sans confirmation, avec un Bandeau « Annuler ».
 *
 * Lot (story 5.3) : la Case de sélection, première de la carte dans l'ordre de tabulation (« Sélectionner la paire
 * « loup » »), émet `basculer` (Maj+clic : plage) ; la page tient la sélection (`cochee`, `figee`, `selectionActive`).
 * Sous le Mot, la ligne de classement (Album · Module, Thèmes, Sections, source, licence) n'affiche que ce qui est
 * renseigné. Une image d'album sans Album (`albumRequis`) est une carte à problème « Album d'origine requis ».
 */
@Component({
  selector: 'app-carte-verification',
  imports: [
    BadgeTypeImage,
    CaseSelection,
    CreationSens,
    ImageSecurisee,
    MatButtonModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    RepereSection,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './carte-verification.scss',
  host: {
    '[class.carte-verification--selection-active]': 'selectionActive()',
  },
  template: `
    <article
      class="carte-verification"
      [class.carte-verification--probleme]="paire().motManquant || paire().albumRequis"
      [class.carte-verification--selectionnee]="cochee()"
      [attr.aria-labelledby]="idNom"
      [attr.aria-describedby]="idsProblemes()"
    >
      <app-case-selection
        class="carte-verification__case"
        [nom]="'Sélectionner la paire ' + nomPaire()"
        [cochee]="cochee()"
        [figee]="figee()"
        (basculer)="basculer.emit($event)"
      />
      <span [id]="idNom" class="cm-visuellement-masque">{{ nomCarte() }}</span>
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
      @if (paire().motManquant) {
        <p class="carte-verification__probleme" [id]="idNom + '-mot-manquant'">
          <mat-icon class="carte-verification__alerte" svgIcon="alerte" aria-hidden="true" />
          {{ motManquant }}
        </p>
      }
      @if (paire().albumRequis) {
        <p
          class="carte-verification__probleme carte-verification__album-requis"
          [id]="idNom + '-album-requis'"
        >
          <mat-icon class="carte-verification__alerte" svgIcon="alerte" aria-hidden="true" />
          {{ albumRequis }}
        </p>
      }
      <mat-form-field class="carte-verification__champ" subscriptSizing="dynamic">
        <mat-label>Mot</mat-label>
        <input
          matInput
          class="carte-verification__mot"
          type="text"
          autocomplete="off"
          [attr.aria-label]="nomChamp()"
          [maxLength]="longueurMax"
          [placeholder]="aucunMot"
          [value]="saisie()"
          (input)="taper($event)"
          (blur)="enregistrer()"
          (keydown.enter)="entree($event)"
          (keydown.escape)="echap($event)"
        />
      </mat-form-field>
      @if (classementRenseigne()) {
        <ul
          class="carte-verification__classement"
          [attr.aria-label]="'Classement de ' + nomPaire()"
        >
          @if (ligneAlbum(); as album) {
            <li class="carte-verification__album">
              @if (album.titre; as titre) {
                <span class="cm-visuellement-masque">Album : </span><cite>{{ titre }}</cite>
              }
              @if (album.titre && album.module) {
                <span aria-hidden="true"> · </span>
              }
              @if (album.module; as module) {
                <span class="cm-visuellement-masque">{{
                  album.titre ? ', module : ' : 'Module : '
                }}</span
                >{{ module }}
              }
            </li>
          }
          @if (ligneThemes(); as themes) {
            <li class="carte-verification__themes">
              <span class="cm-visuellement-masque">Thèmes : </span>{{ themes }}
            </li>
          }
          @if (paire().sections.length > 0) {
            <li class="carte-verification__sections">
              @for (section of paire().sections; track section) {
                <app-repere-section [section]="section" />
              }
            </li>
          }
          @if (paire().source; as source) {
            <li class="carte-verification__source">
              <span class="cm-visuellement-masque">Source : </span>{{ source }}
            </li>
          }
          @if (libelleLicence(); as licence) {
            <li class="carte-verification__licence">
              <span class="cm-visuellement-masque">Licence : </span>{{ licence }}
            </li>
          }
        </ul>
      }
      @if (erreur(); as affichee) {
        <p class="carte-verification__erreur" role="alert">
          {{ affichee.message }}
          @if (affichee.reessayer) {
            <button
              matButton
              class="carte-verification__reessayer"
              type="button"
              [attr.aria-label]="'Réessayer pour la paire ' + nomPaire()"
              (click)="reessayer()"
            >
              Réessayer
            </button>
          }
        </p>
      }
      @if (!paire().motManquant && paire().detection; as detection) {
        <div class="carte-verification__detection" role="group" [attr.aria-label]="nomSens()">
          <p class="carte-verification__etat">
            {{ detection.motId ? 'existe déjà' : 'nouveau mot' }}
          </p>
          @if (libelleSensChoisi(); as libelle) {
            <p class="carte-verification__sens">{{ libelle }}</p>
          }
          @if (paire().sensAChoisir) {
            <p class="carte-verification__a-choisir">
              <mat-icon class="carte-verification__alerte" svgIcon="alerte" aria-hidden="true" />
              Sens à choisir
            </p>
          }
          @if (detection.sens.length > 1) {
            <div class="carte-verification__puces">
              @for (sens of detection.sens; track sens.id) {
                <button
                  type="button"
                  class="carte-verification__puce"
                  [class.carte-verification__puce--choisie]="estChoisi(sens)"
                  [attr.aria-pressed]="estChoisi(sens)"
                  [attr.aria-disabled]="enCours()"
                  (click)="choisirSens(sens)"
                >
                  @if (estChoisi(sens)) {
                    <mat-icon
                      class="carte-verification__coche"
                      svgIcon="coche"
                      aria-hidden="true"
                    />
                  }
                  {{ libelleSens(sens)
                  }}<span class="cm-visuellement-masque">, sens de {{ nomPaire() }}</span>
                </button>
              }
            </div>
          }
          <app-creation-sens
            class="carte-verification__creation-sens"
            [categorieInitiale]="categorieInitiale()"
            [desactive]="enCours()"
            [envoyer]="envoyerNouveauSens"
            (creee)="focaliserNouveauSens()"
          />
        </div>
      }
      <div class="carte-verification__pied">
        <app-badge-type-image [type]="typeImage()" />
        <button
          matButton
          class="carte-verification__ecarter"
          type="button"
          [attr.aria-label]="'Écarter la paire ' + nomPaire()"
          disabledInteractive
          [disabled]="ecartIndisponible()"
          (click)="demanderEcart()"
        >
          Écarter
        </button>
      </div>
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

  /** Paire renvoyée par le back après une correction ou un choix de Sens : la page remplace l'ancienne. */
  readonly modifiee = output<ImportPaireDto>();
  /** « Écarter » : la page écarte la paire. */
  readonly ecarter = output<void>();
  /** Vrai si la paire est sélectionnée : la case est cochée et la carte entourée. */
  readonly cochee = input(false);
  /** Vrai pendant une action en lot : la case ne bascule plus. */
  readonly figee = input(false);
  /** Vrai dès qu'une paire de la page est sélectionnée : les cases restent visibles. */
  readonly selectionActive = input(false);
  /** Vrai pendant un lot de la page : « Écarter » attend sa fin. */
  readonly ecartIndisponible = input(false);
  /** Geste sur la Case de sélection (Maj+clic : plage). */
  readonly basculer = output<BasculeSelection>();

  private readonly api = inject(Api);
  private readonly injecteur = inject(Injector);
  private readonly paireId = computed(() => this.paire().id);
  protected readonly creationSens = viewChild(CreationSens);

  protected readonly aucunMot = AUCUN_MOT_PROPOSE;
  protected readonly motManquant = MOT_MANQUANT;
  protected readonly albumRequis = ALBUM_REQUIS;
  protected readonly longueurMax = LONGUEUR_MAX_SAISIE;
  protected readonly libelleSens = libelleSensImport;
  /** Identifiant du nom accessible de la carte ; unique dans la page. */
  protected readonly idNom = `carte-verification-nom-${++numeroCarte}`;

  /**
   * Valeur du champ « Mot » ; revient au Mot enregistré quand la carte change de paire. Une saisie en cours (différente
   * du Mot enregistré) n'est jamais remplacée par une réponse (voir `corriger`) ; un champ resté au Mot enregistré
   * suit le Mot venu d'ailleurs (relecture du brouillon après un rétablissement en lot).
   */
  protected readonly saisie = linkedSignal<{ id: string; mot: string }, string>({
    source: () => ({ id: this.paireId(), mot: this.paire().motPropose }),
    computation: (source, precedent) =>
      precedent !== undefined &&
      precedent.source.id === source.id &&
      precedent.value !== precedent.source.mot
        ? precedent.value
        : source.mot,
  });
  protected readonly erreur = signal<ErreurCarte | null>(null);
  /** Vrai pendant une requête : puces et Création de Sens attendent la réponse. */
  protected readonly enCours = signal(false);

  /** Mot de la correction en cours d'envoi, s'il y en a une. */
  private correctionEnVol: string | null = null;
  /** Correction demandée pendant une requête : part à la fin de celle-ci. */
  private correctionEnAttente: string | null = null;
  /** Mot de la dernière correction en échec : quitter le champ ne le renvoie pas, seul « Réessayer » le fait. */
  private valeurEnEchec: string | null = null;
  /** « Écarter » cliqué pendant une requête : émis à la fin de celle-ci. */
  private ecartEnAttente = false;
  private detruite = false;

  constructor() {
    inject(DestroyRef).onDestroy(() => (this.detruite = true));
  }

  protected readonly nomPaire = computed(() => nomPaire(this.paire()));
  /** Type de l'Image à créer, « inconnu » par défaut. */
  protected readonly typeImage = computed(() => this.paire().typeImage || 'inconnu');
  /** Nom de la carte : le Mot enregistré, ou « mot manquant ». */
  protected readonly nomCarte = computed(() => this.paire().motPropose || MOT_MANQUANT);
  protected readonly nomChamp = computed(() =>
    this.paire().motPropose ? `Mot « ${this.paire().motPropose} »` : 'Mot, aucun mot proposé',
  );
  /** Libellés de problème de la carte (« mot manquant », « Album d'origine requis »), qui la décrivent. */
  protected readonly idsProblemes = computed(
    () =>
      [
        this.paire().motManquant ? `${this.idNom}-mot-manquant` : null,
        this.paire().albumRequis ? `${this.idNom}-album-requis` : null,
      ]
        .filter((id) => id !== null)
        .join(' ') || null,
  );
  protected readonly nomSens = computed(() => `Sens de ${this.nomPaire()}`);

  /** Album et Module de la paire (« C'est moi le plus fort · Partie 1 »), ou `null` sans l'un ni l'autre. */
  protected readonly ligneAlbum = computed(() => {
    const { album, module } = this.paire();
    return album || module ? { titre: album?.titre ?? null, module: module?.nom ?? null } : null;
  });
  /** « automne, loup », ou `null` sans Thème. */
  protected readonly ligneThemes = computed(
    () =>
      this.paire()
        .themes.map((theme) => theme.nom)
        .join(', ') || null,
  );
  protected readonly libelleLicence = computed(() => {
    const licence = this.paire().licence;
    return licence ? LIBELLES_LICENCE[licence] : null;
  });
  /** Vrai si au moins un champ de classement est renseigné : sinon, aucune ligne. */
  protected readonly classementRenseigne = computed(
    () =>
      this.ligneAlbum() !== null ||
      this.ligneThemes() !== null ||
      this.paire().sections.length > 0 ||
      !!this.paire().source ||
      this.libelleLicence() !== null,
  );

  /** « Sens : animal (nom) », « Nouveau sens : animal (nom) », ou `null` sans Sens choisi. */
  protected readonly libelleSensChoisi = computed(() => {
    const paire = this.paire();
    const choisi = paire.sensChoisi;
    if (choisi?.nouveauSens) {
      const nouveau = choisi.nouveauSens;
      return `Nouveau sens : ${libelleSensImport(nouveau)}`;
    }
    const sens = paire.detection?.sens.find((autre) => autre.id === choisi?.sensId);
    return sens ? `Sens : ${libelleSensImport(sens)}` : null;
  });

  /** Catégorie préremplie de la Création de Sens : celle du Sens choisi, sinon du premier Sens qui en a une. */
  protected readonly categorieInitiale = computed(() => {
    const paire = this.paire();
    const choisi = paire.sensChoisi;
    if (choisi?.nouveauSens) {
      return choisi.nouveauSens.categorie;
    }
    const sens = paire.detection?.sens ?? [];
    return (
      sens.find((autre) => autre.id === choisi?.sensId)?.categorie ??
      sens.find((autre) => autre.categorie)?.categorie ??
      null
    );
  });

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

  /** Création de Sens : choisit le nouveau Sens ; rejette en échec, que la Création de Sens affiche. */
  protected readonly envoyerNouveauSens = (sens: NouveauSens): Promise<void> =>
    this.envoyerSens({ nouveauSens: { libelle: sens.libelle, categorie: sens.categorie } }, true);

  /** Sens créé : le formulaire replié, « Nouveau sens » reprend le focus. */
  protected focaliserNouveauSens(): void {
    afterNextRender(() => this.creationSens()?.focus(), { injector: this.injecteur });
  }

  protected estChoisi(sens: ImportSensDetecteDto): boolean {
    return this.paire().sensChoisi?.sensId === sens.id;
  }

  /** Une frappe remplace la tentative échouée : son message et son « Réessayer » disparaissent. */
  protected taper(evenement: Event): void {
    this.saisie.set((evenement.target as HTMLInputElement).value);
    this.erreur.set(null);
    this.valeurEnEchec = null;
  }

  protected entree(evenement: Event): void {
    evenement.preventDefault();
    this.enregistrer();
  }

  /**
   * Échap : rétablit la dernière valeur enregistrée, ou celle en cours d'envoi, et abandonne la correction en attente ;
   * sans appel.
   */
  protected echap(evenement: Event): void {
    evenement.preventDefault();
    this.correctionEnAttente = null;
    this.saisie.set(this.correctionEnVol ?? this.paire().motPropose);
    this.erreur.set(null);
    this.valeurEnEchec = null;
  }

  /**
   * Sortie du champ ou Entrée : envoie la correction si la valeur diffère du Mot enregistré (ou en cours d'envoi) ;
   * pendant une requête, la met en attente. La valeur en échec ne repart que par « Réessayer ».
   */
  protected enregistrer(): void {
    const valeur = this.saisie();
    if (valeur === this.valeurEnEchec) {
      return;
    }
    if (this.enCours()) {
      this.correctionEnAttente =
        valeur === (this.correctionEnVol ?? this.paire().motPropose) ? null : valeur;
      return;
    }
    if (valeur !== this.paire().motPropose) {
      void this.corriger(valeur);
    }
  }

  protected reessayer(): void {
    const reessai = this.erreur()?.reessayer;
    this.erreur.set(null);
    this.valeurEnEchec = null;
    reessai?.();
  }

  protected choisirSens(sens: ImportSensDetecteDto): void {
    if (this.enCours() || this.estChoisi(sens)) {
      return;
    }
    void this.envoyerSens({ sensId: sens.id }, false).catch(() => undefined);
  }

  /** « Écarter » : émis tout de suite, ou à la fin de la requête en cours (le clic n'est pas perdu). */
  protected demanderEcart(): void {
    if (this.ecartIndisponible()) {
      return;
    }
    if (this.enCours()) {
      this.ecartEnAttente = true;
    } else {
      this.ecarter.emit();
    }
  }

  private async corriger(valeur: string): Promise<void> {
    if (this.enCours()) {
      this.correctionEnAttente = valeur;
      return;
    }
    this.correctionEnVol = valeur;
    this.enCours.set(true);
    this.erreur.set(null);
    this.valeurEnEchec = null;
    let motEnregistre = this.paire().motPropose;
    try {
      const paire = await this.api.invoke(corrigerPaireImport, {
        id: this.brouillonId(),
        paireId: this.paireId(),
        body: { motPropose: valeur },
      });
      if (this.detruite) {
        return;
      }
      // Le Mot change : un formulaire de Création de Sens déplié pour l'ancien Mot se replie.
      if (paire.detection?.forme !== this.paire().detection?.forme) {
        this.creationSens()?.reinitialiser();
      }
      // Une frappe faite pendant l'envoi reste dans le champ.
      if (this.saisie() === valeur) {
        this.saisie.set(paire.motPropose);
      }
      motEnregistre = paire.motPropose;
      this.modifiee.emit(paire);
    } catch (erreur) {
      if (this.detruite) {
        return;
      }
      // Une correction plus récente attend : c'est elle qui compte.
      if (this.correctionEnAttente === null) {
        // La valeur saisie reste dans le champ.
        this.valeurEnEchec = valeur;
        this.erreur.set({
          message: messageErreur(erreur),
          reessayer: erreurPassagere(erreur) ? () => void this.corriger(valeur) : undefined,
        });
      }
    } finally {
      if (!this.detruite) {
        this.terminer(motEnregistre);
      }
    }
  }

  /**
   * Choix d'un Sens existant ou nouveau. Pour la Création de Sens (`rejeter`), tout échec est renvoyé tel quel et
   * affiché par elle ; pour une puce, il s'affiche sous la carte.
   */
  private async envoyerSens(body: ImportChoixSensDto, rejeter: boolean): Promise<void> {
    if (this.enCours()) {
      // Création de Sens désactivée pendant une requête : ce cas ne se produit pas, mais il ne passe pas pour un succès.
      if (rejeter) {
        throw new Error('Une requête de la carte est déjà en cours.');
      }
      return;
    }
    this.enCours.set(true);
    this.erreur.set(null);
    let motEnregistre = this.paire().motPropose;
    try {
      const paire = await this.api.invoke(choisirSensPaireImport, {
        id: this.brouillonId(),
        paireId: this.paireId(),
        body,
      });
      if (!this.detruite) {
        motEnregistre = paire.motPropose;
        this.modifiee.emit(paire);
      }
    } catch (erreur) {
      if (rejeter) {
        throw erreur;
      }
      if (!this.detruite) {
        this.erreur.set({
          message: messageErreur(erreur),
          reessayer: erreurPassagere(erreur) ? () => void this.envoyerSens(body, false) : undefined,
        });
      }
    } finally {
      if (!this.detruite) {
        this.terminer(motEnregistre);
      }
    }
  }

  /** Fin d'une requête : la correction en attente part, sinon l'écart demandé est émis. */
  private terminer(motEnregistre: string): void {
    this.correctionEnVol = null;
    this.enCours.set(false);
    const attente = this.correctionEnAttente;
    this.correctionEnAttente = null;
    if (attente !== null && attente !== motEnregistre) {
      void this.corriger(attente);
      return;
    }
    if (this.ecartEnAttente) {
      this.ecartEnAttente = false;
      this.ecarter.emit();
    }
  }
}
