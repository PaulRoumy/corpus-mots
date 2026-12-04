package fr.corpusmots.fiches.service;

import static fr.corpusmots.fiches.service.MiseEnFormeFiche.LEGENDE_IMAGE_SUPPRIMEE;
import static fr.corpusmots.fiches.service.MiseEnFormeFiche.POLICE_ARIAL;
import static fr.corpusmots.fiches.service.MiseEnFormeFiche.POLICE_SCRIPT;
import static fr.corpusmots.fiches.service.MiseEnFormeFiche.dimensions;
import static fr.corpusmots.fiches.service.MiseEnFormeFiche.nettoyer;
import static fr.corpusmots.fiches.service.MiseEnFormeFiche.police;
import static fr.corpusmots.fiches.service.MiseEnFormeFiche.policesIntegrees;

import fr.corpusmots.fiches.service.MiseEnFormeFiche.PoliceIntegree;
import fr.corpusmots.vocabulaire.service.FichierImageVue;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigInteger;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.apache.poi.common.usermodel.PictureType;
import org.apache.poi.openxml4j.exceptions.InvalidFormatException;
import org.apache.poi.openxml4j.opc.OPCPackage;
import org.apache.poi.openxml4j.opc.PackagePart;
import org.apache.poi.openxml4j.opc.PackagePartName;
import org.apache.poi.openxml4j.opc.PackageRelationship;
import org.apache.poi.openxml4j.opc.PackagingURIHelper;
import org.apache.poi.openxml4j.opc.TargetMode;
import org.apache.poi.util.Units;
import org.apache.poi.wp.usermodel.HeaderFooterType;
import org.apache.poi.xwpf.usermodel.LineSpacingRule;
import org.apache.poi.xwpf.usermodel.ParagraphAlignment;
import org.apache.poi.xwpf.usermodel.TableRowHeightRule;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFFooter;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRelation;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTBorder;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTPageMar;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTPageSz;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTSectPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTSettings;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblGrid;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblWidth;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTcBorders;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTcPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STPageOrientation;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STTblLayoutType;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STTblWidth;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STVerticalJc;

/**
 * Export Word d'une Fiche de cartes (story 4.3, AD-12) par Apache POI : un .docx éditable, généré en mémoire et jamais
 * stocké. A4 portrait, marges de 12 mm ; le titre en tête de la première page ; pour chaque page de l'Aperçu, une grille
 * de cartes (un tableau éditable) sous un saut de page. Chaque carte : l'Image (fichier {@code GRANDE}, réduit pour tenir
 * dans sa cellule, proportions gardées), puis une ligne par Écriture, dans la police et au texte de l'Aperçu
 * ({@link EcrituresFiche}). Le cadre vide est une cellule bordée, légendée « image supprimée » pour une Image supprimée.
 * Les crédits ({@link CreditsFiche}) vont en pied de page.
 *
 * <p>Liste illustrée (story 4.5) : même page, même titre, mêmes crédits ; pour chaque page de l'Aperçu, un tableau
 * éditable de {@value Fiches#LIGNES_PAR_PAGE_LISTE} rangées au plus et 2 colonnes : l'Image (réduite pour tenir dans un
 * carré de la hauteur d'une rangée) dans une colonne d'environ 30 % de la largeur, puis les Écritures, alignées à gauche
 * et centrées verticalement. Les lignes font {@value #TAILLE_LIGNE} pt, réduites (12 pt au moins) pour que toutes les
 * Écritures tiennent dans une rangée ; la même taille vaut pour toute la Fiche.
 *
 * <p>Polices (décision 2a de Paul) : Andika et Playwrite FR Moderne (OFL), lues dans {@code polices/} du classpath, sont
 * intégrées sous forme de polices TrueType masquées (ECMA-376 Partie 1, § 17.8.1 : partie {@code word/fonts/fontN.odttf},
 * 32 premiers octets combinés par XOR à une clé GUID, {@code w:embedRegular} et {@code w:fontKey} dans
 * {@code fontTable.xml}, {@code w:embedTrueTypeFonts} dans {@code settings.xml}). Arial est nommée sans être intégrée.
 * Aucune ressource réseau.
 */
final class ExportWord {

    private static final String LANGUE = "fr-FR";
    private static final String TRAIT = "707070";

    // Mesures en vingtièmes de point (twips) : 1 mm ≈ 56,7.
    private static final int LARGEUR_PAGE = 11906;
    private static final int HAUTEUR_PAGE = 16838;
    private static final int MARGE = 680;
    private static final int DISTANCE_PIED = 340;
    private static final int LARGEUR_UTILE = LARGEUR_PAGE - 2 * MARGE;
    private static final int HAUTEUR_UTILE = HAUTEUR_PAGE - 2 * MARGE;
    /** Espacement des cellules ({@code w:tblCellSpacing}) : sépare les cartes et les cadres bordés. */
    private static final int ESPACEMENT_CELLULES = 57;
    private static final int MARGE_CELLULE = 40;

    // Tailles des jetons de l'Aperçu : titre de 24 pt, lignes de 20 pt, légende de 10 pt, crédits de 8 pt, interligne 1,2.
    private static final int TAILLE_TITRE = 24;
    private static final int TAILLE_LIGNE = 20;
    private static final int TAILLE_LIGNE_MIN = 12;
    private static final int TAILLE_LEGENDE = 10;
    private static final int TAILLE_CREDITS = 8;
    private static final double INTERLIGNE = 1.2;
    private static final int HAUTEUR_LIGNE = (int) Math.ceil(TAILLE_LIGNE * INTERLIGNE * 20);
    private static final int HAUTEUR_LIGNE_CREDITS = (int) Math.ceil(TAILLE_CREDITS * 1.25 * 20);
    /** Paragraphe minuscule (1 pt) : saut de page entre deux grilles, et fin obligatoire du corps du document. */
    private static final int HAUTEUR_SEPARATEUR = 20;

    /** Place réservée en tête de page sans titre (séparateur) ; avec un titre, voir {@link #reserveTitre}. */
    private static final int RESERVE_SANS_TITRE = 200;
    /** Estimation prudente du nombre de caractères d'une ligne de titre de 24 pt sur 186 mm. */
    private static final int CARACTERES_PAR_LIGNE_TITRE = 35;
    /** Taille native d'une Image : un pixel à 96 ppp vaut 15 twips ; une Image n'est jamais agrandie au-delà. */
    private static final int TWIPS_PAR_PIXEL = 15;
    /** Marge de sécurité sous la grille : rien ne doit déborder sur une page de plus. */
    private static final int RESERVE_SECURITE = 300;
    /** Paragraphe d'une Image : l'image, plus la hauteur de ligne de son paragraphe. */
    private static final int RESERVE_PARAGRAPHE_IMAGE = 160;
    /** Estimation prudente du nombre de caractères d'une ligne de crédits de 8 pt sur 186 mm. */
    private static final int CARACTERES_PAR_LIGNE_CREDITS = 100;
    /** Part de la largeur d'une rangée de liste prise par la colonne des Images, en pour cent. */
    private static final int PART_IMAGE_LISTE = 30;
    /** Espacements d'une rangée de liste : de part et d'autre de chacune des 2 cellules, soit 3 intervalles doubles. */
    private static final int ESPACEMENTS_RANGEE_LISTE = 3 * 2 * ESPACEMENT_CELLULES;
    /** Hauteur minimale d'une rangée de liste (≈ 10,6 mm), même avec des crédits très longs. */
    private static final int HAUTEUR_MIN_RANGEE_LISTE = 600;
    /** Marge de sécurité sous les lignes d'Écriture d'une cellule, comme pour la rangée de texte des cartes. */
    private static final int RESERVE_LIGNES = 40;

    private static final String TYPE_POLICE_MASQUEE = "application/vnd.openxmlformats-officedocument.obfuscatedFont";
    private static final String TYPE_TABLE_POLICES =
            "application/vnd.openxmlformats-officedocument.wordprocessingml.fontTable+xml";
    private static final String RELATION_POLICE =
            "http://schemas.openxmlformats.org/officeDocument/2006/relationships/font";

    private ExportWord() {
    }

    /** Ce que l'export écrit, déjà composé et lu par le service. */
    record Contenu(String titre, ModeleFiche modele, List<PageFicheVue> pages, int cartesParPage,
            List<EcritureFiche> ecritures,
            boolean afficherArticle, Map<UUID, FichierImageVue> fichiers, List<String> credits) {
    }

    /** Octets du .docx de cette Fiche. */
    static byte[] generer(Contenu contenu) {
        try (XWPFDocument document = new XWPFDocument()) {
            boolean liste = contenu.modele() == ModeleFiche.LISTE;
            Mise mise = liste ? null : mise(contenu);
            MiseListe miseListe = liste ? miseListe(contenu) : null;
            XWPFFooter pied = document.createFooter(HeaderFooterType.DEFAULT);
            ecrirePied(pied, contenu.credits());
            mettreEnPage(document);
            if (!contenu.titre().isEmpty()) {
                XWPFParagraph titre = document.createParagraph();
                titre.setAlignment(ParagraphAlignment.CENTER);
                titre.setSpacingBefore(0);
                titre.setSpacingAfter(120);
                titre.setSpacingBetween(TAILLE_TITRE * INTERLIGNE, LineSpacingRule.EXACT);
                texte(titre.createRun(), contenu.titre().replaceAll("[\\r\\n\\t]", " "), POLICE_SCRIPT,
                        TAILLE_TITRE);
            }
            for (int index = 0; index < contenu.pages().size(); index++) {
                if (index > 0) {
                    separateur(document.createParagraph()).setPageBreak(true);
                }
                if (liste) {
                    liste(document, contenu, contenu.pages().get(index), miseListe);
                } else {
                    grille(document, contenu, contenu.pages().get(index), mise);
                }
            }
            // Le corps d'un document Word finit par un paragraphe : minuscule, il ne crée pas de page de plus.
            separateur(document.createParagraph());
            integrerPolices(document, contenu.ecritures());
            ByteArrayOutputStream sortie = new ByteArrayOutputStream();
            document.write(sortie);
            return sortie.toByteArray();
        } catch (IOException | InvalidFormatException erreur) {
            throw new IllegalStateException("Export Word impossible", erreur);
        }
    }

    /** Dimensions d'une grille, communes à toutes les pages de la Fiche. */
    private record Mise(int colonnes, int rangees, int largeurColonne, int hauteurImage, int hauteurTexte) {
    }

    private static Mise mise(Contenu contenu) {
        int colonnes = contenu.cartesParPage() <= 2 ? 1 : 2;
        int rangees = Math.max(1, (contenu.cartesParPage() + colonnes - 1) / colonnes);
        int lignes = contenu.ecritures().size();
        int rangeesTableau = rangees * (lignes > 0 ? 2 : 1);
        int largeurColonne = (LARGEUR_UTILE - (colonnes + 1) * 2 * ESPACEMENT_CELLULES) / colonnes;
        int disponible = HAUTEUR_UTILE - reserveTitre(contenu.titre()) - reservePied(contenu.credits()) - RESERVE_SECURITE
                - (rangeesTableau + 1) * 2 * ESPACEMENT_CELLULES;
        int hauteurTexte = lignes > 0 ? lignes * HAUTEUR_LIGNE + 2 * MARGE_CELLULE + 40 : 0;
        int hauteurImage = Math.max(400, disponible / rangees - hauteurTexte);
        return new Mise(colonnes, rangees, largeurColonne, hauteurImage, hauteurTexte);
    }

    /** Dimensions d'un tableau de liste illustrée, communes à toutes les pages de la Fiche. */
    private record MiseListe(int largeurImage, int largeurTexte, int hauteurRangee, int tailleLigne) {
    }

    /**
     * Rangées de même hauteur, {@value Fiches#LIGNES_PAR_PAGE_LISTE} par page sous les réserves du titre et du pied ;
     * lignes de {@value #TAILLE_LIGNE} pt réduites ({@value #TAILLE_LIGNE_MIN} pt au moins) pour que toutes les
     * Écritures tiennent dans une rangée et que la plus large tienne sur la colonne de texte, sans passer à la ligne
     * (même estimation que l'export PowerPoint) : une rangée qui grandit pousserait la dernière sur une page de plus.
     */
    private static MiseListe miseListe(Contenu contenu) {
        int rangees = Fiches.LIGNES_PAR_PAGE_LISTE;
        int largeurCellules = LARGEUR_UTILE - ESPACEMENTS_RANGEE_LISTE;
        int largeurImage = largeurCellules * PART_IMAGE_LISTE / 100;
        int disponible = HAUTEUR_UTILE - reserveTitre(contenu.titre()) - reservePied(contenu.credits())
                - RESERVE_SECURITE - (rangees + 1) * 2 * ESPACEMENT_CELLULES;
        int hauteurRangee = Math.max(HAUTEUR_MIN_RANGEE_LISTE, disponible / rangees);
        int largeurTexte = largeurCellules - largeurImage;
        int lignes = contenu.ecritures().size();
        int taille = TAILLE_LIGNE;
        if (lignes > 0) {
            double possible = (hauteurRangee - 2 * MARGE_CELLULE - RESERVE_LIGNES) / (lignes * INTERLIGNE * 20);
            List<CarteFicheVue> cartes = contenu.pages().stream().flatMap(page -> page.cartes().stream()).toList();
            double plusLongue = MiseEnFormeFiche.plusLongueLigne(cartes, contenu.ecritures(),
                    contenu.afficherArticle());
            if (plusLongue > 0) {
                possible = Math.min(possible, (largeurTexte - 2 * MARGE_CELLULE) / 20.0 / plusLongue);
            }
            taille = (int) Math.max(TAILLE_LIGNE_MIN, Math.min(TAILLE_LIGNE, Math.floor(possible)));
        }
        return new MiseListe(largeurImage, largeurTexte, hauteurRangee, taille);
    }

    /**
     * Place réservée en tête de chaque page, pour des grilles identiques : le titre sur la première (ses lignes
     * estimées d'après sa longueur, plus l'espace après), le séparateur sur les suivantes.
     */
    private static int reserveTitre(String titre) {
        if (titre.isEmpty()) {
            return RESERVE_SANS_TITRE;
        }
        int lignes = Math.max(1, (titre.codePointCount(0, titre.length()) + CARACTERES_PAR_LIGNE_TITRE - 1)
                / CARACTERES_PAR_LIGNE_TITRE);
        return lignes * (int) Math.ceil(TAILLE_TITRE * INTERLIGNE * 20) + 120 + 104;
    }

    /** Hauteur que le pied de page prend au corps de la page, au-delà de la marge du bas. */
    private static int reservePied(List<String> credits) {
        int lignes = credits.stream()
                .mapToInt(mention -> Math.max(1, (mention.length() + CARACTERES_PAR_LIGNE_CREDITS - 1)
                        / CARACTERES_PAR_LIGNE_CREDITS))
                .sum();
        return Math.max(0, DISTANCE_PIED + lignes * HAUTEUR_LIGNE_CREDITS + 120 - MARGE);
    }

    private static void mettreEnPage(XWPFDocument document) {
        var corps = document.getDocument().getBody();
        CTSectPr section = corps.isSetSectPr() ? corps.getSectPr() : corps.addNewSectPr();
        CTPageSz taille = section.isSetPgSz() ? section.getPgSz() : section.addNewPgSz();
        taille.setW(BigInteger.valueOf(LARGEUR_PAGE));
        taille.setH(BigInteger.valueOf(HAUTEUR_PAGE));
        taille.setOrient(STPageOrientation.PORTRAIT);
        CTPageMar marges = section.isSetPgMar() ? section.getPgMar() : section.addNewPgMar();
        marges.setTop(BigInteger.valueOf(MARGE));
        marges.setBottom(BigInteger.valueOf(MARGE));
        marges.setLeft(BigInteger.valueOf(MARGE));
        marges.setRight(BigInteger.valueOf(MARGE));
        marges.setHeader(BigInteger.valueOf(DISTANCE_PIED));
        marges.setFooter(BigInteger.valueOf(DISTANCE_PIED));
        marges.setGutter(BigInteger.ZERO);
    }

    private static void ecrirePied(XWPFFooter pied, List<String> credits) {
        boolean premier = true;
        for (String mention : credits) {
            XWPFParagraph paragraphe = premier && !pied.getParagraphs().isEmpty() ? pied.getParagraphs().get(0)
                    : pied.createParagraph();
            premier = false;
            paragraphe.setSpacingBefore(0);
            paragraphe.setSpacingAfter(0);
            paragraphe.setSpacingBetween(TAILLE_CREDITS * 1.25, LineSpacingRule.EXACT);
            texte(paragraphe.createRun(), mention, POLICE_SCRIPT, TAILLE_CREDITS);
        }
    }

    private static XWPFParagraph separateur(XWPFParagraph paragraphe) {
        paragraphe.setSpacingBefore(0);
        paragraphe.setSpacingAfter(0);
        paragraphe.setSpacingBetween(HAUTEUR_SEPARATEUR / 20.0, LineSpacingRule.EXACT);
        XWPFRun run = paragraphe.createRun();
        run.setFontSize(1);
        return paragraphe;
    }

    /** Grille d'une page : par rangée de cartes, une rangée d'Images puis, s'il y a des Écritures, une rangée de texte. */
    private static void grille(XWPFDocument document, Contenu contenu, PageFicheVue page, Mise mise) {
        List<CarteFicheVue> cartes = page.cartes();
        int rangeesCartes = (cartes.size() + mise.colonnes() - 1) / mise.colonnes();
        boolean avecTexte = !contenu.ecritures().isEmpty();
        XWPFTable tableau = document.createTable(rangeesCartes * (avecTexte ? 2 : 1), mise.colonnes());
        int[] largeurs = new int[mise.colonnes()];
        Arrays.fill(largeurs, mise.largeurColonne());
        preparerTableau(tableau, largeurs);
        for (int rangee = 0; rangee < rangeesCartes; rangee++) {
            XWPFTableRow images = tableau.getRow(rangee * (avecTexte ? 2 : 1));
            hauteur(images, mise.hauteurImage(), TableRowHeightRule.EXACT);
            XWPFTableRow textes = avecTexte ? tableau.getRow(rangee * 2 + 1) : null;
            if (textes != null) {
                // Au moins : une forme longue qui passe à la ligne n'est jamais coupée.
                hauteur(textes, mise.hauteurTexte(), TableRowHeightRule.AT_LEAST);
            }
            for (int colonne = 0; colonne < mise.colonnes(); colonne++) {
                XWPFTableCell celluleImage = images.getCell(colonne);
                largeur(celluleImage, mise.largeurColonne());
                XWPFTableCell celluleTexte = textes == null ? null : textes.getCell(colonne);
                if (celluleTexte != null) {
                    largeur(celluleTexte, mise.largeurColonne());
                }
                int index = rangee * mise.colonnes() + colonne;
                if (index < cartes.size()) {
                    CarteFicheVue carte = cartes.get(index);
                    image(celluleImage, carte, contenu.fichiers(), mise.largeurColonne(), mise.hauteurImage());
                    if (celluleTexte != null) {
                        lignes(celluleTexte, carte, contenu, ParagraphAlignment.CENTER, STVerticalJc.TOP,
                                TAILLE_LIGNE);
                    }
                }
            }
        }
    }

    /**
     * Tableau d'une page de liste illustrée : une rangée par Mot, l'Image (ou le cadre vide) à gauche, les Écritures à
     * droite ; sans Écriture, la colonne de droite reste vide.
     */
    private static void liste(XWPFDocument document, Contenu contenu, PageFicheVue page, MiseListe mise) {
        List<CarteFicheVue> cartes = page.cartes();
        XWPFTable tableau = document.createTable(cartes.size(), 2);
        preparerTableau(tableau, mise.largeurImage(), mise.largeurTexte());
        for (int index = 0; index < cartes.size(); index++) {
            XWPFTableRow rangee = tableau.getRow(index);
            // Au moins : une forme longue qui passe à la ligne n'est jamais coupée.
            hauteur(rangee, mise.hauteurRangee(), TableRowHeightRule.AT_LEAST);
            XWPFTableCell celluleImage = rangee.getCell(0);
            XWPFTableCell celluleTexte = rangee.getCell(1);
            largeur(celluleImage, mise.largeurImage());
            largeur(celluleTexte, mise.largeurTexte());
            CarteFicheVue carte = cartes.get(index);
            image(celluleImage, carte, contenu.fichiers(), Math.min(mise.largeurImage(), mise.hauteurRangee()),
                    mise.hauteurRangee());
            if (contenu.ecritures().isEmpty()) {
                proprietes(celluleTexte).addNewVAlign().setVal(STVerticalJc.CENTER);
            } else {
                lignes(celluleTexte, carte, contenu, ParagraphAlignment.LEFT, STVerticalJc.CENTER,
                        mise.tailleLigne());
            }
        }
    }

    private static void preparerTableau(XWPFTable tableau, int... largeurs) {
        CTTblPr proprietes = tableau.getCTTbl().getTblPr() == null ? tableau.getCTTbl().addNewTblPr()
                : tableau.getCTTbl().getTblPr();
        if (proprietes.isSetTblBorders()) {
            proprietes.unsetTblBorders();
        }
        if (proprietes.isSetTblStyle()) {
            proprietes.unsetTblStyle();
        }
        (proprietes.isSetTblLayout() ? proprietes.getTblLayout() : proprietes.addNewTblLayout())
                .setType(STTblLayoutType.FIXED);
        largeur(proprietes.isSetTblW() ? proprietes.getTblW() : proprietes.addNewTblW(), LARGEUR_UTILE);
        largeur(proprietes.isSetTblCellSpacing() ? proprietes.getTblCellSpacing() : proprietes.addNewTblCellSpacing(),
                ESPACEMENT_CELLULES);
        tableau.setCellMargins(MARGE_CELLULE, MARGE_CELLULE, MARGE_CELLULE, MARGE_CELLULE);
        CTTblGrid grille = tableau.getCTTbl().getTblGrid() == null ? tableau.getCTTbl().addNewTblGrid()
                : tableau.getCTTbl().getTblGrid();
        while (grille.sizeOfGridColArray() > 0) {
            grille.removeGridCol(0);
        }
        for (int largeur : largeurs) {
            grille.addNewGridCol().setW(BigInteger.valueOf(largeur));
        }
    }

    private static void hauteur(XWPFTableRow rangee, int hauteur, TableRowHeightRule regle) {
        rangee.setHeight(hauteur);
        rangee.setHeightRule(regle);
        rangee.setCantSplitRow(true);
    }

    private static void largeur(XWPFTableCell cellule, int largeur) {
        largeur(proprietes(cellule).isSetTcW() ? proprietes(cellule).getTcW() : proprietes(cellule).addNewTcW(),
                largeur);
    }

    private static void largeur(CTTblWidth mesure, int largeur) {
        mesure.setType(STTblWidth.DXA);
        mesure.setW(BigInteger.valueOf(largeur));
    }

    private static CTTcPr proprietes(XWPFTableCell cellule) {
        return cellule.getCTTc().isSetTcPr() ? cellule.getCTTc().getTcPr() : cellule.getCTTc().addNewTcPr();
    }

    /**
     * Cellule de l'Image : l'Image réduite pour tenir dans {@code largeur} × {@code hauteur} (marges de la cellule
     * déduites), ou un cadre vide bordé, légendé pour une Image supprimée.
     */
    private static void image(XWPFTableCell cellule, CarteFicheVue carte, Map<UUID, FichierImageVue> fichiers,
            int largeur, int hauteur) {
        proprietes(cellule).addNewVAlign().setVal(STVerticalJc.CENTER);
        XWPFParagraph paragraphe = cellule.getParagraphs().get(0);
        paragraphe.setAlignment(ParagraphAlignment.CENTER);
        paragraphe.setSpacingBefore(0);
        paragraphe.setSpacingAfter(0);
        Optional<FichierImageVue> fichier = carte.image() == null ? Optional.empty()
                : Optional.ofNullable(fichiers.get(carte.image().id()));
        Optional<int[]> dimensions = fichier.flatMap(lu -> dimensions(lu.octets()));
        if (fichier.isPresent() && dimensions.isPresent()
                && placerImage(paragraphe, carte, fichier.get(), dimensions.get(), largeur, hauteur)) {
            return;
        }
        // Cadre vide : Mot à illustrer, Image supprimée, ou fichier illisible (sans légende, comme dans l'Aperçu).
        CTTcBorders bordures = proprietes(cellule).addNewTcBorders();
        for (CTBorder bordure : List.of(bordures.addNewTop(), bordures.addNewLeft(), bordures.addNewBottom(),
                bordures.addNewRight())) {
            bordure.setVal(STBorder.SINGLE);
            bordure.setSz(BigInteger.valueOf(6));
            bordure.setSpace(BigInteger.ZERO);
            bordure.setColor(TRAIT);
        }
        if (carte.cadreVide() == CadreVideFiche.IMAGE_SUPPRIMEE) {
            XWPFRun legende = texte(paragraphe.createRun(), LEGENDE_IMAGE_SUPPRIMEE, POLICE_SCRIPT, TAILLE_LEGENDE);
            legende.setColor(TRAIT);
        }
    }

    /**
     * Place l'Image, réduite pour tenir dans la cellule, proportions gardées, jamais agrandie au-delà de sa taille
     * native ; faux (et rien de placé) si POI refuse le fichier : la carte devient un cadre vide sans légende.
     */
    private static boolean placerImage(XWPFParagraph paragraphe, CarteFicheVue carte, FichierImageVue fichier,
            int[] dimensions, int largeur, int hauteur) {
        int largeurMax = largeur - 2 * MARGE_CELLULE - 40;
        int hauteurMax = hauteur - 2 * MARGE_CELLULE - RESERVE_PARAGRAPHE_IMAGE;
        double echelle = Math.min(TWIPS_PAR_PIXEL,
                Math.min((double) largeurMax / dimensions[0], (double) hauteurMax / dimensions[1]));
        double largeurPoints = dimensions[0] * echelle / 20.0;
        double hauteurPoints = dimensions[1] * echelle / 20.0;
        XWPFRun run = paragraphe.createRun();
        run.setFontSize(1);
        try (InputStream octets = new ByteArrayInputStream(fichier.octets())) {
            PictureType type = switch (fichier.typeMime()) {
                case "image/png" -> PictureType.PNG;
                case "image/jpeg" -> PictureType.JPEG;
                default -> throw new IllegalArgumentException("Type d'image refusé : " + fichier.typeMime());
            };
            run.addPicture(octets, type, nettoyer(carte.forme()) + (type == PictureType.PNG ? ".png" : ".jpg"),
                    Units.toEMU(largeurPoints), Units.toEMU(hauteurPoints));
            return true;
        } catch (IOException | InvalidFormatException | RuntimeException refus) {
            paragraphe.removeRun(paragraphe.getRuns().indexOf(run));
            return false;
        }
    }

    /** Cellule de texte : une ligne par Écriture, dans sa police et à cette taille, au texte de l'Aperçu. */
    private static void lignes(XWPFTableCell cellule, CarteFicheVue carte, Contenu contenu,
            ParagraphAlignment alignement, STVerticalJc.Enum vertical, int taille) {
        proprietes(cellule).addNewVAlign().setVal(vertical);
        boolean premiere = true;
        for (EcritureFiche ecriture : contenu.ecritures()) {
            XWPFParagraph paragraphe = premiere ? cellule.getParagraphs().get(0) : cellule.addParagraph();
            premiere = false;
            paragraphe.setAlignment(alignement);
            paragraphe.setSpacingBefore(0);
            paragraphe.setSpacingAfter(0);
            paragraphe.setSpacingBetween(taille * INTERLIGNE, LineSpacingRule.EXACT);
            texte(paragraphe.createRun(),
                    EcrituresFiche.texte(carte.forme(), carte.article(), ecriture, contenu.afficherArticle()),
                    police(ecriture), taille);
        }
    }

    private static XWPFRun texte(XWPFRun run, String texte, String police, int taille) {
        run.setText(nettoyer(texte));
        run.setFontFamily(police);
        run.setFontSize(taille);
        run.setLang(LANGUE);
        return run;
    }

    // --- Polices intégrées (ECMA-376 Partie 1, § 17.8.1) ---

    /** Intègre Andika (titre, crédits, script, capitales), et Playwrite FR Moderne seulement s'il y a des lignes cursives. */
    private static void integrerPolices(XWPFDocument document, List<EcritureFiche> ecritures)
            throws IOException, InvalidFormatException {
        OPCPackage paquet = document.getPackage();
        PackagePart principal = document.getPackagePart();
        PackagePart tablePolices = principal.getRelationshipsByType(XWPFRelation.FONT_TABLE.getRelation()).size() > 0
                ? principal.getRelatedPart(
                        principal.getRelationshipsByType(XWPFRelation.FONT_TABLE.getRelation()).getRelationship(0))
                : creerTablePolices(paquet, principal);
        StringBuilder xml = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
                .append("<w:fonts xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"")
                .append(" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">");
        int numero = 1;
        for (PoliceIntegree police : policesIntegrees(ecritures)) {
            String cle = "{" + UUID.randomUUID().toString().toUpperCase(Locale.ROOT) + "}";
            PackagePartName nom = PackagingURIHelper.createPartName("/word/fonts/font" + numero++ + ".odttf");
            PackagePart partie = paquet.createPart(nom, TYPE_POLICE_MASQUEE);
            try (OutputStream sortie = partie.getOutputStream()) {
                sortie.write(masquer(police.octets(), cle));
            }
            URI cible = PackagingURIHelper.relativizeURI(tablePolices.getPartName().getURI(), nom.getURI());
            PackageRelationship relation = tablePolices.addRelationship(cible, TargetMode.INTERNAL, RELATION_POLICE);
            xml.append("<w:font w:name=\"").append(police.nom()).append("\">")
                    .append("<w:charset w:val=\"00\"/><w:family w:val=\"").append(police.famille()).append("\"/>")
                    .append("<w:pitch w:val=\"variable\"/>")
                    .append("<w:embedRegular r:id=\"").append(relation.getId()).append("\" w:fontKey=\"").append(cle)
                    .append("\"/></w:font>");
        }
        xml.append("<w:font w:name=\"").append(POLICE_ARIAL).append("\"><w:panose1 w:val=\"020B0604020202020204\"/>")
                .append("<w:charset w:val=\"00\"/><w:family w:val=\"swiss\"/><w:pitch w:val=\"variable\"/></w:font>")
                .append("</w:fonts>");
        try (OutputStream sortie = tablePolices.getOutputStream()) {
            sortie.write(xml.toString().getBytes(StandardCharsets.UTF_8));
        }
        CTSettings reglages = document.getSettings().getCTSettings();
        if (!reglages.isSetEmbedTrueTypeFonts()) {
            reglages.addNewEmbedTrueTypeFonts();
        }
    }

    private static PackagePart creerTablePolices(OPCPackage paquet, PackagePart principal)
            throws InvalidFormatException {
        PackagePartName nom = PackagingURIHelper.createPartName("/word/fontTable.xml");
        PackagePart partie = paquet.createPart(nom, TYPE_TABLE_POLICES);
        principal.addRelationship(PackagingURIHelper.relativizeURI(principal.getPartName().getURI(), nom.getURI()),
                TargetMode.INTERNAL, XWPFRelation.FONT_TABLE.getRelation());
        return partie;
    }

    /**
     * Police masquée : copie de la police dont les 32 premiers octets sont combinés par XOR à la clé, les 16 octets du
     * GUID {@code cle} lus du dernier au premier (ECMA-376 Partie 1, § 17.8.1).
     */
    static byte[] masquer(byte[] police, String cle) {
        byte[] cleOctets = cleDe(cle);
        byte[] masquee = police.clone();
        for (int index = 0; index < 32 && index < masquee.length; index++) {
            masquee[index] ^= cleOctets[index % 16];
        }
        return masquee;
    }

    /** Les 16 octets de la clé de masquage : ceux du GUID, du dernier au premier. */
    static byte[] cleDe(String cle) {
        String hexa = cle.replace("{", "").replace("}", "").replace("-", "");
        byte[] octets = new byte[16];
        for (int index = 0; index < 16; index++) {
            int debut = hexa.length() - 2 * (index + 1);
            octets[index] = (byte) Integer.parseInt(hexa.substring(debut, debut + 2), 16);
        }
        return octets;
    }
}
