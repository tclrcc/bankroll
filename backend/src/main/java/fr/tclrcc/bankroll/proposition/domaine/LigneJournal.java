package fr.tclrcc.bankroll.proposition.domaine;

/** Résultat de la lecture d'une ligne du journal. */
public sealed interface LigneJournal {

    int ligneSource();

    record Valide(PropositionLue proposition) implements LigneJournal {
        @Override
        public int ligneSource() {
            return proposition.ligneSource();
        }
    }

    /** Ligne ignorée, comptée dans le rapport d'import avec sa raison. */
    record Ignoree(int ligneSource, String raison) implements LigneJournal {
    }
}
