package fr.tclrcc.bankroll.stats;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import fr.tclrcc.bankroll.AbstractApiIT;

/**
 * Agrégations de {@code GET /api/stats} sur un jeu de données fixe. Les résultats attendus sont calculés à la main
 * (détail dans les commentaires). Unité fixe de 5 €, aucune limite, capital de 200 €.
 *
 * <pre>
 * Ticket  Journée  Cat.      Mise  Cote  Sélections (famille · résultat)                          Statut      Gain net
 * T0      15/10    Confiance  10   2,00  tennis perso · P                                          PERDU       −10,00
 * T1      02/11    Confiance  10   2,00  foot P1 Résultat Principal ✅ v3 · G                       GAGNE       +10,00
 * T2      03/11    Confiance  10   1,50  tennis perso Vainqueur et sets · P                         PERDU       −10,00
 * T3      04/11    Fun         5   6,00  Pa Résultat Alternative · G ; Pb Buts du match 🎯 · G ;
 *                                         tennis perso Jeux · P                                    PERDU        −5,00
 * T4      05/11    Fun         5   4,00  Pd Résultat Skill v2 · G ; Pe Buts du match · P            PERDU        −5,00
 * T5      06/11    Phare       8   3,00  foot perso Résultat · P ; foot perso Buts du match · P     PERDU        −8,00
 * T6      07/11    Phare       2  10,00  6 foot perso Résultat : 5 G + 1 A                         GAGNE       +18,00
 * T7      08/11    Confiance  10   2,00  tennis perso Vainqueur et sets · A                        REMBOURSE     0,00
 * T8      09/11    Confiance  10   3,00  FREEBET foot perso Résultat · G                           GAGNE       +20,00
 * T9      10/11    Confiance  10   2,00  foot perso Résultat · en attente                          CASH_OUT 14  +4,00
 * T10     11/11    Confiance  10   2,00  foot perso · en attente                                   EN_COURS       —
 * T11     12/11    Confiance  10   2,00  foot perso · en attente                                   ANNULE        0,00
 * </pre>
 */
class StatsApiIT extends AbstractApiIT {

    private static final String PERIODE_NOVEMBRE = "?du=2026-11-01&au=2026-11-30";

    private long confiance;
    private long phare;
    private long fun;

    @BeforeEach
    void jeuDeDonnees() {
        configurer();
        confiance = idCategorie("Confiance");
        phare = idCategorie("Phare");
        fun = idCategorie("Fun");

        post("/mouvements", "{\"date\": \"2026-11-01\", \"type\": \"DEPOT\", \"montant\": 100}").attendu(201);

        // Propositions jouées : leur résultat du journal est reporté sur la sélection à la création du ticket.
        long p1 = principale("2026-11-02", "Football", "Lens - Brest", "1N2", "Lens", "2.00", 2, "GAGNE");
        long pa = principale("2026-11-04", "Football", "Nice - Lyon", "1N2", "Nice", "1.50", 3, "GAGNE");
        long pb = principale("2026-11-04", "Football", "Nice - Lyon", "Plus de 2,5 buts", "Plus", "1.60", 4, "GAGNE");
        long pd = principale("2026-11-05", "Football", "Metz - Lille", "1N2", "Metz", "1.70", 5, "GAGNE");
        long pe = principale("2026-11-05", "Football", "Metz - Lille", "Plus de 2,5 buts", "Plus", "1.80", 6, "PERDU");
        caracteriserProposition(pa, "Alternative", "✅", "Skill v3", "Résultat");
        caracteriserProposition(pb, "Principal", "🎯", "Skill v3", "Buts du match");
        caracteriserProposition(pd, "Principal", "✅", "Skill v2", "Résultat");
        caracteriserProposition(pe, "Principal", "✅", "Skill v3", "Buts du match");

        // Propositions du journal jamais jouées : elles ne comptent que dans la comparaison théorique.
        principale("2026-11-06", "Football", "Pau - Caen", "1N2", "Pau", "2.10", 7, "GAGNE");
        principale("2026-11-08", "Football", "Sète - Gap", "1N2", "Sète", "1.80", 8, "PERDU");
        principale("2026-11-09", "Football", "Agde - Dax", "1N2", "Agde", "1.60", 9, "REMBOURSE");
        principale("2026-11-10", "Football", "Albi - Auch", "1N2", "Albi", "1.90", 10, "EN_ATTENTE");
        long alternative = principale("2026-11-10", "Football", "Foix - Tarbes", "1N2", "Foix", "1.90", 11, "GAGNE");
        caracteriserProposition(alternative, "Alternative", "✅", "Skill v3", "Résultat");
        long retiree = principale("2026-11-11", "Football", "Agen - Pau", "1N2", "Agen", "1.90", 12, "GAGNE");
        retirerDuJournal(retiree);
        principale("2026-10-20", "Football", "Ales - Nîmes", "1N2", "Ales", "1.90", 13, "PERDU");

        long t0 = ticket("2026-10-15", confiance, "10", "2.00", perso("Tennis", "Z - Y", "Vainqueur", "Z", "1.60", "Vainqueur et sets"));
        resultats(t0, "PERDU");
        long t1 = ticketAvec("2026-11-02", confiance, "10", "2.00", ", \"ressenti\": \"SUIVI_ANALYSE\"", lie(p1));
        long t2 = ticket("2026-11-03", confiance, "10", "1.50", perso("Tennis", "Moutet - Gasquet", "Vainqueur", "Moutet", "1.50", "Vainqueur et sets"));
        resultats(t2, "PERDU");
        long t3 = ticketAvec("2026-11-04", fun, "5", "6.00", ", \"ressenti\": \"CONTRE_ANALYSE\"", lie(pa), lie(pb),
                perso("Tennis", "Rune - Ruud", "Total jeux", "Plus de 22,5", "1.90", "Jeux"));
        resultatsParOrdre(t3, "GAGNE", "GAGNE", "PERDU");
        long t4 = ticketAvec("2026-11-05", fun, "5", "4.00", ", \"ressenti\": \"SUIVI_ANALYSE\"", lie(pd), lie(pe));
        long t5 = ticketAvec("2026-11-06", phare, "8", "3.00", ", \"ressenti\": \"SANS_AVIS\"",
                perso("Football", "Rennes - Brest", "1N2", "Rennes", "1.80", "Résultat"),
                perso("Football", "Rennes - Brest", "Plus de 2,5 buts", "Plus", "1.70", "Buts du match"));
        resultats(t5, "PERDU");
        long t6 = ticketAvec("2026-11-07", phare, "2", "10.00", "",
                perso("Football", "M1 - M2", "1N2", "M1", "1.30", "Résultat"),
                perso("Football", "M3 - M4", "1N2", "M3", "1.30", "Résultat"),
                perso("Football", "M5 - M6", "1N2", "M5", "1.30", "Résultat"),
                perso("Football", "M7 - M8", "1N2", "M7", "1.30", "Résultat"),
                perso("Football", "M9 - M10", "1N2", "M9", "1.30", "Résultat"),
                perso("Football", "M11 - M12", "1N2", "M11", "1.30", "Résultat"));
        resultatsParOrdre(t6, "GAGNE", "GAGNE", "GAGNE", "GAGNE", "GAGNE", "ANNULE");
        long t7 = ticket("2026-11-08", confiance, "10", "2.00", perso("Tennis", "Q - R", "Vainqueur", "Q", "1.50", "Vainqueur et sets"));
        resultats(t7, "ANNULE");
        long t8 = ticketAvec("2026-11-09", confiance, "10", "3.00", ", \"freebet\": true",
                perso("Football", "F1 - F2", "1N2", "F1", "1.70", "Résultat"));
        resultats(t8, "GAGNE");
        long t9 = ticket("2026-11-10", confiance, "10", "2.00", perso("Football", "G1 - G2", "1N2", "G1", "1.70", "Résultat"));
        post("/tickets/" + t9 + "/cash-out", "{\"montant\": 14}").attendu(200);
        ticket("2026-11-11", confiance, "10", "2.00", perso("Football", "H1 - H2", "1N2", "H1", "1.70", "Résultat"));
        long t11 = ticket("2026-11-12", confiance, "10", "2.00", perso("Football", "I1 - I2", "1N2", "I1", "1.70", "Résultat"));
        post("/tickets/" + t11 + "/annulation", null).attendu(200);
        assertThat(t4).isPositive(); // T4 est réglé par les résultats du journal
    }

    // ---- aides ----

    private long principale(String date, String sport, String match, String marche, String choix, String cote,
            int ligne, String resultat) {
        long id = proposition(date, sport, match, marche, choix, cote, ligne);
        if (!"EN_ATTENTE".equals(resultat)) {
            resultatProposition(id, resultat);
        }
        return id;
    }

    private static String lie(long propositionId) {
        return "{\"propositionId\": " + propositionId + "}";
    }

    private static String perso(String sport, String match, String marche, String choix, String cote, String famille) {
        return """
                {"sport": "%s", "match": "%s", "marche": "%s", "choix": "%s", "cote": %s, "famille": "%s"}"""
                .formatted(sport, match, marche, choix, cote, famille);
    }

    private long ticket(String jour, long categorie, String mise, String cote, String... selections) {
        return ticketAvec(jour, categorie, mise, cote, "", selections);
    }

    private long ticketAvec(String jour, long categorie, String mise, String cote, String extras, String... selections) {
        return post("/tickets", """
                {"datePose": "%sT19:30:00Z", "categorieId": %d, "mise": %s, "coteFinale": %s %s,
                 "selections": [%s]}""".formatted(jour, categorie, mise, cote, extras, String.join(",", selections)))
                .attendu(201).<Integer>lire("$.ticket.id");
    }

    private void resultats(long ticket, String resultat) {
        for (int selection : get("/tickets/" + ticket).<List<Integer>>lire("$.selections[*].id")) {
            put("/tickets/" + ticket + "/selections/" + selection + "/resultat",
                    "{\"resultat\": \"" + resultat + "\"}").attendu(200);
        }
    }

    private void resultatsParOrdre(long ticket, String... resultats) {
        List<Integer> selections = get("/tickets/" + ticket).lire("$.selections[*].id");
        for (int i = 0; i < resultats.length; i++) {
            put("/tickets/" + ticket + "/selections/" + selections.get(i) + "/resultat",
                    "{\"resultat\": \"" + resultats[i] + "\"}").attendu(200);
        }
    }

    private Rep stats(String requete) {
        return get("/stats" + requete).attendu(200);
    }

    /** Ligne d'un tableau par {@code cle}. */
    private static String ligne(String tableau, String cle) {
        return tableau + "[?(@.cle=='" + cle + "')]";
    }

    private static void verifierTickets(Rep r, String tableau, String cle, int nb, int gagnes, int perdus, int cashOut,
            int rembourses, String mises, String gain, String roi, String taux) {
        String l = ligne(tableau, cle);
        assertThat(r.<List<Integer>>lire(l + ".nbTickets")).as(cle + " nbTickets").containsExactly(nb);
        assertThat(r.<List<Integer>>lire(l + ".nbGagnes")).as(cle + " nbGagnes").containsExactly(gagnes);
        assertThat(r.<List<Integer>>lire(l + ".nbPerdus")).as(cle + " nbPerdus").containsExactly(perdus);
        assertThat(r.<List<Integer>>lire(l + ".nbCashOut")).as(cle + " nbCashOut").containsExactly(cashOut);
        assertThat(r.<List<Integer>>lire(l + ".nbRembourses")).as(cle + " nbRembourses").containsExactly(rembourses);
        assertThat(nombre(r, l + ".mises")).as(cle + " mises").isEqualByComparingTo(mises);
        assertThat(nombre(r, l + ".gainNet")).as(cle + " gainNet").isEqualByComparingTo(gain);
        verifierRatio(r, l + ".roi", roi, cle + " roi");
        verifierRatio(r, l + ".tauxReussite", taux, cle + " taux");
    }

    /** Valeur unique d'un chemin JSONPath à filtre (qui renvoie toujours une liste) ; null si la valeur est null. */
    private static java.math.BigDecimal nombre(Rep r, String chemin) {
        List<Object> valeurs = r.lire(chemin);
        assertThat(valeurs).as(chemin).hasSize(1);
        return valeurs.getFirst() == null ? null : new java.math.BigDecimal(String.valueOf(valeurs.getFirst()));
    }

    private static void verifierRatio(Rep r, String chemin, String attendu, String message) {
        if (attendu == null) {
            assertThat(nombre(r, chemin)).as(message).isNull();
        } else {
            assertThat(nombre(r, chemin)).as(message).isEqualByComparingTo(attendu);
        }
    }

    // ---- tests ----

    @Test
    void bilanGlobalDuMoisHorsFreebetsEnCoursEtAnnules() {
        Rep r = stats(PERIODE_NOVEMBRE);

        assertThat(r.texte("$.du")).isEqualTo("2026-11-01");
        assertThat(r.texte("$.au")).isEqualTo("2026-11-30");
        // Réglés non freebet : T1 G, T2 P, T3 P, T4 P, T5 P, T6 G, T7 R, T9 CO = 8 tickets, 2 gagnés, 4 perdus,
        // 1 cash out, 1 remboursé. Mises 10+10+5+5+8+2+10+10 = 60 ; gains +10−10−5−5−8+18+0+4 = +4.
        // ROI 4/60 = 0,0667 ; taux de réussite 2/(2+4+1) = 0,2857 (le remboursé est exclu).
        assertThat(r.texte("$.global.cle")).isEqualTo("Total");
        assertThat(r.<Integer>lire("$.global.nbTickets")).isEqualTo(8);
        assertThat(r.<Integer>lire("$.global.nbGagnes")).isEqualTo(2);
        assertThat(r.<Integer>lire("$.global.nbPerdus")).isEqualTo(4);
        assertThat(r.<Integer>lire("$.global.nbCashOut")).isEqualTo(1);
        assertThat(r.<Integer>lire("$.global.nbRembourses")).isEqualTo(1);
        assertThat(r.montant("$.global.mises")).isEqualByComparingTo("60.00");
        assertThat(r.montant("$.global.gainNet")).isEqualByComparingTo("4.00");
        assertThat(r.montant("$.global.roi")).isEqualByComparingTo("0.0667");
        assertThat(r.montant("$.global.tauxReussite")).isEqualByComparingTo("0.2857");
        // Le freebet gagné (10 € @ 3,00 → +20 €) est à part.
        assertThat(r.<Integer>lire("$.freebets.nbTickets")).isEqualTo(1);
        assertThat(r.montant("$.freebets.gainNet")).isEqualByComparingTo("20.00");
    }

    @Test
    void parCategorieDansLOrdreDesCategories() {
        Rep r = stats(PERIODE_NOVEMBRE);

        assertThat(r.<List<String>>lire("$.parCategorie[*].cle")).containsExactly("Confiance", "Phare", "Fun");
        // Confiance : T1 +10, T2 −10, T7 0, T9 +4 → mises 40, gain +4, ROI 0,1000, taux 1/(1+1+1) = 0,3333.
        verifierTickets(r, "$.parCategorie", "Confiance", 4, 1, 1, 1, 1, "40.00", "4.00", "0.1000", "0.3333");
        // Phare : T5 −8, T6 +18 → mises 10, gain +10, ROI 1,0000, taux 1/2.
        verifierTickets(r, "$.parCategorie", "Phare", 2, 1, 1, 0, 0, "10.00", "10.00", "1.0000", "0.5000");
        // Fun : T3 −5, T4 −5 → mises 10, gain −10, ROI −1,0000, taux 0.
        verifierTickets(r, "$.parCategorie", "Fun", 2, 0, 2, 0, 0, "10.00", "-10.00", "-1.0000", "0.0000");
    }

    @Test
    void parNombreDeSelections() {
        Rep r = stats(PERIODE_NOVEMBRE);

        assertThat(r.<List<String>>lire("$.parNombreSelections[*].cle")).containsExactly("1", "2", "3", "5+");
        // 1 : T1, T2, T7, T9 (même bilan que Confiance). 2 : T4 + T5 → mises 13, gain −13.
        verifierTickets(r, "$.parNombreSelections", "1", 4, 1, 1, 1, 1, "40.00", "4.00", "0.1000", "0.3333");
        verifierTickets(r, "$.parNombreSelections", "2", 2, 0, 2, 0, 0, "13.00", "-13.00", "-1.0000", "0.0000");
        verifierTickets(r, "$.parNombreSelections", "3", 1, 0, 1, 0, 0, "5.00", "-5.00", "-1.0000", "0.0000");
        // 5+ : T6 (6 sélections) → mise 2, gain +18, ROI 18/2 = 9,0000.
        verifierTickets(r, "$.parNombreSelections", "5+", 1, 1, 0, 0, 0, "2.00", "18.00", "9.0000", "1.0000");
    }

    @Test
    void parOrigineEtParRessenti() {
        Rep r = stats(PERIODE_NOVEMBRE);

        assertThat(r.<List<String>>lire("$.parOrigine[*].cle")).containsExactly("SKILL", "PERSO", "MIXTE");
        // SKILL : T1 +10, T4 −5 → mises 15, gain +5, ROI 0,3333, taux 1/2.
        verifierTickets(r, "$.parOrigine", "SKILL", 2, 1, 1, 0, 0, "15.00", "5.00", "0.3333", "0.5000");
        // PERSO : T2 −10, T5 −8, T6 +18, T7 0, T9 +4 → mises 40, gain +4, ROI 0,1000, taux 1/(1+2+1) = 0,25.
        verifierTickets(r, "$.parOrigine", "PERSO", 5, 1, 2, 1, 1, "40.00", "4.00", "0.1000", "0.2500");
        // MIXTE : T3 −5.
        verifierTickets(r, "$.parOrigine", "MIXTE", 1, 0, 1, 0, 0, "5.00", "-5.00", "-1.0000", "0.0000");

        assertThat(r.<List<String>>lire("$.parRessenti[*].cle"))
                .containsExactly("SUIVI_ANALYSE", "CONTRE_ANALYSE", "SANS_AVIS", "AUCUN");
        verifierTickets(r, "$.parRessenti", "SUIVI_ANALYSE", 2, 1, 1, 0, 0, "15.00", "5.00", "0.3333", "0.5000");
        verifierTickets(r, "$.parRessenti", "CONTRE_ANALYSE", 1, 0, 1, 0, 0, "5.00", "-5.00", "-1.0000", "0.0000");
        verifierTickets(r, "$.parRessenti", "SANS_AVIS", 1, 0, 1, 0, 0, "8.00", "-8.00", "-1.0000", "0.0000");
        // Sans ressenti : T2 −10, T6 +18, T7 0, T9 +4 → mises 32, gain +12, ROI 0,3750, taux 1/(1+1+1).
        verifierTickets(r, "$.parRessenti", "AUCUN", 4, 1, 1, 1, 1, "32.00", "12.00", "0.3750", "0.3333");
    }

    private static void verifierSelections(Rep r, String tableau, String cle, int gagnees, int perdues, int annulees,
            String taux) {
        String l = ligne(tableau, cle);
        assertThat(r.<List<Integer>>lire(l + ".nbGagnees")).as(cle + " gagnées").containsExactly(gagnees);
        assertThat(r.<List<Integer>>lire(l + ".nbPerdues")).as(cle + " perdues").containsExactly(perdues);
        assertThat(r.<List<Integer>>lire(l + ".nbAnnulees")).as(cle + " annulées").containsExactly(annulees);
        verifierRatio(r, l + ".tauxReussite", taux, cle + " taux sélections");
    }

    private static void verifierSimples(Rep r, String tableau, String cle, int nb, int gagnes, int perdus,
            int cashOut, int rembourses, String mises, String gain, String roi, String taux) {
        String l = ligne(tableau, cle) + ".simples";
        assertThat(r.<List<Integer>>lire(l + ".nbTickets")).as(cle + " simples").containsExactly(nb);
        assertThat(r.<List<Integer>>lire(l + ".nbGagnes")).containsExactly(gagnes);
        assertThat(r.<List<Integer>>lire(l + ".nbPerdus")).containsExactly(perdus);
        assertThat(r.<List<Integer>>lire(l + ".nbCashOut")).containsExactly(cashOut);
        assertThat(r.<List<Integer>>lire(l + ".nbRembourses")).containsExactly(rembourses);
        assertThat(nombre(r, l + ".mises")).as(cle + " simples mises").isEqualByComparingTo(mises);
        assertThat(nombre(r, l + ".gainNet")).as(cle + " simples gain").isEqualByComparingTo(gain);
        verifierRatio(r, l + ".roi", roi, cle + " simples roi");
        verifierRatio(r, l + ".tauxReussite", taux, cle + " simples taux");
    }

    @Test
    void parFamille() {
        Rep r = stats(PERIODE_NOVEMBRE);

        // Tri : sélections jouées (G+P) décroissant, puis libellé : 9, 3, puis Jeux et Vainqueur et sets à 1.
        assertThat(r.<List<String>>lire("$.parFamille[*].cle"))
                .containsExactly("Résultat", "Buts du match", "Jeux", "Vainqueur et sets");
        // Résultat : G = T1, Pa, Pd, 5 de T6 = 8 ; P = T5 (1) ; A = 1 de T6 ; taux 8/9 = 0,8889.
        // T9 (cash out, sélection en attente) ne compte dans aucun taux de sélection.
        verifierSelections(r, "$.parFamille", "Résultat", 8, 1, 1, "0.8889");
        // Tickets simples « Résultat » : T1 (GAGNE +10) et T9 (CASH_OUT +4) → mises 20, gain +14, ROI 0,7000, taux 1/2.
        verifierSimples(r, "$.parFamille", "Résultat", 2, 1, 0, 1, 0, "20.00", "14.00", "0.7000", "0.5000");
        // Buts du match : G = Pb ; P = Pe, T5 (2) ; taux 1/3. Aucun ticket simple.
        verifierSelections(r, "$.parFamille", "Buts du match", 1, 2, 0, "0.3333");
        verifierSimples(r, "$.parFamille", "Buts du match", 0, 0, 0, 0, 0, "0.00", "0.00", null, null);
        verifierSelections(r, "$.parFamille", "Jeux", 0, 1, 0, "0.0000");
        // Vainqueur et sets : P = T2 ; A = T7 ; simples T2 (−10) et T7 (0) → mises 20, gain −10, ROI −0,5000, taux 0.
        verifierSelections(r, "$.parFamille", "Vainqueur et sets", 0, 1, 1, "0.0000");
        verifierSimples(r, "$.parFamille", "Vainqueur et sets", 2, 0, 1, 0, 1, "20.00", "-10.00", "-0.5000", "0.0000");
    }

    @Test
    void parSportVersionDeSkillEtNiveauDuPari() {
        Rep r = stats(PERIODE_NOVEMBRE);

        assertThat(r.<List<String>>lire("$.parSport[*].cle")).containsExactly("Football", "Tennis");
        // Football : G = T1, Pa, Pb, Pd, 5 de T6 = 9 ; P = Pe, T5 (2) = 3 ; A = 1 ; taux 9/12 = 0,75.
        verifierSelections(r, "$.parSport", "Football", 9, 3, 1, "0.7500");
        verifierSimples(r, "$.parSport", "Football", 2, 1, 0, 1, 0, "20.00", "14.00", "0.7000", "0.5000");
        // Tennis : P = T2, T3 (Jeux) ; A = T7.
        verifierSelections(r, "$.parSport", "Tennis", 0, 2, 1, "0.0000");
        verifierSimples(r, "$.parSport", "Tennis", 2, 0, 1, 0, 1, "20.00", "-10.00", "-0.5000", "0.0000");

        // Les sélections perso n'ont pas de version de skill : « Perso ».
        assertThat(r.<List<String>>lire("$.parVersionSkill[*].cle")).containsExactly("Perso", "Skill v3", "Skill v2");
        // Perso : G = 5 (T6) ; P = T2, T3 Jeux, T5 ×2 = 4 ; A = T6, T7 ; taux 5/9 = 0,5556.
        verifierSelections(r, "$.parVersionSkill", "Perso", 5, 4, 2, "0.5556");
        // Simples perso : T2 (−10), T7 (0), T9 (+4) → mises 30, gain −6, ROI −0,2000, taux 0/(0+1+1) = 0.
        verifierSimples(r, "$.parVersionSkill", "Perso", 3, 0, 1, 1, 1, "30.00", "-6.00", "-0.2000", "0.0000");
        // Skill v3 : G = T1, Pa, Pb ; P = Pe ; taux 3/4. Skill v2 : G = Pd ; taux 1.
        verifierSelections(r, "$.parVersionSkill", "Skill v3", 3, 1, 0, "0.7500");
        verifierSimples(r, "$.parVersionSkill", "Skill v3", 1, 1, 0, 0, 0, "10.00", "10.00", "1.0000", "1.0000");
        verifierSelections(r, "$.parVersionSkill", "Skill v2", 1, 0, 0, "1.0000");

        assertThat(r.<List<String>>lire("$.parNiveauPari[*].cle")).containsExactly("Perso", "✅", "🎯");
        verifierSelections(r, "$.parNiveauPari", "✅", 3, 1, 0, "0.7500");
        verifierSelections(r, "$.parNiveauPari", "🎯", 1, 0, 0, "1.0000");
    }

    @Test
    void selectionsFatalesSeules() {
        Rep r = stats(PERIODE_NOVEMBRE);

        // Combinés réglés : T3 (PERDU, fatale = Jeux), T4 (PERDU, fatale = Pe), T5 (PERDU, deux perdues : aucune
        // fatale), T6 (GAGNE). Combinés perdus : 3.
        assertThat(r.<Integer>lire("$.fatales.nbCombinesPerdus")).isEqualTo(3);

        // Par famille, sélections G/P en combiné : Résultat = Pa, Pd, T5, 5 de T6 = 8 (0 fatale) ;
        // Buts du match = Pb, Pe, T5 = 3 (1 fatale : Pe) ; Jeux = 1 (1 fatale).
        // Tri : fatales décroissant, puis effectif décroissant.
        assertThat(r.<List<String>>lire("$.fatales.parFamille[*].cle")).containsExactly("Buts du match", "Jeux", "Résultat");
        assertThat(r.<List<Integer>>lire("$.fatales.parFamille[*].nbFatales")).containsExactly(1, 1, 0);
        assertThat(r.<List<Integer>>lire("$.fatales.parFamille[*].nbEnCombine")).containsExactly(3, 1, 8);
        assertThat(r.montant("$.fatales.parFamille[0].taux")).isEqualByComparingTo("0.3333");
        assertThat(r.montant("$.fatales.parFamille[1].taux")).isEqualByComparingTo("1.0000");
        assertThat(r.montant("$.fatales.parFamille[2].taux")).isEqualByComparingTo("0.0000");

        // Par marché : « Plus de 2,5 buts » = Pb, Pe, T5 = 3 (1 fatale) ; « Total jeux » = 1 (1) ; « 1N2 » = 8 (0).
        assertThat(r.<List<String>>lire("$.fatales.parMarche[*].cle"))
                .containsExactly("Plus de 2,5 buts", "Total jeux", "1N2");
        assertThat(r.<List<Integer>>lire("$.fatales.parMarche[*].nbFatales")).containsExactly(1, 1, 0);
        assertThat(r.<List<Integer>>lire("$.fatales.parMarche[*].nbEnCombine")).containsExactly(3, 1, 8);

        // Par statut de proposition : Perso = Jeux, T5 ×2, 5 de T6 = 8 (1 fatale : Jeux) ; Principal = Pb, Pd, Pe = 3
        // (1 fatale : Pe) ; Alternative = Pa = 1 (0).
        assertThat(r.<List<String>>lire("$.fatales.parStatutProposition[*].cle"))
                .containsExactly("Perso", "Principal", "Alternative");
        assertThat(r.<List<Integer>>lire("$.fatales.parStatutProposition[*].nbFatales")).containsExactly(1, 1, 0);
        assertThat(r.<List<Integer>>lire("$.fatales.parStatutProposition[*].nbEnCombine")).containsExactly(8, 3, 1);
        assertThat(r.montant("$.fatales.parStatutProposition[0].taux")).isEqualByComparingTo("0.1250");
        assertThat(r.montant("$.fatales.parStatutProposition[1].taux")).isEqualByComparingTo("0.3333");
    }

    @Test
    void comparaisonTheoriqueDesPropositionsPrincipalEnSimpleAUneUnite() {
        Rep r = stats(PERIODE_NOVEMBRE);

        // Propositions « Principal » du 01/11 au 30/11, vues au dernier import, avec une cote et un résultat G/P/R :
        //   G : P1 @2,00 → 5,00 ; Pb @1,60 → 3,00 ; Pd @1,70 → 3,50 ; « Pau » @2,10 → 5,50   (4 gagnées)
        //   P : Pe, « Sète » → −5,00 chacune                                                 (2 perdues)
        //   R : « Agde » → 0                                                                 (1 remboursée)
        // Exclues : Pa (Alternative), « Albi » (en attente), « Foix » (Alternative), « Agen » (retirée du journal),
        // « Ales » (octobre). 7 propositions × 5 € = 35,00 € misés ; gain 17,00 − 10,00 = +7,00 ; ROI 0,2000.
        assertThat(r.<Integer>lire("$.theorique.nbPropositions")).isEqualTo(7);
        assertThat(r.<Integer>lire("$.theorique.nbGagnees")).isEqualTo(4);
        assertThat(r.<Integer>lire("$.theorique.nbPerdues")).isEqualTo(2);
        assertThat(r.<Integer>lire("$.theorique.nbRemboursees")).isEqualTo(1);
        assertThat(r.montant("$.theorique.mises")).isEqualByComparingTo("35.00");
        assertThat(r.montant("$.theorique.gainTheorique")).isEqualByComparingTo("7.00");
        assertThat(r.montant("$.theorique.roiTheorique")).isEqualByComparingTo("0.2000");
        // Réel : +4,00 € (ROI 0,0667) ; écart réel − théorique = −3,00 €.
        assertThat(r.montant("$.theorique.gainReel")).isEqualByComparingTo("4.00");
        assertThat(r.montant("$.theorique.roiReel")).isEqualByComparingTo("0.0667");
        assertThat(r.montant("$.theorique.ecart")).isEqualByComparingTo("-3.00");
    }

    @Test
    void courbeDeBankrollDuMois() {
        Rep r = stats(PERIODE_NOVEMBRE);

        // Avant le 1er novembre : 200 − 10 (T0 perdu le 15/10) = 190,00.
        assertThat(r.montant("$.courbe.depart")).isEqualByComparingTo("190.00");
        // Fin de journée, freebets et mouvements compris : +100 (dépôt 01/11) → 290 ; T1 +10 → 300 ; T2 −10 → 290 ;
        // T3 −5 → 285 ; T4 −5 → 280 ; T5 −8 → 272 ; T6 +18 → 290 ; T7 0 → 290 ; T8 freebet +20 → 310 ; T9 +4 → 314 ;
        // le ticket en cours du 11/11 ne donne pas de point ; l'annulé du 12/11 (gain 0) en donne un.
        assertThat(r.<List<String>>lire("$.courbe.points[*].date")).containsExactly("2026-11-01", "2026-11-02",
                "2026-11-03", "2026-11-04", "2026-11-05", "2026-11-06", "2026-11-07", "2026-11-08", "2026-11-09",
                "2026-11-10", "2026-11-12");
        List<Object> valeurs = r.lire("$.courbe.points[*].bankroll");
        assertThat(valeurs).extracting(v -> new java.math.BigDecimal(String.valueOf(v)))
                .usingComparatorForType(java.math.BigDecimal::compareTo, java.math.BigDecimal.class)
                .containsExactly(new java.math.BigDecimal("290"), new java.math.BigDecimal("300"),
                        new java.math.BigDecimal("290"), new java.math.BigDecimal("285"),
                        new java.math.BigDecimal("280"), new java.math.BigDecimal("272"),
                        new java.math.BigDecimal("290"), new java.math.BigDecimal("290"),
                        new java.math.BigDecimal("310"), new java.math.BigDecimal("314"),
                        new java.math.BigDecimal("314"));
    }

    @Test
    void sansBornesLaPeriodeCommenceAuPremierEvenement() {
        Rep r = stats("");

        assertThat(r.<Object>lire("$.du")).isNull();
        assertThat(r.<Object>lire("$.au")).isNull();
        // T0 (−10 €, octobre) entre dans le bilan : 9 tickets, gain −6, mises 70.
        assertThat(r.<Integer>lire("$.global.nbTickets")).isEqualTo(9);
        assertThat(r.montant("$.global.mises")).isEqualByComparingTo("70.00");
        assertThat(r.montant("$.global.gainNet")).isEqualByComparingTo("-6.00");
        assertThat(r.montant("$.global.roi")).isEqualByComparingTo("-0.0857"); // −6/70
        // Courbe : départ à 200 € (capital), premier point le 15/10 à 190 €.
        assertThat(r.montant("$.courbe.depart")).isEqualByComparingTo("200.00");
        assertThat(r.texte("$.courbe.points[0].date")).isEqualTo("2026-10-15");
        assertThat(r.montant("$.courbe.points[0].bankroll")).isEqualByComparingTo("190.00");
        // La proposition « Ales » (perdue le 20/10) entre dans la comparaison : 8 propositions, gain 7 − 5 = +2.
        assertThat(r.<Integer>lire("$.theorique.nbPropositions")).isEqualTo(8);
        assertThat(r.montant("$.theorique.gainTheorique")).isEqualByComparingTo("2.00");
    }

    @Test
    void periodeSansTicketRegleDonneDesTableauxVides() {
        Rep r = stats("?du=2026-12-01&au=2026-12-31");

        assertThat(r.<Integer>lire("$.global.nbTickets")).isZero();
        assertThat(r.montant("$.global.gainNet")).isEqualByComparingTo("0.00");
        assertThat(r.<Object>lire("$.global.roi")).isNull();
        assertThat(r.<Object>lire("$.global.tauxReussite")).isNull();
        assertThat(r.<List<Object>>lire("$.parCategorie")).isEmpty();
        assertThat(r.<List<Object>>lire("$.parFamille")).isEmpty();
        assertThat(r.<List<Object>>lire("$.fatales.parFamille")).isEmpty();
        assertThat(r.<Integer>lire("$.theorique.nbPropositions")).isZero();
        assertThat(r.<Object>lire("$.theorique.roiTheorique")).isNull();
        // La courbe n'a pas de point mais son point de départ est la bankroll à la veille : 314,00.
        assertThat(r.<List<Object>>lire("$.courbe.points")).isEmpty();
        assertThat(r.montant("$.courbe.depart")).isEqualByComparingTo("314.00");
    }

    @Test
    void periodeALEnversEtDateInvalideSontRefusees() {
        get("/stats?du=2026-11-30&au=2026-11-01").problem(400);
        get("/stats?du=hier").problem(400);
    }
}
