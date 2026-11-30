package fr.tclrcc.bankroll.bankroll;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Réponse de {@code GET /api/bankroll/resume} : {@code { configure: false }} tant que rien n'est configuré. */
public sealed interface ResumeReponse {

    boolean configure();

    record NonConfigure(boolean configure) implements ResumeReponse {
        public NonConfigure() {
            this(false);
        }
    }

    /**
     * @param uniteDuMois    unité de la journée de jeu courante (SPEC §5.5)
     * @param aRegler        nombre de tickets EN_COURS
     * @param depassementsDuMois nombre de tickets (journée de jeu) et de dépôts (date) du mois enregistrés avec
     *                       « Je dépasse volontairement ma limite » (SPEC §6)
     * @param alertes        stop-loss hebdo / mensuel atteints (bandeau permanent jusqu'à la fin de la période)
     * @param resteSoiree    plafond soirée − mises non freebet non annulées de la journée de jeu courante (négatif
     *                       si dépassé) ; null sans plafond. Alerte préventive de l'étape 2 : le 409 reste le
     *                       contrôle final
     */
    record Configure(
            boolean configure,
            LocalDate journeeCourante,
            BigDecimal bankrollCourante,
            BigDecimal disponible,
            BigDecimal misesEngagees,
            BigDecimal soldeFreebet,
            BigDecimal uniteDuMois,
            Bilan bilanJour,
            Bilan bilanSemaine,
            Bilan bilanMois,
            long aRegler,
            long depassementsDuMois,
            List<Alerte> alertes,
            BigDecimal resteSoiree) implements ResumeReponse {
    }

    /**
     * Résultat net des tickets réglés d'une période de journées de jeu (bornes incluses). Il <b>inclut les gains
     * freebet</b> (comme la bankroll courante) ; le ROI de SPEC §5.6 les exclura.
     */
    record Bilan(LocalDate du, LocalDate au, BigDecimal gainNet, int nbTicketsRegles) {
    }

    /** Alerte active ; {@code jusquau} = dernière journée de jeu de la période concernée. */
    record Alerte(DepassementDto depassement, LocalDate jusquau) {
    }
}
