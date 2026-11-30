package fr.tclrcc.bankroll.capture.domaine;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Retrouve dans le journal les paris lus sur une capture (SPEC §13) : d'abord le match, puis le pari dans ce match.
 * Un lien faux est pire qu'un lien manqué (l'import appliquerait le résultat d'un autre pari) : au moindre doute, la
 * sélection reste perso et Tony la lie à la main.
 */
public final class RapprochementJournal {

    /** Avance minimale sur un autre match. */
    static final int AVANCE_MATCH = 10;
    /** Avance minimale sur un pari différent du même match. */
    static final int AVANCE_PARI = 5;

    /**
     * @param proposition proposition liée, null si aucune n'est sûre
     * @param duMatch     une proposition du match reconnu (pour son nom, son sport…), null si le match est inconnu
     */
    public record Resultat(PropositionCandidate proposition, PropositionCandidate duMatch) {

        static final Resultat AUCUN = new Resultat(null, null);
    }

    private record Note(PropositionCandidate proposition, SignaturePari signature, int score) {
    }

    private RapprochementJournal() {
    }

    /**
     * Un résultat par sélection, dans le même ordre. Une proposition n'est liée qu'à une seule sélection.
     *
     * @param journee journée de jeu en cours : à pari égal, la proposition la plus proche est préférée
     */
    public static List<Resultat> rapprocher(List<SelectionLue> selections, List<PropositionCandidate> candidates,
            LocalDate journee) {
        Comparator<PropositionCandidate> preference = preference(journee);
        Set<Long> prises = new HashSet<>();
        List<Resultat> resultats = new ArrayList<>();
        for (SelectionLue selection : selections) {
            List<PropositionCandidate> duMatch = duMatch(selection.match(), candidates);
            if (duMatch.isEmpty()) {
                resultats.add(Resultat.AUCUN);
                continue;
            }
            PropositionCandidate liee = pari(selection,
                    duMatch.stream().filter(p -> !prises.contains(p.id())).toList(), preference);
            if (liee != null) {
                prises.add(liee.id());
            }
            resultats.add(new Resultat(liee, liee != null ? liee : duMatch.stream().min(preference).orElseThrow()));
        }
        return resultats;
    }

    /** Propositions du match le plus ressemblant ; aucune s'il est trop différent ou si un autre match est proche. */
    private static List<PropositionCandidate> duMatch(String match, List<PropositionCandidate> candidates) {
        // Le même match à deux dates (ou écrit « Milan » et « Milan AC ») ne compte que pour un.
        Map<List<List<String>>, List<PropositionCandidate>> groupes = new LinkedHashMap<>();
        for (PropositionCandidate p : candidates) {
            List<String> equipes = SimilariteNoms.equipes(p.match());
            if (equipes != null && SimilariteNoms.matchs(match, p.match()) >= SimilariteNoms.MATCH_MIN) {
                groupes.computeIfAbsent(equipes.stream().map(SimilariteNoms::motsEquipe).toList(),
                        cle -> new ArrayList<>()).add(p);
            }
        }
        List<List<PropositionCandidate>> tries = groupes.values().stream()
                .sorted(Comparator.comparingInt((List<PropositionCandidate> g) -> score(match, g)).reversed())
                .toList();
        if (tries.isEmpty()
                || (tries.size() > 1 && score(match, tries.get(0)) - score(match, tries.get(1)) < AVANCE_MATCH)) {
            return List.of();
        }
        return tries.getFirst();
    }

    private static int score(String match, List<PropositionCandidate> groupe) {
        return groupe.stream().mapToInt(p -> SimilariteNoms.matchs(match, p.match())).max().orElse(0);
    }

    private static PropositionCandidate pari(SelectionLue selection, List<PropositionCandidate> duMatch,
            Comparator<PropositionCandidate> preference) {
        if (selection.marche() == null || selection.choix() == null || duMatch.isEmpty()) {
            return null;
        }
        Set<String> domicile = new HashSet<>();
        Set<String> exterieur = new HashSet<>();
        ajouterEquipes(selection.match(), domicile, exterieur);
        duMatch.forEach(p -> ajouterEquipes(p.match(), domicile, exterieur));

        SignaturePari lue = SignaturePari.de(selection.marche(), selection.choix(), selection.remplacant(), domicile,
                exterieur);
        List<Note> notes = duMatch.stream()
                .map(p -> {
                    SignaturePari s = SignaturePari.de(p.marche(), p.choix(), false, domicile, exterieur);
                    // « Sans remplaçant » joué contre « avec » au journal : ce n'est pas le même pari. L'inverse est
                    // la variante « + remplaçant » (SPEC §4.4).
                    return new Note(p, s, s.remplacant() && !lue.remplacant() ? 0 : lue.comparer(s));
                })
                .filter(n -> n.score() > 0)
                .sorted(Comparator.comparingInt(Note::score).reversed())
                .toList();
        if (notes.isEmpty()) {
            return null;
        }
        Note meilleure = notes.getFirst();
        List<PropositionCandidate> memePari = new ArrayList<>();
        for (Note note : notes) {
            if (note.signature().comparer(meilleure.signature()) > 0) {
                memePari.add(note.proposition());
            } else if (meilleure.score() - note.score() < AVANCE_PARI) {
                return null;
            }
        }
        return memePari.stream().min(preference).orElseThrow();
    }

    private static void ajouterEquipes(String match, Set<String> domicile, Set<String> exterieur) {
        List<String> equipes = SimilariteNoms.equipes(match);
        if (equipes != null) {
            domicile.addAll(SimilariteNoms.motsEquipe(equipes.get(0)));
            exterieur.addAll(SimilariteNoms.motsEquipe(equipes.get(1)));
        }
    }

    /** Non retirée, puis date la plus proche, puis ligne la plus récente du journal. */
    private static Comparator<PropositionCandidate> preference(LocalDate journee) {
        return Comparator.comparing(PropositionCandidate::retiree)
                .thenComparingLong(p -> Math.abs(ChronoUnit.DAYS.between(journee, p.date())))
                .thenComparing(Comparator.comparingInt(PropositionCandidate::ligne).reversed())
                .thenComparingLong(PropositionCandidate::id);
    }
}
