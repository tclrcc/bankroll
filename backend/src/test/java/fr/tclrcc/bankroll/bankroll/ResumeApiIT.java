package fr.tclrcc.bankroll.bankroll;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import org.junit.jupiter.api.Test;

import fr.tclrcc.bankroll.AbstractApiIT;
import fr.tclrcc.bankroll.commun.domaine.JourneeDeJeu;

class ResumeApiIT extends AbstractApiIT {

    private static LocalDate aujourdhui() {
        return JourneeDeJeu.de(Instant.now());
    }

    private void mouvement(LocalDate date, String type, String montant) {
        post("/mouvements", "{\"date\": \"%s\", \"type\": \"%s\", \"montant\": %s}".formatted(date, type, montant))
                .attendu(201);
    }

    private long creer(String mise, String extras) {
        return post("/tickets", simple(null, idCategorie("Confiance"), mise, "2.00", extras))
                .attendu(201).<Integer>lire("$.ticket.id");
    }

    private void regler(long ticket, String resultat) {
        int selection = get("/tickets/" + ticket).<List<Integer>>lire("$.selections[*].id").getFirst();
        put("/tickets/" + ticket + "/selections/" + selection + "/resultat", "{\"resultat\": \"" + resultat + "\"}")
                .attendu(200);
    }

    @Test
    void nonConfigureTantQueLesParametresSontAbsents() {
        Rep r = get("/bankroll/resume").attendu(200);

        assertThat(r.<Boolean>lire("$.configure")).isFalse();
        assertThat(r.corps()).isEqualTo("{\"configure\":false}");
    }

    @Test
    void resumeCompletDeLAccueil() {
        configurer(); // capital 200 €, unité 5 €
        mouvement(aujourdhui(), "DEPOT", "50");
        mouvement(aujourdhui(), "RETRAIT", "20");
        mouvement(aujourdhui(), "FREEBET_RECU", "10");
        mouvement(aujourdhui(), "AJUSTEMENT", "-5");
        long gagne = creer("10", "");
        long engage = creer("10", "");
        long freebet = creer("5", ", \"freebet\": true");
        long perdu = creer("20", "");
        regler(gagne, "GAGNE");
        regler(perdu, "PERDU");

        Rep r = get("/bankroll/resume").attendu(200);

        assertThat(r.<Boolean>lire("$.configure")).isTrue();
        assertThat(r.texte("$.journeeCourante")).isEqualTo(aujourdhui().toString());
        // 200 + 50 − 20 − 5 + 10 (gagné) − 20 (perdu) = 215
        assertThat(r.montant("$.bankrollCourante")).isEqualByComparingTo("215.00");
        assertThat(r.montant("$.misesEngagees")).as("le freebet n'engage rien").isEqualByComparingTo("10.00");
        assertThat(r.montant("$.disponible")).isEqualByComparingTo("205.00");
        assertThat(r.montant("$.soldeFreebet")).isEqualByComparingTo("5.00");
        assertThat(r.montant("$.uniteDuMois")).isEqualByComparingTo("5.00");
        assertThat(r.montant("$.bilanJour.gainNet")).isEqualByComparingTo("-10.00");
        assertThat(r.<Integer>lire("$.bilanJour.nbTicketsRegles")).isEqualTo(2);
        assertThat(r.texte("$.bilanJour.du")).isEqualTo(aujourdhui().toString());
        assertThat(r.montant("$.bilanSemaine.gainNet")).isEqualByComparingTo("-10.00");
        assertThat(r.texte("$.bilanSemaine.du")).isEqualTo(JourneeDeJeu.lundiDeLaSemaine(aujourdhui()).toString());
        assertThat(r.montant("$.bilanMois.gainNet")).isEqualByComparingTo("-10.00");
        assertThat(r.texte("$.bilanMois.au")).isEqualTo(YearMonth.from(aujourdhui()).atEndOfMonth().toString());
        assertThat(r.<Integer>lire("$.aRegler")).isEqualTo(2);
        assertThat(r.<Integer>lire("$.depassementsDuMois")).isZero();
        assertThat(r.<List<Object>>lire("$.alertes")).isEmpty();
        assertThat(engage + freebet).isPositive();
    }

    @Test
    void uniteEnPourcentageSurLaBankrollDuPremierDuMois() {
        configurer("POURCENTAGE", "2", "");
        LocalDate moisPrecedent = aujourdhui().withDayOfMonth(1).minusDays(1);
        mouvement(moisPrecedent, "DEPOT", "63"); // 263 € au 1er du mois
        mouvement(aujourdhui().withDayOfMonth(1), "DEPOT", "100"); // ce mois-ci : sans effet sur l'unité

        Rep r = get("/bankroll/resume").attendu(200);

        assertThat(r.montant("$.uniteDuMois")).isEqualByComparingTo("5.50"); // cas 19 : 5,26 → 5,50
        assertThat(r.montant("$.bankrollCourante")).isEqualByComparingTo("363.00");
    }

    @Test
    void alerteStopLossMensuelJusquALaFinDuMois() {
        configurer("FIXE", "5.00", ", \"stopLossMensuel\": 15, \"stopLossHebdo\": 100");
        long perdu = creer("20", "");
        regler(perdu, "PERDU");

        Rep r = get("/bankroll/resume").attendu(200);

        assertThat(r.<List<Object>>lire("$.alertes")).hasSize(1);
        assertThat(r.texte("$.alertes[0].depassement.type")).isEqualTo("STOP_LOSS_MENSUEL");
        assertThat(r.montant("$.alertes[0].depassement.seuil")).isEqualByComparingTo("15");
        assertThat(r.montant("$.alertes[0].depassement.valeur")).isEqualByComparingTo("20");
        assertThat(r.texte("$.alertes[0].jusquau")).isEqualTo(YearMonth.from(aujourdhui()).atEndOfMonth().toString());
    }

    @Test
    void resteSoireeDepuisLePlafondEtLesMisesDeLaJourneeCourante() {
        configurer("FIXE", "5.00", ", \"plafondSoiree\": 30");
        assertThat(get("/bankroll/resume").attendu(200).montant("$.resteSoiree")).isEqualByComparingTo("30.00");

        creer("12", "");
        creer("50", ", \"freebet\": true"); // freebet : hors plafond
        long annule = creer("7", "");
        post("/tickets/" + annule + "/annulation", null).attendu(200); // annulé : hors plafond

        assertThat(get("/bankroll/resume").attendu(200).montant("$.resteSoiree")).isEqualByComparingTo("18.00");

        creer("20", ", \"depassementAccepte\": true, \"motifDepassement\": \"envie\"");
        assertThat(get("/bankroll/resume").attendu(200).montant("$.resteSoiree"))
                .as("négatif quand le plafond est dépassé").isEqualByComparingTo("-2.00");
    }

    @Test
    void resteSoireeNulSansPlafond() {
        configurer();
        creer("12", "");

        Rep r = get("/bankroll/resume").attendu(200);

        assertThat(r.corps()).contains("\"resteSoiree\":null");
    }

    @Test
    void compteLesDepassementsDuMois() {
        configurer("FIXE", "5.00", ", \"plafondSoiree\": 15");
        creer("10", "");
        creer("10", ", \"depassementAccepte\": true, \"motifDepassement\": \"envie\"");

        Rep r = get("/bankroll/resume").attendu(200);

        assertThat(r.<Integer>lire("$.depassementsDuMois")).isEqualTo(1);
    }

    @Test
    void alerteStopLossHebdoJusquAuDimancheDeLaSemaine() {
        configurer("FIXE", "5.00", ", \"stopLossHebdo\": 15");
        long perdu = creer("20", "");
        regler(perdu, "PERDU");

        Rep r = get("/bankroll/resume").attendu(200);

        assertThat(r.<List<Object>>lire("$.alertes")).hasSize(1);
        assertThat(r.texte("$.alertes[0].depassement.type")).isEqualTo("STOP_LOSS_HEBDO");
        assertThat(r.<Boolean>lire("$.alertes[0].depassement.bloquant")).isTrue();
        assertThat(r.texte("$.alertes[0].jusquau"))
                .isEqualTo(JourneeDeJeu.lundiDeLaSemaine(aujourdhui()).plusDays(6).toString());
    }

    @Test
    void pasDAlertePourUnePerteSousLeSeuilUnTicketEnCoursOuSansLimite() {
        configurer("FIXE", "5.00", ", \"stopLossMensuel\": 15, \"stopLossHebdo\": 15");
        long petitePerte = creer("10", "");
        creer("50", "");
        regler(petitePerte, "PERDU");

        assertThat(get("/bankroll/resume").attendu(200).<List<Object>>lire("$.alertes"))
                .as("perte de 10 € < 15 € ; le ticket de 50 € est encore en cours").isEmpty();

        configurer("FIXE", "5.00", "");
        assertThat(get("/bankroll/resume").attendu(200).<List<Object>>lire("$.alertes")).isEmpty();
    }

    @Test
    void lesFreebetsNeDeclenchentNiNeCompensentLAlerte() {
        configurer("FIXE", "5.00", ", \"stopLossMensuel\": 15, \"stopLossHebdo\": 100");
        long freebetPerdu = creer("50", ", \"freebet\": true");
        long perdu = creer("20", "");
        long freebetGagne = creer("10", ", \"freebet\": true");
        regler(freebetPerdu, "PERDU");
        regler(freebetGagne, "GAGNE");

        assertThat(get("/bankroll/resume").attendu(200).<List<Object>>lire("$.alertes"))
                .as("seuls les freebets sont réglés : aucune perte réelle").isEmpty();

        regler(perdu, "PERDU");
        Rep r = get("/bankroll/resume").attendu(200);
        assertThat(r.<List<Object>>lire("$.alertes")).hasSize(1);
        assertThat(r.montant("$.alertes[0].depassement.valeur")).as("le gain freebet ne compense pas")
                .isEqualByComparingTo("20");
    }

    @Test
    void lesDeuxStopLossPeuventEtreAtteintsEnMemeTemps() {
        configurer("FIXE", "5.00", ", \"stopLossMensuel\": 15, \"stopLossHebdo\": 15");
        long perdu = creer("20", "");
        regler(perdu, "PERDU");

        Rep r = get("/bankroll/resume").attendu(200);

        assertThat(r.<List<String>>lire("$.alertes[*].depassement.type"))
                .containsExactly("STOP_LOSS_HEBDO", "STOP_LOSS_MENSUEL");
    }

    @Test
    void leCompteurDesDepassementsInclutLesTicketsAcceptesAuDelaDUnStopLossEtLesDepotsHorsBudget() {
        configurer("FIXE", "5.00", ", \"stopLossMensuel\": 15, \"budgetDepotMensuel\": 100");
        long perdu = creer("20", "");
        regler(perdu, "PERDU");
        creer("5", ", \"depassementAccepte\": true, \"motifDepassement\": \"revanche\"");
        mouvement(aujourdhui(), "DEPOT", "80");
        post("/mouvements", """
                {"date": "%s", "type": "DEPOT", "montant": 40, "depassementAccepte": true,
                 "motifDepassement": "recalage"}""".formatted(aujourdhui())).attendu(201);

        assertThat(get("/bankroll/resume").attendu(200).<Integer>lire("$.depassementsDuMois"))
                .as("1 ticket + 1 dépôt").isEqualTo(2);
    }

    @Test
    void leCompteurDesDepassementsNeCompteQueLeMoisCourant() {
        configurer("FIXE", "5.00", ", \"budgetDepotMensuel\": 100");
        LocalDate moisPrecedent = aujourdhui().withDayOfMonth(1).minusDays(1);
        mouvement(moisPrecedent.minusDays(1), "DEPOT", "90");
        post("/mouvements", """
                {"date": "%s", "type": "DEPOT", "montant": 50, "depassementAccepte": true,
                 "motifDepassement": "mois dernier"}""".formatted(moisPrecedent)).attendu(201);

        assertThat(get("/bankroll/resume").attendu(200).<Integer>lire("$.depassementsDuMois")).isZero();
    }
}
