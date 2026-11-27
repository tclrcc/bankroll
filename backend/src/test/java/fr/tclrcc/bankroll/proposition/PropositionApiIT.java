package fr.tclrcc.bankroll.proposition;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import fr.tclrcc.bankroll.AbstractApiIT;

class PropositionApiIT extends AbstractApiIT {

    @Test
    void groupeParMatchSurLaJourneeEtLeJourVoisin() {
        proposition("2026-11-26", "Foot", "Lille - Nice", "Résultat", "Lille", "1.90", 2);
        long psg1 = proposition("2026-11-27", "Foot", "PSG - OM", "Plus de 2,5 buts", "Oui", "1.81", 3);
        long psg2 = proposition("2026-11-27", "Foot", "PSG - OM", "Résultat", "PSG", "1.55", 4);
        proposition("2026-11-27", "Tennis", "Sinner - Alcaraz", "Vainqueur", "Sinner", "1.70", 5);
        proposition("2026-11-28", "Foot", "Lyon - Monaco", "BTTS", "Oui", "1.75", 6);
        proposition("2026-11-25", "Foot", "Trop tôt", "Résultat", "A", "2.00", 7);
        proposition("2026-11-29", "Foot", "Trop tard", "Résultat", "B", "2.00", 8);

        Rep r = get("/propositions?journee=2026-11-27").attendu(200);

        assertThat(r.<List<String>>lire("$[*].match"))
                .containsExactly("Lille - Nice", "PSG - OM", "Sinner - Alcaraz", "Lyon - Monaco");
        assertThat(r.<List<Integer>>lire("$[1].propositions[*].id")).containsExactly((int) psg1, (int) psg2);
        assertThat(r.texte("$[1].propositions[0].marche")).isEqualTo("Plus de 2,5 buts");
        assertThat(r.montant("$[1].propositions[0].cote")).isEqualByComparingTo("1.81");
        assertThat(r.texte("$[1].propositions[0].statutProposition")).isEqualTo("Principal");
        assertThat(r.texte("$[1].propositions[0].niveauPari")).isEqualTo("✅");
        assertThat(r.texte("$[1].propositions[0].versionSkill")).isEqualTo("Skill v3");
        assertThat(r.texte("$[1].propositions[0].resultat")).isEqualTo("EN_ATTENTE");
    }

    @Test
    void filtreSurLeSportEtIgnoreCeQuiAQuitteLeJournal() {
        proposition("2026-11-27", "Foot", "PSG - OM", "Résultat", "PSG", "1.55", 2);
        proposition("2026-11-27", "Tennis", "Sinner - Alcaraz", "Vainqueur", "Sinner", "1.70", 3);
        long retiree = proposition("2026-11-27", "Foot", "Lens - Brest", "Résultat", "Lens", "1.60", 4);
        retirerDuJournal(retiree);

        assertThat(get("/propositions?journee=2026-11-27&sport=tennis").<List<String>>lire("$[*].match"))
                .containsExactly("Sinner - Alcaraz");
        assertThat(get("/propositions?journee=2026-11-27").<List<String>>lire("$[*].match"))
                .containsExactly("PSG - OM", "Sinner - Alcaraz");
    }

    @Test
    void journeeVideOuInvalide() {
        assertThat(get("/propositions?journee=2026-11-27").attendu(200).corps()).isEqualTo("[]");
        get("/propositions?journee=demain").problem(400);
    }

    @Test
    void sansJourneeRenvoieLaJourneeDeJeuEnCours() {
        assertThat(get("/propositions").attendu(200).corps()).isEqualTo("[]");
    }
}
