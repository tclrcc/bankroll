package fr.tclrcc.bankroll;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;

import liquibase.Contexts;
import liquibase.LabelExpression;
import liquibase.Liquibase;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;

/**
 * Migration 0010 (lot 10) : les sélections déjà enregistrées gardent leur cote ; celles qui sont liées à une
 * proposition prennent cette cote comme « cote proposée », les sélections perso n'en ont pas.
 */
class MigrationLot10IT {

    @Test
    void coteProposeeEgaleALaCoteActuellePourLesSelectionsLieesExistantes() throws Exception {
        try (PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17")) {
            postgres.start();
            Connection connexion = ouvrir(postgres);
            Database base = DatabaseFactory.getInstance()
                    .findCorrectDatabaseImplementation(new JdbcConnection(connexion));
            try (Liquibase liquibase = new Liquibase("db/changelog/db.changelog-master.yaml",
                    new ClassLoaderResourceAccessor(), base)) {
                liquibase.update(9, ""); // état de production avant le lot 10
                donneesExistantes(connexion);

                liquibase.update(new Contexts(), new LabelExpression());
            } // Liquibase referme sa connexion : la vérification en ouvre une autre.

            try (Connection verification = ouvrir(postgres);
                    Statement st = verification.createStatement();
                    ResultSet rs = st.executeQuery(
                            "SELECT nom_match, cote, cote_proposee, remplacant FROM selection ORDER BY id")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getString("nom_match")).isEqualTo("Lecce - Atalanta");
                assertThat(rs.getBigDecimal("cote")).isEqualByComparingTo("1.720");
                assertThat(rs.getBigDecimal("cote_proposee")).as("= cote actuelle, pas celle du journal (1,83)")
                        .isEqualByComparingTo("1.720");
                assertThat(rs.getBoolean("remplacant")).isFalse();

                assertThat(rs.next()).isTrue();
                assertThat(rs.getString("nom_match")).isEqualTo("PSG - OM");
                assertThat(rs.getBigDecimal("cote")).isEqualByComparingTo("2.000");
                assertThat(rs.getBigDecimal("cote_proposee")).as("sélection perso").isNull();
                assertThat(rs.getBoolean("remplacant")).isFalse();
                assertThat(rs.next()).isFalse();
            }
        }
    }

    private static Connection ouvrir(PostgreSQLContainer postgres) throws Exception {
        return DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
    }

    private static void donneesExistantes(Connection connexion) throws Exception {
        try (Statement st = connexion.createStatement()) {
            st.execute("""
                    INSERT INTO proposition (cle_stable, date_pari, sport, nom_match, marche, choix, cote, resultat,
                                             vue_au_dernier_import, importe_le)
                    VALUES ('k1', '2026-11-30', 'Football', 'Lecce - Atalanta', 'Buteur', 'Nikola Krstovic', 1.830,
                            'EN_ATTENTE', true, now())""");
            st.execute("""
                    INSERT INTO ticket (date_pose, journee_jeu, categorie_id, mise, freebet, cote_finale, boost,
                                        statut, depassement_limite, origine, nb_selections)
                    VALUES (now(), '2026-11-30', (SELECT min(id) FROM categorie_ticket), 0.50, false, 1.720, false,
                            'EN_COURS', false, 'SKILL', 1),
                           (now(), '2026-11-30', (SELECT min(id) FROM categorie_ticket), 5.00, false, 2.000, false,
                            'EN_COURS', false, 'PERSO', 1)""");
            st.execute("""
                    INSERT INTO selection (ticket_id, ordre, nom_match, marche, choix, cote, proposition_id)
                    SELECT t.id, 1, 'Lecce - Atalanta', 'Buteur', 'Nikola Krstovic', 1.720, p.id
                    FROM ticket t, proposition p WHERE t.cote_finale = 1.720 AND p.cle_stable = 'k1'""");
            st.execute("""
                    INSERT INTO selection (ticket_id, ordre, nom_match, marche, choix, cote)
                    SELECT t.id, 1, 'PSG - OM', 'Résultat', 'PSG', 2.000 FROM ticket t WHERE t.cote_finale = 2.000""");
        }
    }
}
