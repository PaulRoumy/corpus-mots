package fr.corpusmots.fiches.service;

import static fr.corpusmots.fiches.service.MiseEnFormeFiche.LEGENDE_IMAGE_SUPPRIMEE;
import static fr.corpusmots.fiches.service.MiseEnFormeFiche.POLICE_SCRIPT;
import static fr.corpusmots.fiches.service.MiseEnFormeFiche.dimensions;
import static fr.corpusmots.fiches.service.MiseEnFormeFiche.nettoyer;
import static fr.corpusmots.fiches.service.MiseEnFormeFiche.police;
import static fr.corpusmots.fiches.service.MiseEnFormeFiche.policesIntegrees;

import fr.corpusmots.fiches.service.MiseEnFormeFiche.PoliceIntegree;
import fr.corpusmots.vocabulaire.service.FichierImageVue;
import fr.corpusmots.vocabulaire.service.ImageVue;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.geom.Rectangle2D;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.apache.poi.common.usermodel.fonts.FontCharset;
import org.apache.poi.common.usermodel.fonts.FontFamily;
import org.apache.poi.common.usermodel.fonts.FontPitch;
import org.apache.poi.sl.usermodel.Insets2D;
import org.apache.poi.sl.usermodel.PictureData.PictureType;
import org.apache.poi.sl.usermodel.TextParagraph.TextAlign;
import org.apache.poi.sl.usermodel.TextShape.TextAutofit;
import org.apache.poi.sl.usermodel.VerticalAlignment;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFAutoShape;
import org.apache.poi.xslf.usermodel.XSLFFontInfo;
import org.apache.poi.xslf.usermodel.XSLFPictureData;
import org.apache.poi.xslf.usermodel.XSLFPictureShape;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.apache.poi.xslf.usermodel.XSLFTextBox;
import org.apache.poi.xslf.usermodel.XSLFTextParagraph;
import org.apache.poi.xslf.usermodel.XSLFTextRun;
import org.apache.poi.xslf.usermodel.XSLFTextShape;

/**
 * Export PowerPoint d'une Fiche de cartes (story 4.4, AD-12) par Apache POI (XSLF) : un .pptx éditable, généré en
 * mémoire et jamais stocké. Diapositives 16:9 (33,867 × 19,05 cm) : une diapositive de titre s'il y a un titre, puis
 * une diapositive par carte dans l'ordre de l'Aperçu (le nombre de cartes par page est sans effet), puis une diapositive
 * finale « Crédits » ({@link CreditsFiche}, « Aucune mention. » si la liste est vide). Chaque carte : l'Image (fichier
 * {@code GRANDE}, proportions gardées, jamais agrandie au-delà de sa taille native) en haut, puis une zone de texte par
 * Écriture, dans la police et au texte de l'Aperçu ({@link EcrituresFiche}). Le cadre vide est un rectangle bordé,
 * légendé « image supprimée » pour une Image supprimée.
 *
 * <p>Liste illustrée (story 4.5) : même diapositive de titre et même diapositive de crédits, mais une diapositive par
 * page de l'Aperçu ({@value Fiches#LIGNES_PAR_PAGE_LISTE} Mots au plus), en 2 colonnes de
 * {@value #LIGNES_PAR_COLONNE_LISTE} lignes remplies l'une après l'autre. Dans une ligne, l'Image (ou le cadre vide)
 * occupe un carré de la hauteur de la ligne, suivi d'une zone de texte par Écriture, alignée à gauche. La taille du
 * texte suit la règle de {@link #tailleLigne}, rapportée à la hauteur et à la largeur de texte d'une ligne.
 *
 * <p>Fiche d'activité (story 4.5) : même diapositive de titre et même diapositive de crédits, et une diapositive par
 * page de l'Aperçu. En haut, une zone de texte bordée sur toute la largeur utile, haute de {@value #PART_CONSIGNE} de
 * la hauteur utile, porte la consigne en Andika, alignée à gauche (vide si la consigne l'est), de
 * {@value #TAILLE_CONSIGNE} pt au plus, réduite ({@value #TAILLE_CONSIGNE_MIN} pt au moins) pour que ses lignes
 * estimées tiennent dans la boîte ({@link #tailleConsigne}) ; dessous, les cartes de la page en grille selon le
 * nombre de cartes par page (1 : 1×1, 2 : 2×1, 4 : 2×2, 6 : 3×2, 8 : 4×2, colonnes × rangées), remplie rangée par
 * rangée. Cette grille est propre à la diapositive 16:9 : la page A4 de {@link ExportWord}, que reprend l'Aperçu, garde
 * la grille des cartes (1 colonne jusqu'à 2 cartes par page, 2 colonnes au-delà). Dans chaque cellule, l'Image (ou le
 * cadre vide) occupe un carré, suivi des Écritures centrées ; la taille du texte suit la règle de {@link #tailleLigne}, rapportée
 * à {@value #PART_TEXTE_ACTIVITE} de la hauteur et à la largeur d'une cellule, la même pour toute la Fiche.
 *
 * <p>Planche de catégorisation (story 4.5) : même diapositive de titre et même diapositive de crédits (celles de toutes
 * les Images de la planche), et une diapositive par page de l'Aperçu : {@value Fiches#LIGNES_PAR_PAGE_PLANCHE} rangées
 * de même hauteur sur la hauteur utile. Dans une rangée, la colonne du Mot (une zone de texte par Écriture, alignée à
 * gauche, centrées ensemble verticalement), puis {@value Fiches#IMAGES_PAR_RANGEE_PLANCHE} zones d'Image carrées du
 * côté de la rangée, calées à droite, l'Image liée d'abord, sans texte dessous ; une rangée sans Image montre le cadre
 * vide dans sa première zone ; une Image au fichier illisible devient, dans sa zone, un cadre vide bordé sans légende.
 * La taille du texte suit la règle de {@link #tailleLigne}, rapportée à la hauteur d'une
 * rangée et à la largeur de la colonne du Mot, la même pour toute la Fiche.
 *
 * <p>Polices : Andika et Playwrite FR Moderne (OFL) sont intégrées par {@link XSLFFontInfo#addFontToSlideShow}, qui
 * attend une police au format EOT (Embedded OpenType, soumission W3C de 2008) : chaque TTF y est enveloppé d'un en-tête
 * EOT version 0x00020002, comme ceux qu'écrit PowerPoint, mais sans compression MTX, sans chiffrement ni sous-ensemble
 * ({@link #eot}). Arial est nommée sans être intégrée. Aucune ressource réseau.
 */
final class ExportPowerPoint {

    private static final String LANGUE = "fr-FR";
    private static final Color TRAIT = new Color(0x70, 0x70, 0x70);

    // Mesures en points : 16:9, 33,867 × 19,05 cm.
    static final int LARGEUR = 960;
    static final int HAUTEUR = 540;
    static final double MARGE = 0.6 * 72 / 2.54;
    static final double LARGEUR_UTILE = LARGEUR - 2 * MARGE;
    static final double HAUTEUR_UTILE = HAUTEUR - 2 * MARGE;
    /** Part maximale de la hauteur de la diapositive prise par les lignes d'Écriture. */
    private static final double PART_TEXTE = 0.30;
    private static final double ESPACE_IMAGE_TEXTE = 0.3 * 72 / 2.54;
    static final double INTERLIGNE = 1.2;
    private static final double CHASSE = MiseEnFormeFiche.CHASSE;
    /** Taille native d'une Image : un pixel à 96 ppp vaut 0,75 point ; une Image n'est jamais agrandie au-delà. */
    private static final double POINTS_PAR_PIXEL = 0.75;

    private static final double TAILLE_LIGNE_MAX = 60;
    private static final double TAILLE_LIGNE_MIN = 12;
    private static final double TAILLE_LEGENDE = 24;
    private static final double TAILLE_LEGENDE_LISTE = 12;

    /** Lignes d'une colonne de liste illustrée : 2 colonnes de 4 font les 8 lignes d'une page. */
    static final int LIGNES_PAR_COLONNE_LISTE = 4;
    /** Espace entre deux lignes, entre les deux colonnes, et entre l'Image et ses Écritures dans une liste. */
    private static final double ESPACE_LISTE = ESPACE_IMAGE_TEXTE;
    private static final double LARGEUR_COLONNE_LISTE = (LARGEUR_UTILE - ESPACE_LISTE) / 2;
    static final double HAUTEUR_LIGNE_LISTE = (HAUTEUR_UTILE - (LIGNES_PAR_COLONNE_LISTE - 1) * ESPACE_LISTE)
            / LIGNES_PAR_COLONNE_LISTE;
    static final double LARGEUR_TEXTE_LISTE = LARGEUR_COLONNE_LISTE - HAUTEUR_LIGNE_LISTE - ESPACE_LISTE;
    /** Rangées d'une planche, de même hauteur sur la hauteur utile, séparées de {@link #ESPACE_LISTE}. */
    static final double HAUTEUR_RANGEE_PLANCHE = (HAUTEUR_UTILE - (Fiches.LIGNES_PAR_PAGE_PLANCHE - 1) * ESPACE_LISTE)
            / Fiches.LIGNES_PAR_PAGE_PLANCHE;
    /** Côté des zones d'Image carrées d'une planche : la hauteur d'une rangée. */
    static final double COTE_IMAGE_PLANCHE = HAUTEUR_RANGEE_PLANCHE;
    /** Colonne du Mot d'une planche : ce que laissent les zones d'Image, chacune précédée d'un espace. */
    static final double LARGEUR_MOT_PLANCHE = LARGEUR_UTILE
            - Fiches.IMAGES_PAR_RANGEE_PLANCHE * (COTE_IMAGE_PLANCHE + ESPACE_LISTE);
    /** Part de la hauteur utile prise par la boîte de la consigne d'une fiche d'activité. */
    static final double PART_CONSIGNE = 0.20;
    static final double HAUTEUR_CONSIGNE = HAUTEUR_UTILE * PART_CONSIGNE;
    static final double TAILLE_CONSIGNE = 20;
    static final double TAILLE_CONSIGNE_MIN = 12;
    /** Retrait du texte de la consigne dans sa boîte bordée. */
    static final double RETRAIT_CONSIGNE = 6;
    /** Haut de la grille des cartes d'une fiche d'activité, sous la boîte de la consigne. */
    static final double HAUT_GRILLE_ACTIVITE = MARGE + HAUTEUR_CONSIGNE + ESPACE_IMAGE_TEXTE;
    static final double HAUTEUR_GRILLE_ACTIVITE = HAUTEUR - MARGE - HAUT_GRILLE_ACTIVITE;
    /** Part maximale de la hauteur d'une cellule d'activité prise par les lignes d'Écriture. */
    private static final double PART_TEXTE_ACTIVITE = 0.35;
    private static final double TAILLE_TITRE = 54;
    private static final double TAILLE_TITRE_CREDITS = 32;
    private static final double TAILLE_CREDITS_MAX = 18;
    private static final double TAILLE_CREDITS_MIN = 8;
    private static final double ESPACE_APRES_MENTION = 0.4;

    static final int VERSION_EOT = 0x00020002;

    static final String TITRE_CREDITS = "Crédits";
    static final String AUCUNE_MENTION = "Aucune mention.";

    private ExportPowerPoint() {
    }

    /** Ce que l'export écrit, déjà composé et lu par le service. */
    record Contenu(String titre, ModeleFiche modele, List<PageFicheVue> pages, List<EcritureFiche> ecritures,
            boolean afficherArticle, Map<UUID, FichierImageVue> fichiers, List<String> credits, int cartesParPage,
            String consigne) {
    }

    /** Octets du .pptx de cette Fiche. */
    static byte[] generer(Contenu contenu) {
        try (XMLSlideShow presentation = new XMLSlideShow()) {
            presentation.setPageSize(new Dimension(LARGEUR, HAUTEUR));
            if (!contenu.titre().isEmpty()) {
                diapositiveTitre(presentation.createSlide(), contenu.titre());
            }
            List<CarteFicheVue> cartes = contenu.pages().stream().flatMap(page -> page.cartes().stream()).toList();
            if (contenu.modele() == ModeleFiche.LISTE) {
                double tailleLigne = tailleLigne(cartes, contenu, HAUTEUR_LIGNE_LISTE, LARGEUR_TEXTE_LISTE);
                for (PageFicheVue page : contenu.pages()) {
                    diapositiveListe(presentation, page, contenu, tailleLigne);
                }
            } else if (contenu.modele() == ModeleFiche.PLANCHE) {
                double tailleLigne = tailleLigne(cartes, contenu, HAUTEUR_RANGEE_PLANCHE, LARGEUR_MOT_PLANCHE);
                for (PageFicheVue page : contenu.pages()) {
                    diapositivePlanche(presentation, page, contenu, tailleLigne);
                }
            } else if (contenu.modele() == ModeleFiche.ACTIVITE) {
                GrilleActivite grille = GrilleActivite.de(contenu.cartesParPage());
                double tailleLigne = tailleLigne(cartes, contenu,
                        grille.hauteurCellule() * PART_TEXTE_ACTIVITE, grille.largeurCellule());
                for (PageFicheVue page : contenu.pages()) {
                    diapositiveActivite(presentation, page, contenu, grille, tailleLigne);
                }
            } else {
                double tailleLigne = tailleLigne(cartes, contenu);
                for (CarteFicheVue carte : cartes) {
                    diapositiveCarte(presentation, carte, contenu, tailleLigne);
                }
            }
            diapositiveCredits(presentation.createSlide(), contenu.credits());
            integrerPolices(presentation, contenu.ecritures());
            ByteArrayOutputStream sortie = new ByteArrayOutputStream();
            presentation.write(sortie);
            return sortie.toByteArray();
        } catch (IOException erreur) {
            throw new IllegalStateException("Export PowerPoint impossible", erreur);
        }
    }

    private static void diapositiveTitre(XSLFSlide diapositive, String titre) {
        XSLFTextBox boite = boite(diapositive, new Rectangle2D.Double(MARGE, MARGE, LARGEUR_UTILE, HAUTEUR_UTILE));
        boite.setVerticalAlignment(VerticalAlignment.MIDDLE);
        // Un titre long ou sans espace est réduit par PowerPoint plutôt que de sortir de la diapositive.
        boite.setTextAutofit(TextAutofit.NORMAL);
        texte(paragraphe(boite, TextAlign.CENTER), titre.replaceAll("[\\r\\n\\t]", " "), POLICE_SCRIPT, TAILLE_TITRE);
    }

    /**
     * Taille des lignes d'Écriture, la même pour toute la Fiche : {@value #TAILLE_LIGNE_MAX} pt au plus, réduite pour que
     * toutes les Écritures tiennent dans {@value #PART_TEXTE} de la hauteur, et pour que la ligne la plus longue tienne
     * sur la largeur (estimation prudente, plus large pour les capitales et la cursive).
     */
    static double tailleLigne(List<CarteFicheVue> cartes, Contenu contenu) {
        return tailleLigne(cartes, contenu, HAUTEUR * PART_TEXTE, LARGEUR_UTILE);
    }

    /**
     * Même règle que {@link #tailleLigne(List, Contenu)}, pour des Écritures qui doivent tenir dans {@code hauteur} et
     * sur {@code largeur} (une ligne de liste illustrée).
     */
    static double tailleLigne(List<CarteFicheVue> cartes, Contenu contenu, double hauteur, double largeur) {
        int lignes = contenu.ecritures().size();
        if (lignes == 0) {
            return TAILLE_LIGNE_MAX;
        }
        double taille = Math.min(TAILLE_LIGNE_MAX, hauteur / (lignes * INTERLIGNE));
        double plusLongue = MiseEnFormeFiche.plusLongueLigne(cartes, contenu.ecritures(), contenu.afficherArticle());
        if (plusLongue > 0) {
            taille = Math.min(taille, largeur / plusLongue);
        }
        return Math.max(TAILLE_LIGNE_MIN, Math.floor(taille));
    }

    /** Diapositive d'une carte : l'Image (ou le cadre vide) en haut, centrée, puis une zone de texte par Écriture. */
    private static void diapositiveCarte(XMLSlideShow presentation, CarteFicheVue carte, Contenu contenu,
            double tailleLigne) {
        XSLFSlide diapositive = presentation.createSlide();
        int lignes = contenu.ecritures().size();
        double hauteurLigne = tailleLigne * INTERLIGNE;
        double hauteurTexte = lignes * hauteurLigne;
        Rectangle2D zoneImage = new Rectangle2D.Double(MARGE, MARGE, LARGEUR_UTILE,
                HAUTEUR_UTILE - (lignes > 0 ? hauteurTexte + ESPACE_IMAGE_TEXTE : 0));
        image(presentation, diapositive, carte, contenu.fichiers(), zoneImage, TAILLE_LEGENDE);
        double haut = HAUTEUR - MARGE - hauteurTexte;
        for (EcritureFiche ecriture : contenu.ecritures()) {
            XSLFTextBox boite = boite(diapositive,
                    new Rectangle2D.Double(MARGE, haut, LARGEUR_UTILE, hauteurLigne));
            boite.setVerticalAlignment(VerticalAlignment.MIDDLE);
            texte(paragraphe(boite, TextAlign.CENTER),
                    EcrituresFiche.texte(carte.forme(), carte.article(), ecriture, contenu.afficherArticle()),
                    police(ecriture), tailleLigne);
            haut += hauteurLigne;
        }
    }

    /**
     * Diapositive d'une page de liste illustrée : 2 colonnes de {@value #LIGNES_PAR_COLONNE_LISTE} lignes, la colonne de
     * gauche d'abord ; dans chaque ligne, l'Image dans un carré de la hauteur de la ligne, puis une zone de texte par
     * Écriture, centrées ensemble verticalement.
     */
    private static void diapositiveListe(XMLSlideShow presentation, PageFicheVue page, Contenu contenu,
            double tailleLigne) {
        XSLFSlide diapositive = presentation.createSlide();
        double hauteurLigneTexte = tailleLigne * INTERLIGNE;
        double hauteurTexte = contenu.ecritures().size() * hauteurLigneTexte;
        for (int index = 0; index < page.cartes().size(); index++) {
            CarteFicheVue carte = page.cartes().get(index);
            double gauche = MARGE + (index / LIGNES_PAR_COLONNE_LISTE) * (LARGEUR_COLONNE_LISTE + ESPACE_LISTE);
            double haut = MARGE + (index % LIGNES_PAR_COLONNE_LISTE) * (HAUTEUR_LIGNE_LISTE + ESPACE_LISTE);
            image(presentation, diapositive, carte, contenu.fichiers(),
                    new Rectangle2D.Double(gauche, haut, HAUTEUR_LIGNE_LISTE, HAUTEUR_LIGNE_LISTE),
                    TAILLE_LEGENDE_LISTE);
            double gaucheTexte = gauche + HAUTEUR_LIGNE_LISTE + ESPACE_LISTE;
            double hautTexte = haut + (HAUTEUR_LIGNE_LISTE - hauteurTexte) / 2;
            for (EcritureFiche ecriture : contenu.ecritures()) {
                XSLFTextBox boite = boite(diapositive,
                        new Rectangle2D.Double(gaucheTexte, hautTexte, LARGEUR_TEXTE_LISTE, hauteurLigneTexte));
                boite.setVerticalAlignment(VerticalAlignment.MIDDLE);
                texte(paragraphe(boite, TextAlign.LEFT),
                        EcrituresFiche.texte(carte.forme(), carte.article(), ecriture, contenu.afficherArticle()),
                        police(ecriture), tailleLigne);
                hautTexte += hauteurLigneTexte;
            }
        }
    }

    /**
     * Diapositive d'une page de planche : une rangée par carte, le Mot à gauche dans ses Écritures, puis ses Images
     * dans des zones carrées ; une rangée sans Image montre le cadre vide de la carte dans sa première zone, et une
     * Image au fichier illisible devient, dans sa zone, un cadre vide bordé sans légende (comme pour les autres
     * Modèles). Les zones de texte du Mot sont réduites par PowerPoint plutôt que de déborder de la rangée.
     */
    private static void diapositivePlanche(XMLSlideShow presentation, PageFicheVue page, Contenu contenu,
            double tailleLigne) {
        XSLFSlide diapositive = presentation.createSlide();
        double hauteurLigneTexte = tailleLigne * INTERLIGNE;
        double hauteurTexte = contenu.ecritures().size() * hauteurLigneTexte;
        for (int index = 0; index < page.cartes().size(); index++) {
            CarteFicheVue carte = page.cartes().get(index);
            double haut = MARGE + index * (HAUTEUR_RANGEE_PLANCHE + ESPACE_LISTE);
            double hautTexte = haut + (HAUTEUR_RANGEE_PLANCHE - hauteurTexte) / 2;
            for (EcritureFiche ecriture : contenu.ecritures()) {
                XSLFTextBox boite = boite(diapositive,
                        new Rectangle2D.Double(MARGE, hautTexte, LARGEUR_MOT_PLANCHE, hauteurLigneTexte));
                boite.setVerticalAlignment(VerticalAlignment.MIDDLE);
                // Une forme trop large, même à la taille minimale, est réduite plutôt que de déborder sur la suivante.
                boite.setTextAutofit(TextAutofit.NORMAL);
                texte(paragraphe(boite, TextAlign.LEFT),
                        EcrituresFiche.texte(carte.forme(), carte.article(), ecriture, contenu.afficherArticle()),
                        police(ecriture), tailleLigne);
                hautTexte += hauteurLigneTexte;
            }
            List<ImageVue> images = carte.imagesRangee();
            for (int colonne = 0; colonne < Fiches.IMAGES_PAR_RANGEE_PLANCHE; colonne++) {
                Rectangle2D zone = new Rectangle2D.Double(
                        MARGE + LARGEUR_MOT_PLANCHE + ESPACE_LISTE + colonne * (COTE_IMAGE_PLANCHE + ESPACE_LISTE),
                        haut, COTE_IMAGE_PLANCHE, COTE_IMAGE_PLANCHE);
                if (colonne < images.size()) {
                    image(presentation, diapositive, images.get(colonne), null, contenu.fichiers(), zone,
                            TAILLE_LEGENDE_LISTE);
                } else if (colonne == 0) {
                    image(presentation, diapositive, null, carte.cadreVide(), contenu.fichiers(), zone,
                            TAILLE_LEGENDE_LISTE);
                }
            }
        }
    }

    /**
     * Grille d'une diapositive d'activité : {@code colonnes} × {@code rangees} cellules sous la boîte de la consigne,
     * séparées de {@link #ESPACE_LISTE}.
     */
    record GrilleActivite(int colonnes, int rangees) {

        static GrilleActivite de(int cartesParPage) {
            return switch (cartesParPage) {
                case 1 -> new GrilleActivite(1, 1);
                case 2 -> new GrilleActivite(2, 1);
                case 4 -> new GrilleActivite(2, 2);
                case 6 -> new GrilleActivite(3, 2);
                case 8 -> new GrilleActivite(4, 2);
                default -> throw new IllegalStateException("Nombre de cartes par page inattendu : " + cartesParPage);
            };
        }

        double largeurCellule() {
            return (LARGEUR_UTILE - (colonnes - 1) * ESPACE_LISTE) / colonnes;
        }

        double hauteurCellule() {
            return (HAUTEUR_GRILLE_ACTIVITE - (rangees - 1) * ESPACE_LISTE) / rangees;
        }

        /** Cellule de la carte de rang {@code index} dans la page, rangée par rangée. */
        Rectangle2D cellule(int index) {
            int colonne = index % colonnes;
            int rangee = index / colonnes;
            return new Rectangle2D.Double(MARGE + colonne * (largeurCellule() + ESPACE_LISTE),
                    HAUT_GRILLE_ACTIVITE + rangee * (hauteurCellule() + ESPACE_LISTE), largeurCellule(),
                    hauteurCellule());
        }
    }

    /**
     * Diapositive d'une page de fiche d'activité : la boîte bordée de la consigne en haut, puis une cellule par carte ;
     * dans chaque cellule, l'Image dans un carré puis une zone de texte par Écriture, centrées ensemble.
     */
    private static void diapositiveActivite(XMLSlideShow presentation, PageFicheVue page, Contenu contenu,
            GrilleActivite grille, double tailleLigne) {
        XSLFSlide diapositive = presentation.createSlide();
        XSLFTextBox consigne = boite(diapositive, new Rectangle2D.Double(MARGE, MARGE, LARGEUR_UTILE,
                HAUTEUR_CONSIGNE));
        consigne.setLineColor(TRAIT);
        consigne.setLineWidth(0.75);
        consigne.setInsets(new Insets2D(RETRAIT_CONSIGNE, RETRAIT_CONSIGNE, RETRAIT_CONSIGNE, RETRAIT_CONSIGNE));
        consigne.setVerticalAlignment(VerticalAlignment.TOP);
        texte(paragraphe(consigne, TextAlign.LEFT), contenu.consigne(), POLICE_SCRIPT,
                tailleConsigne(contenu.consigne()));
        double hauteurLigneTexte = tailleLigne * INTERLIGNE;
        int lignes = contenu.ecritures().size();
        double hauteurTexte = lignes * hauteurLigneTexte;
        for (int index = 0; index < page.cartes().size(); index++) {
            CarteFicheVue carte = page.cartes().get(index);
            Rectangle2D cellule = grille.cellule(index);
            double texteEtEspace = lignes > 0 ? hauteurTexte + ESPACE_IMAGE_TEXTE : 0;
            double cote = Math.max(0, Math.min(cellule.getWidth(), cellule.getHeight() - texteEtEspace));
            double haut = cellule.getY() + (cellule.getHeight() - cote - texteEtEspace) / 2;
            image(presentation, diapositive, carte, contenu.fichiers(),
                    new Rectangle2D.Double(cellule.getCenterX() - cote / 2, haut, cote, cote), TAILLE_LEGENDE_LISTE);
            double hautTexte = haut + cote + ESPACE_IMAGE_TEXTE;
            for (EcritureFiche ecriture : contenu.ecritures()) {
                XSLFTextBox boite = boite(diapositive,
                        new Rectangle2D.Double(cellule.getX(), hautTexte, cellule.getWidth(), hauteurLigneTexte));
                boite.setVerticalAlignment(VerticalAlignment.MIDDLE);
                texte(paragraphe(boite, TextAlign.CENTER),
                        EcrituresFiche.texte(carte.forme(), carte.article(), ecriture, contenu.afficherArticle()),
                        police(ecriture), tailleLigne);
                hautTexte += hauteurLigneTexte;
            }
        }
    }

    /** L'Image réduite à la zone, ou un cadre vide bordé, légendé (à {@code tailleLegende}) pour une Image supprimée. */
    private static void image(XMLSlideShow presentation, XSLFSlide diapositive, CarteFicheVue carte,
            Map<UUID, FichierImageVue> fichiers, Rectangle2D zone, double tailleLegende) {
        image(presentation, diapositive, carte.image(), carte.cadreVide(), fichiers, zone, tailleLegende);
    }

    /**
     * L'Image {@code image} réduite à la zone ou, sans Image ou si son fichier est illisible, un cadre vide bordé,
     * légendé si {@code cadreVide} est une Image supprimée.
     */
    private static void image(XMLSlideShow presentation, XSLFSlide diapositive, ImageVue image,
            CadreVideFiche cadreVide, Map<UUID, FichierImageVue> fichiers, Rectangle2D zone, double tailleLegende) {
        Optional<FichierImageVue> fichier = image == null ? Optional.empty()
                : Optional.ofNullable(fichiers.get(image.id()));
        Optional<int[]> dimensions = fichier.flatMap(lu -> dimensions(lu.octets()));
        if (fichier.isPresent() && dimensions.isPresent()
                && placerImage(presentation, diapositive, fichier.get(), dimensions.get(), zone)) {
            return;
        }
        // Cadre vide : Mot à illustrer, Image supprimée, ou fichier illisible (sans légende, comme dans l'Aperçu).
        double largeur = Math.min(zone.getWidth(), zone.getHeight() * 4 / 3);
        XSLFAutoShape cadre = diapositive.createAutoShape();
        cadre.setAnchor(new Rectangle2D.Double(zone.getCenterX() - largeur / 2, zone.getY(), largeur,
                zone.getHeight()));
        cadre.setFillColor(null);
        cadre.setLineColor(TRAIT);
        cadre.setLineWidth(0.75);
        if (cadreVide == CadreVideFiche.IMAGE_SUPPRIMEE) {
            cadre.clearText();
            cadre.setVerticalAlignment(VerticalAlignment.MIDDLE);
            XSLFTextRun legende = texte(paragraphe(cadre, TextAlign.CENTER), LEGENDE_IMAGE_SUPPRIMEE, POLICE_SCRIPT,
                    tailleLegende);
            legende.setFontColor(TRAIT);
        }
    }

    /**
     * Place l'Image, réduite pour tenir dans la zone, proportions gardées, jamais agrandie au-delà de sa taille native,
     * centrée ; faux (et rien de placé) si POI refuse le fichier : la carte devient un cadre vide sans légende.
     */
    private static boolean placerImage(XMLSlideShow presentation, XSLFSlide diapositive, FichierImageVue fichier,
            int[] dimensions, Rectangle2D zone) {
        PictureType type = switch (fichier.typeMime()) {
            case "image/png" -> PictureType.PNG;
            case "image/jpeg" -> PictureType.JPEG;
            default -> null;
        };
        if (type == null) {
            return false;
        }
        double echelle = Math.min(POINTS_PAR_PIXEL,
                Math.min(zone.getWidth() / dimensions[0], zone.getHeight() / dimensions[1]));
        double largeur = dimensions[0] * echelle;
        double hauteur = dimensions[1] * echelle;
        try {
            XSLFPictureData donnees = presentation.addPicture(fichier.octets(), type);
            XSLFPictureShape image = diapositive.createPicture(donnees);
            image.setAnchor(new Rectangle2D.Double(zone.getCenterX() - largeur / 2,
                    zone.getCenterY() - hauteur / 2, largeur, hauteur));
            return true;
        } catch (RuntimeException refus) {
            return false;
        }
    }

    /** Diapositive finale : « Crédits », puis les mentions à la suite, réduites si elles débordent. */
    private static void diapositiveCredits(XSLFSlide diapositive, List<String> credits) {
        double hauteurTitre = TAILLE_TITRE_CREDITS * INTERLIGNE;
        XSLFTextBox titre = boite(diapositive, new Rectangle2D.Double(MARGE, MARGE, LARGEUR_UTILE, hauteurTitre));
        texte(paragraphe(titre, TextAlign.LEFT), TITRE_CREDITS, POLICE_SCRIPT, TAILLE_TITRE_CREDITS);
        double haut = MARGE + hauteurTitre + ESPACE_IMAGE_TEXTE;
        double hauteur = HAUTEUR - MARGE - haut;
        XSLFTextBox boite = boite(diapositive, new Rectangle2D.Double(MARGE, haut, LARGEUR_UTILE, hauteur));
        boite.setTextAutofit(TextAutofit.NORMAL);
        List<String> mentions = credits.isEmpty() ? List.of(AUCUNE_MENTION) : credits;
        double taille = tailleCredits(mentions, hauteur);
        for (String mention : mentions) {
            XSLFTextParagraph paragraphe = paragraphe(boite, TextAlign.LEFT);
            paragraphe.setSpaceAfter(taille * ESPACE_APRES_MENTION);
            texte(paragraphe, mention, POLICE_SCRIPT, taille);
        }
    }

    /**
     * Taille de la consigne : {@value #TAILLE_CONSIGNE} pt, réduite tant que ses lignes, estimées à
     * {@link MiseEnFormeFiche#CHASSE_LARGE} em par caractère (capitales et cursive comprises), débordent de la boîte ;
     * {@value #TAILLE_CONSIGNE_MIN} pt au moins.
     */
    static double tailleConsigne(String consigne) {
        double largeur = LARGEUR_UTILE - 2 * RETRAIT_CONSIGNE;
        double hauteur = HAUTEUR_CONSIGNE - 2 * RETRAIT_CONSIGNE;
        int caracteres = consigne.codePointCount(0, consigne.length());
        for (double taille = TAILLE_CONSIGNE; taille > TAILLE_CONSIGNE_MIN; taille--) {
            int caracteresParLigne = Math.max(1, (int) (largeur / (taille * MiseEnFormeFiche.CHASSE_LARGE)));
            int lignes = Math.max(1, (caracteres + caracteresParLigne - 1) / caracteresParLigne);
            if (lignes * taille * INTERLIGNE <= hauteur) {
                return taille;
            }
        }
        return TAILLE_CONSIGNE_MIN;
    }

    /** Taille des mentions : {@value #TAILLE_CREDITS_MAX} pt, réduite tant qu'elles débordent (estimation prudente). */
    static double tailleCredits(List<String> mentions, double hauteur) {
        for (double taille = TAILLE_CREDITS_MAX; taille > TAILLE_CREDITS_MIN; taille--) {
            int caracteresParLigne = Math.max(1, (int) (LARGEUR_UTILE / (taille * CHASSE)));
            int lignes = mentions.stream().mapToInt(mention -> Math.max(1,
                    (mention.codePointCount(0, mention.length()) + caracteresParLigne - 1) / caracteresParLigne))
                    .sum();
            double requise = lignes * taille * INTERLIGNE + mentions.size() * taille * ESPACE_APRES_MENTION;
            if (requise <= hauteur) {
                return taille;
            }
        }
        return TAILLE_CREDITS_MIN;
    }

    private static XSLFTextBox boite(XSLFSlide diapositive, Rectangle2D ancre) {
        XSLFTextBox boite = diapositive.createTextBox();
        boite.clearText();
        boite.setAnchor(ancre);
        boite.setInsets(new Insets2D(0, 0, 0, 0));
        boite.setWordWrap(true);
        boite.setTextAutofit(TextAutofit.NONE);
        return boite;
    }

    /** Nouveau paragraphe à la fin de la forme (vidée à sa création par {@link #boite} ou {@link #image}). */
    private static XSLFTextParagraph paragraphe(XSLFTextShape forme, TextAlign alignement) {
        XSLFTextParagraph paragraphe = forme.addNewTextParagraph();
        paragraphe.setTextAlign(alignement);
        paragraphe.setSpaceBefore(0d);
        paragraphe.setSpaceAfter(0d);
        return paragraphe;
    }

    private static XSLFTextRun texte(XSLFTextParagraph paragraphe, String texte, String police, double taille) {
        XSLFTextRun run = paragraphe.addNewTextRun();
        run.setText(nettoyer(texte));
        run.setFontFamily(police);
        run.setFontSize(taille);
        run.getRPr(true).setLang(LANGUE);
        return run;
    }

    // --- Polices intégrées (EOT) ---

    /** Intègre Andika, et Playwrite FR Moderne seulement s'il y a des lignes cursives. */
    private static void integrerPolices(XMLSlideShow presentation, List<EcritureFiche> ecritures)
            throws IOException {
        for (PoliceIntegree police : policesIntegrees(ecritures)) {
            XSLFFontInfo info = XSLFFontInfo.addFontToSlideShow(presentation,
                    new ByteArrayInputStream(eot(police.octets())));
            info.setCharset(FontCharset.ANSI);
            info.setPitch(FontPitch.VARIABLE);
            info.setFamily(police.nom().equals(MiseEnFormeFiche.POLICE_CURSIVE) ? FontFamily.FF_SCRIPT
                    : FontFamily.FF_SWISS);
        }
        // POI demande l'enregistrement en sous-ensemble : PowerPoint ne garderait alors que les caractères déjà
        // utilisés, et un texte modifié sur un autre poste perdrait sa police. La police entière reste intégrée.
        presentation.getCTPresentation().setSaveSubsetFonts(false);
    }

    /**
     * Police TrueType enveloppée d'un en-tête EOT version 0x00020002 (W3C, « Embedded OpenType File Format », 2008),
     * sans compression MTX, sans chiffrement XOR ni sous-ensemble ({@code Flags} à 0) : les champs de l'en-tête
     * viennent des tables {@code OS/2}, {@code head} et {@code name} de la police, suivis de la police inchangée. Les
     * champs propres à la version 2.2 reprennent les valeurs qu'écrit PowerPoint : chaîne racine vide (somme de contrôle
     * {@code 0x50475342}), page de code 1252, ni signature ni police EUDC.
     */
    static byte[] eot(byte[] ttf) {
        Tables tables = Tables.de(ttf);
        int os2 = tables.decalage("OS/2");
        int head = tables.decalage("head");
        int versionOs2 = u16(ttf, os2);
        byte[] famille = utf16le(tables.nom(1));
        byte[] style = utf16le(tables.nom(2));
        byte[] version = utf16le(tables.nom(5));
        byte[] complet = utf16le(tables.nom(4));
        // En-tête fixe (80 octets), quatre noms précédés de leur bourrage et de leur taille, puis Padding5,
        // RootStringSize, RootStringCheckSum, EUDCCodePage, Padding6, SignatureSize, EUDCFlags et EUDCFontSize.
        int taille = 80 + 4 * 4 + famille.length + style.length + version.length + complet.length + 24 + ttf.length;
        ByteBuffer eot = ByteBuffer.allocate(taille).order(ByteOrder.LITTLE_ENDIAN);
        eot.putInt(taille);
        eot.putInt(ttf.length);
        eot.putInt(VERSION_EOT);
        eot.putInt(0);
        eot.put(ttf, os2 + 32, 10);
        // Charset : 0, la valeur qu'écrit PowerPoint dans ses .fntdata (la soumission W3C suggère DEFAULT_CHARSET, 1).
        eot.put((byte) 0);
        eot.put((byte) ((u16(ttf, os2 + 62) & 1) != 0 ? 1 : 0));
        eot.putInt(u16(ttf, os2 + 4));
        eot.putShort((short) u16(ttf, os2 + 8));
        eot.putShort((short) 0x504C);
        for (int index = 0; index < 4; index++) {
            eot.putInt(s32(ttf, os2 + 42 + 4 * index));
        }
        eot.putInt(versionOs2 >= 1 ? s32(ttf, os2 + 78) : 0);
        eot.putInt(versionOs2 >= 1 ? s32(ttf, os2 + 82) : 0);
        eot.putInt(s32(ttf, head + 8));
        for (int index = 0; index < 4; index++) {
            eot.putInt(0);
        }
        for (byte[] nom : List.of(famille, style, version, complet)) {
            eot.putShort((short) 0);
            eot.putShort((short) nom.length);
            eot.put(nom);
        }
        eot.putShort((short) 0);
        eot.putShort((short) 0);
        eot.putInt(0x50475342);
        eot.putInt(1252);
        eot.putShort((short) 0);
        eot.putShort((short) 0);
        eot.putInt(0);
        eot.putInt(0);
        eot.put(ttf);
        return eot.array();
    }

    private static byte[] utf16le(String texte) {
        return texte.getBytes(StandardCharsets.UTF_16LE);
    }

    private static int u16(byte[] octets, int decalage) {
        return ((octets[decalage] & 0xFF) << 8) | (octets[decalage + 1] & 0xFF);
    }

    private static int s32(byte[] octets, int decalage) {
        return (u16(octets, decalage) << 16) | u16(octets, decalage + 2);
    }

    /** Répertoire des tables d'une police TrueType. */
    private record Tables(byte[] ttf, Map<String, Integer> decalages) {

        static Tables de(byte[] ttf) {
            Map<String, Integer> decalages = new HashMap<>();
            int nombre = u16(ttf, 4);
            for (int index = 0; index < nombre; index++) {
                int entree = 12 + 16 * index;
                decalages.put(new String(ttf, entree, 4, StandardCharsets.ISO_8859_1), s32(ttf, entree + 8));
            }
            return new Tables(ttf, decalages);
        }

        int decalage(String table) {
            Integer decalage = decalages.get(table);
            if (decalage == null) {
                throw new IllegalStateException("Table absente de la police : " + table);
            }
            return decalage;
        }

        /** Nom {@code identifiant} de la table {@code name} : Windows, Unicode BMP, anglais (États-Unis) de préférence. */
        String nom(int identifiant) {
            int name = decalage("name");
            int nombre = u16(ttf, name + 2);
            int stockage = name + u16(ttf, name + 4);
            String trouve = null;
            for (int index = 0; index < nombre; index++) {
                int entree = name + 6 + 12 * index;
                if (u16(ttf, entree) != 3 || u16(ttf, entree + 2) != 1 || u16(ttf, entree + 6) != identifiant) {
                    continue;
                }
                String nom = new String(ttf, stockage + u16(ttf, entree + 10), u16(ttf, entree + 8),
                        StandardCharsets.UTF_16BE);
                if (u16(ttf, entree + 4) == 0x409) {
                    return nom;
                }
                if (trouve == null) {
                    trouve = nom;
                }
            }
            if (trouve == null) {
                throw new IllegalStateException("Nom absent de la police : " + identifiant);
            }
            return trouve;
        }
    }
}
