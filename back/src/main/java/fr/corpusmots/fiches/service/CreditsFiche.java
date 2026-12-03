package fr.corpusmots.fiches.service;

import fr.corpusmots.referentiels.service.AlbumVue;
import fr.corpusmots.vocabulaire.service.CarteIdentiteImageVue;
import fr.corpusmots.vocabulaire.service.Licence;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Composant de crédits unique d'une Fiche (FR-29, AD-12) : l'Aperçu les renvoie, l'export Word les écrit en pied de page
 * (et l'export PowerPoint sur sa diapositive finale, story 4.4). Calcul pur, à partir des Cartes d'identité des Images
 * des cartes retenues, telles que {@code vocabulaire} les montre à l'enseignant courant (AD-2).
 *
 * <p>Une mention par groupe de licence présent, dans cet ordre : ARASAAC, Mulberry, Sclera, photos personnelles,
 * Pixabay, licence autre ou inconnue, puis une mention par Album d'origine (images d'album). CC0 ne produit rien. Les
 * auteurs sont dédoublonnés et triés (ordre français). Toujours le champ {@code auteur}, jamais le nom du propriétaire
 * (AD-20). Si une Image ARASAAC ou Mulberry est présente, la phrase de partage à l'identique vient en dernier. Textes :
 * {@link TextesCredits}.
 */
public final class CreditsFiche {

    private CreditsFiche() {
    }

    /** Mentions de crédits, dans l'ordre d'affichage ; vide sans Image créditée. */
    public static List<String> mentions(Collection<CarteIdentiteImageVue> cartes) {
        Collator collator = Collator.getInstance(Locale.FRENCH);
        Map<Groupe, List<CarteIdentiteImageVue>> parGroupe = cartes.stream().filter(Objects::nonNull)
                .collect(Collectors.groupingBy(CreditsFiche::groupe, () -> new TreeMap<>(), Collectors.toList()));
        List<String> mentions = new ArrayList<>();
        parGroupe.forEach((groupe, images) -> {
            switch (groupe) {
                case ARASAAC -> mentions.add(TextesCredits.ARASAAC);
                case MULBERRY -> mentions.add(TextesCredits.mulberry(auteurs(images, collator)));
                case SCLERA -> mentions.add(TextesCredits.sclera(auteurs(images, collator)));
                case PHOTOS -> mentions.add(TextesCredits.photos(auteurs(images, collator)));
                case PIXABAY -> mentions.add(TextesCredits.pixabay(auteurs(images, collator)));
                case AUTRES -> mentions.add(TextesCredits.autres(images.stream()
                        .map(image -> TextesCredits.autreImage(auteur(image), texte(image.source())))
                        .distinct().sorted(collator).toList()));
                case ALBUMS -> albums(images, collator).forEach(album -> mentions.add(TextesCredits
                        .album(album.titre(), texte(album.auteur()), texte(album.editeur()))));
                case CC0 -> {
                    // Domaine public : aucune mention.
                }
            }
        });
        if (parGroupe.containsKey(Groupe.ARASAAC) || parGroupe.containsKey(Groupe.MULBERRY)) {
            mentions.add(TextesCredits.PARTAGE_IDENTIQUE);
        }
        return List.copyOf(mentions);
    }

    /** Groupes de licence, dans l'ordre des mentions. */
    private enum Groupe {
        ARASAAC,
        MULBERRY,
        SCLERA,
        PHOTOS,
        PIXABAY,
        AUTRES,
        ALBUMS,
        CC0
    }

    private static Groupe groupe(CarteIdentiteImageVue carte) {
        Licence licence = carte.licence();
        if (licence == null) {
            return Groupe.AUTRES;
        }
        return switch (licence) {
            case ARASAAC_CC_BY_NC_SA -> Groupe.ARASAAC;
            case MULBERRY_CC_BY_SA -> Groupe.MULBERRY;
            case SCLERA_CC_BY_NC -> Groupe.SCLERA;
            case DROITS_AUTEUR_ENSEIGNANT -> Groupe.PHOTOS;
            case PIXABAY -> Groupe.PIXABAY;
            case CC0_DOMAINE_PUBLIC -> Groupe.CC0;
            // Une image d'album sans Album connu ne perd pas sa référence : elle est créditée par son auteur et sa source.
            case USAGE_PEDAGOGIQUE_ALBUM -> carte.albumOrigine() == null ? Groupe.AUTRES : Groupe.ALBUMS;
            case AUTRE_INCONNUE -> Groupe.AUTRES;
        };
    }

    private static List<String> auteurs(List<CarteIdentiteImageVue> images, Collator collator) {
        return images.stream().map(CreditsFiche::auteur).distinct().sorted(collator).toList();
    }

    private static String auteur(CarteIdentiteImageVue image) {
        String auteur = texte(image.auteur());
        return auteur == null ? TextesCredits.AUTEUR_NON_RENSEIGNE : auteur;
    }

    /** Albums d'origine distincts, par titre (ordre français) puis identifiant. */
    private static List<AlbumVue> albums(List<CarteIdentiteImageVue> images, Collator collator) {
        return images.stream().map(CarteIdentiteImageVue::albumOrigine)
                .collect(Collectors.toMap(AlbumVue::id, Function.identity(), (premier, second) -> premier))
                .values().stream()
                .sorted(Comparator.comparing(AlbumVue::titre, collator).thenComparing(AlbumVue::id, UUID::compareTo))
                .toList();
    }

    /** Texte rogné, {@code null} s'il est absent ou vide. */
    private static String texte(String valeur) {
        if (valeur == null) {
            return null;
        }
        String rogne = valeur.strip();
        return rogne.isEmpty() ? null : rogne;
    }
}
