import { HttpContextToken } from '@angular/common/http';
import { Subject } from 'rxjs';

/**
 * Geste suivant de l'enseignant (UX-DR-13, story 3.7) : émet à chaque requête vers l'API qui modifie des données,
 * signalée par `bandeauLotInterceptor`. Simple sujet, sans Material ni service : l'intercepteur est enregistré au
 * démarrage et ne doit pas tirer le Bandeau « Annuler » (snackbar) dans le paquet initial, au bord de son budget ;
 * c'est `BandeauAnnuler` qui s'y abonne.
 */
export const ecrituresApi = new Subject<void>();

/**
 * Écriture qui n'est pas un geste de l'enseignant (marquer lues les Notifications à l'ouverture de la cloche, story
 * 3.5) : passée dans le `context` de la requête, elle ne ferme pas le Bandeau « Annuler » d'un geste en lot.
 */
export const HORS_GESTE = new HttpContextToken<boolean>(() => false);
