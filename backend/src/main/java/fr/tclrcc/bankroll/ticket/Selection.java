package fr.tclrcc.bankroll.ticket;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

import fr.tclrcc.bankroll.commun.domaine.Montants;
import fr.tclrcc.bankroll.proposition.Proposition;
import fr.tclrcc.bankroll.proposition.domaine.ReportResultat;
import fr.tclrcc.bankroll.proposition.domaine.ResultatProposition;
import fr.tclrcc.bankroll.ticket.domaine.Remplacant;
import fr.tclrcc.bankroll.ticket.domaine.ResultatSelection;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Une ligne d'un ticket (SPEC §4.4). */
@Entity
@Table(name = "selection")
public class Selection {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ticket_id", nullable = false)
    private Ticket ticket;

    @Column(nullable = false)
    private int ordre;

    private String sport;
    private String competition;

    @Column(name = "nom_match", nullable = false)
    private String match;

    private Instant dateMatch;

    @Column(nullable = false)
    private String marche;

    @Column(nullable = false)
    private String choix;

    /** Cote réellement prise chez Betclic (peut différer de la cote du journal, SPEC §4.4). */
    @Column(nullable = false)
    private BigDecimal cote;

    /** Snapshot de la cote du journal à la liaison ; null pour une sélection perso. */
    private BigDecimal coteProposee;

    private String famille;

    /** « Ou son remplaçant » (familles Buteur et Décisif) : le choix porte alors le suffixe correspondant. */
    @Column(nullable = false)
    private boolean remplacant;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ResultatSelection resultat = ResultatSelection.EN_ATTENTE;

    @Column(nullable = false)
    private boolean resultatImporte;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "proposition_id")
    private Proposition proposition;

    // Snapshot de la proposition au moment de la liaison (le journal peut changer ensuite).
    private String statutProposition;
    private String niveauPari;
    private String versionSkill;

    protected Selection() {
    }

    /** Sélection « perso », sans proposition liée. */
    public Selection(String sport, String competition, String match, String marche, String choix, BigDecimal cote) {
        this.sport = sport;
        this.competition = competition;
        this.match = Objects.requireNonNull(match);
        this.marche = Objects.requireNonNull(marche);
        this.choix = Objects.requireNonNull(choix);
        this.cote = Montants.cote(cote);
    }

    /** Sélection liée à une proposition, avec copie de ses champs (SPEC §4.4). */
    public static Selection depuisProposition(Proposition proposition, BigDecimal cote) {
        Selection selection = new Selection(proposition.getSport(), proposition.getCompetition(),
                proposition.getMatch(), proposition.getMarche(), proposition.getChoix(), cote);
        selection.proposition = proposition;
        selection.coteProposee = Montants.coteOuNull(proposition.getCote());
        selection.famille = proposition.getFamille();
        selection.statutProposition = proposition.getStatutProposition();
        selection.niveauPari = proposition.getNiveauPari();
        selection.versionSkill = proposition.getVersionSkill();
        return selection;
    }

    void rattacher(Ticket ticket, int ordre) {
        this.ticket = ticket;
        this.ordre = ordre;
    }

    /** Corrige les champs saisis ; les valeurs null laissent le champ inchangé. Le lien à la proposition reste. */
    public void corriger(String sport, String competition, String match, String marche, String choix,
            BigDecimal cote, String famille, Instant dateMatch) {
        if (sport != null) {
            this.sport = sport;
        }
        if (competition != null) {
            this.competition = competition;
        }
        if (match != null) {
            this.match = match;
        }
        if (marche != null) {
            this.marche = marche;
        }
        if (choix != null) {
            this.choix = choix;
        }
        if (cote != null) {
            this.cote = Montants.cote(cote);
        }
        if (famille != null) {
            this.famille = famille;
        }
        if (dateMatch != null) {
            this.dateMatch = dateMatch;
        }
    }

    /**
     * Pose ou retire la variante « + remplaçant » : le drapeau suit et le choix reçoit (ou perd) le suffixe
     * « (ou son remplaçant) ».
     */
    public void definirRemplacant(boolean remplacant) {
        this.remplacant = remplacant;
        this.choix = remplacant ? Remplacant.ajouter(choix) : Remplacant.retirer(choix);
    }

    public boolean estLiee() {
        return proposition != null;
    }

    /** Résultat saisi par Tony : n'est plus jamais écrasé par l'import (SPEC §7). */
    public void modifierResultatManuellement(ResultatSelection resultat) {
        this.resultat = Objects.requireNonNull(resultat);
        this.resultatImporte = false;
    }

    /**
     * Applique le résultat lu dans le journal, si la règle de SPEC §7 le permet.
     *
     * @return vrai si le résultat a changé (le ticket doit alors être recalculé)
     */
    public boolean appliquerResultatImporte(ResultatProposition resultatJournal) {
        return ReportResultat.aAppliquer(resultat, resultatImporte, resultatJournal)
                .map(nouveau -> {
                    this.resultat = nouveau;
                    this.resultatImporte = true;
                    return true;
                })
                .orElse(false);
    }

    public Long getId() {
        return id;
    }

    public Ticket getTicket() {
        return ticket;
    }

    public int getOrdre() {
        return ordre;
    }

    public String getSport() {
        return sport;
    }

    public String getCompetition() {
        return competition;
    }

    public String getMatch() {
        return match;
    }

    public Instant getDateMatch() {
        return dateMatch;
    }

    public void setDateMatch(Instant dateMatch) {
        this.dateMatch = dateMatch;
    }

    public String getMarche() {
        return marche;
    }

    public String getChoix() {
        return choix;
    }

    public BigDecimal getCote() {
        return cote;
    }

    public BigDecimal getCoteProposee() {
        return coteProposee;
    }

    public boolean isRemplacant() {
        return remplacant;
    }

    public String getFamille() {
        return famille;
    }

    public void setFamille(String famille) {
        this.famille = famille;
    }

    public ResultatSelection getResultat() {
        return resultat;
    }

    public boolean isResultatImporte() {
        return resultatImporte;
    }

    public Proposition getProposition() {
        return proposition;
    }

    public String getStatutProposition() {
        return statutProposition;
    }

    public String getNiveauPari() {
        return niveauPari;
    }

    public String getVersionSkill() {
        return versionSkill;
    }
}
