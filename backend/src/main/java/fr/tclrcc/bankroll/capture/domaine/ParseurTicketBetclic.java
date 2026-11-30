package fr.tclrcc.bankroll.capture.domaine;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import fr.tclrcc.bankroll.capture.domaine.NormalisationTexte.Nombre;

/**
 * Lit un ticket Betclic à partir des mots positionnés par l'OCR (SPEC §13) : en-tête « Simple » / « Combiné (n) »,
 * sélections (choix, marché, cote à droite, encadré du match), puis « Cote totale », « Mise », « Gains possibles ».
 * <p>
 * Les repères viennent du contenu (hauteur du texte, bords des libellés et des montants), jamais de la taille de
 * l'image : une capture PC est recadrée à la main. L'ordre des mots reçus est sans importance.
 */
public final class ParseurTicketBetclic {

    /** En dessous, le champ est « à vérifier ». */
    static final int CONFIANCE_MIN = 60;

    private static final BigDecimal COTE_MIN = new BigDecimal("1.01");
    /** Remplace ce qui sépare les deux équipes (grand espace, score, heure, date). */
    private static final String COUPURE = "␟";

    private static final Pattern COMBINE = Pattern.compile("^(\\S+)\\s*[(\\[]?\\s*(\\d{1,2})?\\s*[)\\]]?.{0,4}$");
    private static final Pattern MI_TEMPS = Pattern.compile("\\bMT ?[12Il]\\b");
    private static final Pattern SCORE = Pattern.compile(
            "[\\[(|]?\\s*(?<![\\p{L}\\d])\\d{1,2}\\s*[-–]\\s*\\d{1,2}(?![\\p{L}\\d])\\s*[\\])|.]?");
    private static final String JOUR = "(?:lundi|mardi|mercredi|jeudi|vendredi|samedi|dimanche"
            + "|lun\\.?|mar\\.?|mer\\.?|jeu\\.?|ven\\.?|sam\\.?|dim\\.?"
            + "|aujourd['’]hui|auj\\.?|demain|ce soir)";
    /** Mois entiers ou abrégés, jamais un début de mot : « 1 Marseille » et « 0 Mainz » ne sont pas des dates. */
    private static final String MOIS = "(?:janvier|janv|février|févr|mars|avril|avr|mai|juin|juillet|juil|août"
            + "|septembre|sept|octobre|oct|novembre|nov|décembre|déc)\\b\\.?";
    private static final String DATE = "(?:\\d{1,2}/\\d{1,2}(?:/\\d{2,4})?|\\d{1,2} " + MOIS + ")";
    private static final String HEURE = "\\d{1,2}\\s?[:hH]\\s?\\d{2}";
    private static final Pattern DATE_OU_HEURE = Pattern.compile(
            "(?<![\\p{L}\\d])(?:"
                    + "(?:" + JOUR + "[\\s,]*)?(?:" + DATE + "[\\s,•·-]*)?(?:à\\s*)?" + HEURE
                    + "|(?:" + JOUR + "[\\s,]*)?" + DATE
                    + "|aujourd['’]hui|auj\\.|demain|ce soir"
                    + ")(?![\\p{L}\\d])",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    /** Score mal lu entre les deux équipes : « (ED », « [o-0 | ». */
    private static final Pattern SCORE_MAL_LU = Pattern.compile(
            "(?<=\\s)(?:[\\[(|]\\s?[^\\s\\])|]{1,4}(?:\\s?[\\])|.]+)?)(?=\\s)");
    /** Buteur : « A. Rabiot 8' ». */
    private static final Pattern BUTEUR = Pattern.compile(
            "\\d+\\s*(?:\\+\\s*\\d+\\s*)?['’′°]\\s*$|^\\p{Lu}\\.\\s.*\\s[\\d&#]\\S{0,2}$");

    private final List<Ligne> lignes;
    /** Hauteur de texte typique (médiane) : unité de toutes les distances. */
    private final int hauteur;

    private ParseurTicketBetclic(List<Ligne> lignes, int hauteur) {
        this.lignes = lignes;
        this.hauteur = hauteur;
    }

    /** @return vide si ce n'est pas un ticket Betclic, ou si aucune sélection n'est lisible */
    public static Optional<TicketLu> lire(List<MotLu> mots) {
        List<MotLu> utiles = mots.stream().filter(m -> !m.texte().isBlank()).toList();
        if (utiles.isEmpty()) {
            return Optional.empty();
        }
        int hauteur = hauteurTypique(utiles);
        return new ParseurTicketBetclic(regrouper(utiles, hauteur), hauteur).lire();
    }

    private Optional<TicketLu> lire() {
        int posEntete = premierEntete(0);
        Entete entete = posEntete < 0 ? null : entete(lignes.get(posEntete));
        int suivant = premierEntete(posEntete + 1);
        boolean autreTicket = posEntete >= 0 && suivant >= 0;
        List<Ligne> corps = lignes.subList(posEntete + 1, autreTicket ? suivant : lignes.size());

        Pied pied = lirePied(corps);
        if (entete == null && pied.lignes().isEmpty()) {
            // Ni en-tête ni « Cote totale », « Mise » ou « Gains possibles » : ce n'est pas un ticket Betclic.
            return Optional.empty();
        }
        List<Ligne> haut = corps.stream().filter(l -> l.milieuY() < pied.debutY).toList();
        Cadre cadre = cadre(posEntete < 0 ? null : lignes.get(posEntete), pied, haut);
        List<SelectionLue> selections = lireSelections(haut, cadre);
        if (selections.isEmpty()) {
            return Optional.empty();
        }

        TypeTicketLu type = entete != null ? entete.type
                : selections.size() == 1 ? TypeTicketLu.SIMPLE : TypeTicketLu.COMBINE;
        Integer annonce = entete == null ? null : entete.nombre;
        Map<Champ, Doute> doutes = new EnumMap<>(Champ.class);
        BigDecimal coteTotale;
        if (type == TypeTicketLu.SIMPLE && selections.size() == 1) {
            coteTotale = selections.getFirst().cote();
            if (coteTotale == null) {
                doutes.put(Champ.COTE_TOTALE, Doute.ABSENT);
            }
        } else {
            coteTotale = montant(pied.coteTotale, COTE_MIN, Champ.COTE_TOTALE, doutes);
        }
        BigDecimal centime = new BigDecimal("0.01");
        BigDecimal mise = montant(pied.mise, centime, Champ.MISE, doutes);
        BigDecimal gains = montant(pied.gains, centime, Champ.GAINS_POSSIBLES, doutes);
        return Optional.of(new TicketLu(type, annonce, selections, coteTotale, mise, gains, doutes, autreTicket));
    }

    // ---- En-tête et pied ----

    private record Entete(TypeTicketLu type, Integer nombre) {
    }

    private int premierEntete(int depuis) {
        for (int i = Math.max(0, depuis); i < lignes.size(); i++) {
            if (entete(lignes.get(i)) != null) {
                return i;
            }
        }
        return -1;
    }

    private static Entete entete(Ligne ligne) {
        String texte = Textes.sansAccents(ligne.texte());
        String premier = texte.split("[\\s(\\[]", 2)[0];
        if (Textes.distance(premier, "simple") <= 1 && texte.length() <= premier.length() + 5) {
            return new Entete(TypeTicketLu.SIMPLE, 1);
        }
        if (Textes.distance(premier, "combine") <= 1) {
            Matcher m = COMBINE.matcher(texte.replace("(", " ("));
            if (m.matches()) {
                return new Entete(TypeTicketLu.COMBINE, m.group(2) == null ? null : Integer.valueOf(m.group(2)));
            }
        }
        return null;
    }

    private static final class Pied {
        private int debutY = Integer.MAX_VALUE;
        private Ligne coteTotale;
        private Ligne mise;
        private Ligne gains;

        private List<Ligne> lignes() {
            List<Ligne> liste = new ArrayList<>();
            for (Ligne l : new Ligne[] {coteTotale, mise, gains}) {
                if (l != null) {
                    liste.add(l);
                }
            }
            return liste;
        }
    }

    private Pied lirePied(List<Ligne> corps) {
        Pied pied = new Pied();
        for (Ligne ligne : corps) {
            String libelle = Textes.sansAccents(ligne.segments(2 * hauteur).getFirst().texte());
            boolean reconnu = true;
            if (pied.coteTotale == null && proche(libelle, "cote totale", 2)) {
                pied.coteTotale = ligne;
            } else if (pied.mise == null && (proche(libelle, "mise", 1) || proche(libelle, "mise totale", 2))) {
                pied.mise = ligne;
            } else if (pied.gains == null
                    && (proche(libelle, "gains possibles", 3) || proche(libelle, "gain possible", 2))) {
                pied.gains = ligne;
            } else {
                reconnu = false;
            }
            if (reconnu) {
                pied.debutY = Math.min(pied.debutY, ligne.milieuY());
            }
            if (pied.gains != null) {
                // Fin du ticket : tout ce qui suit est ignoré.
                break;
            }
        }
        return pied;
    }

    /** Montant à droite d'un libellé du pied ; null (et doute {@code ABSENT}) s'il est illisible. */
    private BigDecimal montant(Ligne ligne, BigDecimal minimum, Champ champ, Map<Champ, Doute> doutes) {
        List<Ligne> segments = ligne == null ? List.of() : ligne.segments(2 * hauteur);
        Ligne valeur = segments.size() < 2 ? null : segments.getLast();
        Nombre nombre = valeur == null ? null : NormalisationTexte.nombre(valeur.texte()).orElse(null);
        if (nombre == null || nombre.valeur().compareTo(minimum) < 0) {
            doutes.put(champ, Doute.ABSENT);
            return null;
        }
        douteNombre(nombre, valeur.confiance()).ifPresent(d -> doutes.put(champ, d));
        return nombre.valeur();
    }

    // ---- Sélections ----

    /** Bords du ticket : libellés à gauche, montants à droite. */
    private record Cadre(int gauche, int droite) {

        int largeur() {
            return droite - gauche;
        }
    }

    private Cadre cadre(Ligne entete, Pied pied, List<Ligne> haut) {
        List<Ligne> reperes = new ArrayList<>(pied.lignes());
        int droite = reperes.stream().filter(l -> l.segments(2 * hauteur).size() > 1)
                .mapToInt(Ligne::droite).max()
                // Pied coupé : la cote la plus à droite.
                .orElseGet(() -> haut.stream().map(l -> l.segments(2 * hauteur).getLast())
                        .filter(s -> NormalisationTexte.nombre(s.texte()).isPresent())
                        .mapToInt(Ligne::droite).max()
                        .orElseGet(() -> haut.stream().mapToInt(Ligne::droite).max().orElse(0)));
        if (entete != null) {
            reperes.add(entete);
        }
        int gauche = (reperes.isEmpty() ? haut : reperes).stream().mapToInt(Ligne::x).min().orElse(0);
        return new Cadre(gauche, droite);
    }

    private List<SelectionLue> lireSelections(List<Ligne> haut, Cadre cadre) {
        List<Ligne> cotes = new ArrayList<>();
        List<Ligne> textes = new ArrayList<>();
        for (Ligne ligne : haut) {
            Ligne reste = ligne;
            Ligne dernier = ligne.segments(2 * hauteur).getLast();
            if (dernier.x() > cadre.gauche + cadre.largeur() * 3 / 4) {
                if (lireCote(dernier) != null) {
                    cotes.add(dernier);
                }
                // Une cote, ou le bruit de son fond jaune : jamais du texte de la sélection.
                reste = ligne.sans(dernier);
            }
            reste = reste.garder(m -> !estIcone(m, cadre) && m.x() >= cadre.gauche - 2 * hauteur
                    && m.droite() <= cadre.droite + 2 * hauteur);
            if (!reste.mots.isEmpty() && reste.texte().chars().anyMatch(Character::isLetterOrDigit)) {
                textes.add(reste);
            }
        }

        List<SelectionLue> selections = new ArrayList<>();
        int i = 0;
        while (i < textes.size()) {
            if (!aGauche(textes.get(i), cadre)) {
                i++;
                continue;
            }
            int debut = i++;
            while (i < textes.size() && aGauche(textes.get(i), cadre)
                    && textes.get(i).milieuY() - textes.get(i - 1).milieuY() <= 3 * hauteur) {
                i++;
            }
            List<Ligne> bloc = textes.subList(debut, i);
            int finCentrees = i;
            while (finCentrees < textes.size() && !aGauche(textes.get(finCentrees), cadre)) {
                finCentrees++;
            }
            selection(bloc, textes.subList(i, finCentrees), cotes).ifPresent(selections::add);
        }
        return selections;
    }

    /** Ballon (ou autre icône de sport) à gauche du texte, lu comme « © », « ® »… */
    private boolean estIcone(MotLu mot, Cadre cadre) {
        return mot.texte().length() <= 2 && 10 * (mot.droite() - cadre.gauche) <= 18 * hauteur;
    }

    private boolean aGauche(Ligne ligne, Cadre cadre) {
        return 10 * (ligne.x() - cadre.gauche) <= 32 * hauteur;
    }

    private Optional<SelectionLue> selection(List<Ligne> bloc, List<Ligne> centrees, List<Ligne> cotes) {
        int haut = bloc.getFirst().milieuY() - hauteur;
        int bas = bloc.getLast().milieuY() + hauteur;
        Ligne ligneCote = cotes.stream().filter(c -> c.milieuY() >= haut && c.milieuY() <= bas).findFirst()
                .orElse(null);
        MatchTrouve match = centrees.stream().map(this::lireMatch).flatMap(Optional::stream).findFirst().orElse(null);
        if (ligneCote == null && match == null) {
            // Ni cote ni match : du texte autour du ticket, pas une sélection.
            return Optional.empty();
        }

        Map<Champ, Doute> doutes = new EnumMap<>(Champ.class);
        String choix = NormalisationTexte.choix(bloc.getFirst().texte());
        signaler(Champ.CHOIX, bloc.subList(0, 1), doutes);
        String marche = null;
        if (bloc.size() > 1) {
            List<Ligne> lignesMarche = bloc.subList(1, bloc.size());
            marche = NormalisationTexte.marche(String.join(" ", lignesMarche.stream().map(Ligne::texte).toList()));
            signaler(Champ.MARCHE, lignesMarche, doutes);
        } else {
            doutes.put(Champ.MARCHE, Doute.ABSENT);
        }
        if (bloc.size() > 2) {
            // Le choix ou le marché tient sur deux lignes : impossible de savoir lequel.
            doutes.put(Champ.CHOIX, Doute.STRUCTURE);
            doutes.put(Champ.MARCHE, Doute.STRUCTURE);
        }

        BigDecimal cote = null;
        if (ligneCote == null) {
            doutes.put(Champ.COTE, Doute.ABSENT);
        } else {
            Nombre lue = lireCote(ligneCote);
            cote = lue.valeur();
            douteNombre(lue, ligneCote.confiance()).ifPresent(d -> doutes.put(Champ.COTE, d));
        }

        if (match == null) {
            doutes.put(Champ.MATCH, Doute.ABSENT);
        } else if (match.ambigu) {
            doutes.put(Champ.MATCH, Doute.STRUCTURE);
        } else {
            signaler(Champ.MATCH, List.of(match.ligne), doutes);
        }

        boolean remplacant = NormalisationTexte.remplacant(marche, choix);
        return Optional.of(new SelectionLue(match == null ? null : match.texte, marche,
                remplacant ? NormalisationTexte.sansRemplacant(choix) : choix, cote, remplacant,
                NormalisationTexte.famille(marche), doutes));
    }

    private static Nombre lireCote(Ligne ligne) {
        return NormalisationTexte.nombre(ligne.texte()).filter(n -> n.valeur().compareTo(COTE_MIN) >= 0).orElse(null);
    }

    private static void signaler(Champ champ, List<Ligne> lignes, Map<Champ, Doute> doutes) {
        if (lignes.stream().anyMatch(l -> l.confiance() < CONFIANCE_MIN)) {
            doutes.put(champ, Doute.CONFIANCE);
        }
    }

    private static Optional<Doute> douteNombre(Nombre nombre, int confiance) {
        return nombre.repare() ? Optional.of(Doute.REPARATION)
                : confiance < CONFIANCE_MIN ? Optional.of(Doute.CONFIANCE) : Optional.empty();
    }

    // ---- Encadré du match ----

    private record MatchTrouve(String texte, Ligne ligne, boolean ambigu) {
    }

    /**
     * En direct : deux noms séparés par la pastille du score (effacée : grand espace) ou par le score lu. Avant le
     * match : « A - B », ou deux noms séparés par une heure ou une date. Minute, buteurs et date seule sont ignorés.
     */
    private Optional<MatchTrouve> lireMatch(Ligne ligne) {
        String texte = String.join(" " + COUPURE + " ",
                ligne.segments(2 * hauteur).stream().map(Ligne::texte).toList());
        if (MI_TEMPS.matcher(texte).find()) {
            return Optional.empty();
        }
        String coupe = SCORE.matcher(DATE_OU_HEURE.matcher(texte).replaceAll(COUPURE)).replaceAll(COUPURE);
        List<String> noms = noms(coupe.split(COUPURE));
        if (noms.size() == 1) {
            noms = noms(noms.getFirst().split("\\s[-–—]\\s"));
        }
        if (noms.size() == 2) {
            return trouve(noms, ligne, false);
        }
        noms = noms(SCORE_MAL_LU.matcher(texte).replaceAll(COUPURE).split(COUPURE));
        return noms.size() == 2 ? trouve(noms, ligne, true) : Optional.empty();
    }

    private static Optional<MatchTrouve> trouve(List<String> noms, Ligne ligne, boolean ambigu) {
        if (noms.stream().anyMatch(n -> BUTEUR.matcher(n).find())) {
            return Optional.empty();
        }
        return Optional.of(new MatchTrouve(NormalisationTexte.equipe(noms.get(0)) + " - "
                + NormalisationTexte.equipe(noms.get(1)), ligne, ambigu));
    }

    /** Garde les morceaux qui peuvent être un nom d'équipe : au moins deux lettres. */
    private static List<String> noms(String[] morceaux) {
        List<String> noms = new ArrayList<>();
        for (String morceau : morceaux) {
            if (morceau.chars().filter(Character::isLetter).count() >= 2) {
                noms.add(morceau.strip());
            }
        }
        return noms;
    }

    // ---- Lignes ----

    /** Mots d'une même ligne, de gauche à droite. */
    private record Ligne(List<MotLu> mots) {

        String texte() {
            return String.join(" ", mots.stream().map(MotLu::texte).toList());
        }

        int x() {
            return mots.getFirst().x();
        }

        int droite() {
            return mots.getLast().droite();
        }

        int milieuY() {
            return mots.stream().mapToInt(MotLu::milieuY).sum() / mots.size();
        }

        /** Plus faible confiance des mots qui portent du texte (les signes isolés sont ignorés). */
        int confiance() {
            return mots.stream().filter(m -> m.texte().chars().anyMatch(Character::isLetterOrDigit))
                    .mapToInt(MotLu::confiance).min().orElse(100);
        }

        /** Coupe la ligne aux espaces plus larges que {@code ecart}. */
        List<Ligne> segments(int ecart) {
            List<Ligne> segments = new ArrayList<>();
            int debut = 0;
            for (int i = 1; i <= mots.size(); i++) {
                if (i == mots.size() || mots.get(i).x() - mots.get(i - 1).droite() > ecart) {
                    segments.add(new Ligne(mots.subList(debut, i)));
                    debut = i;
                }
            }
            return segments;
        }

        Ligne sans(Ligne autre) {
            return garder(m -> !autre.mots.contains(m));
        }

        Ligne garder(Predicate<MotLu> filtre) {
            return new Ligne(mots.stream().filter(filtre).toList());
        }
    }

    private static int hauteurTypique(List<MotLu> mots) {
        List<Integer> hauteurs = mots.stream()
                .filter(m -> m.texte().chars().filter(Character::isLetter).count() >= 3)
                .map(MotLu::hauteur).sorted().toList();
        if (hauteurs.isEmpty()) {
            hauteurs = mots.stream().map(MotLu::hauteur).sorted().toList();
        }
        return Math.max(1, hauteurs.get(hauteurs.size() / 2));
    }

    /** Deux mots sont sur la même ligne si leurs milieux sont à moins d'une demi-hauteur de texte. */
    private static List<Ligne> regrouper(List<MotLu> mots, int hauteur) {
        List<List<MotLu>> groupes = new ArrayList<>();
        for (MotLu mot : mots.stream().sorted(Comparator.comparingInt(MotLu::milieuY)).toList()) {
            List<MotLu> courant = groupes.isEmpty() ? null : groupes.getLast();
            if (courant != null && 2 * (mot.milieuY() - new Ligne(courant).milieuY()) <= hauteur) {
                courant.add(mot);
            } else {
                groupes.add(new ArrayList<>(List.of(mot)));
            }
        }
        return groupes.stream()
                .map(g -> new Ligne(g.stream().sorted(Comparator.comparingInt(MotLu::x)).toList()))
                .toList();
    }

    private static boolean proche(String texte, String attendu, int ecart) {
        return Textes.distance(texte.strip(), attendu) <= ecart;
    }
}
