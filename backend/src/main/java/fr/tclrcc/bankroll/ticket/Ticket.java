package fr.tclrcc.bankroll.ticket;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import fr.tclrcc.bankroll.bankroll.domaine.TicketBankroll;
import fr.tclrcc.bankroll.commun.domaine.JourneeDeJeu;
import fr.tclrcc.bankroll.commun.domaine.Montants;
import fr.tclrcc.bankroll.ticket.domaine.CalculCote;
import fr.tclrcc.bankroll.ticket.domaine.CalculGainNet;
import fr.tclrcc.bankroll.ticket.domaine.CalculOrigine;
import fr.tclrcc.bankroll.ticket.domaine.CoteResultat;
import fr.tclrcc.bankroll.ticket.domaine.Origine;
import fr.tclrcc.bankroll.ticket.domaine.ReglementTicket;
import fr.tclrcc.bankroll.ticket.domaine.Ressenti;
import fr.tclrcc.bankroll.ticket.domaine.SelectionsFatales;
import fr.tclrcc.bankroll.ticket.domaine.StatutDerive;
import fr.tclrcc.bankroll.ticket.domaine.StatutTicket;
import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

/**
 * Pari validé chez Betclic (SPEC §4.3). Les champs calculés (journée de jeu, statut dérivé, gain net, origine,
 * nombre de sélections) passent par les classes du domaine ; appeler {@link #recalculer()} après chaque changement
 * de sélection ou de règlement.
 */
@Entity
@Table(name = "ticket")
public class Ticket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Instant datePose;

    @Column(nullable = false)
    private LocalDate journeeJeu;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "categorie_id", nullable = false)
    private CategorieTicket categorie;

    @Column(nullable = false)
    private BigDecimal mise;

    @Column(nullable = false)
    private boolean freebet;

    @Column(nullable = false)
    private BigDecimal coteFinale;

    @Column(nullable = false)
    private boolean boost;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private StatutTicket statut = StatutTicket.EN_COURS;

    private BigDecimal montantCashOut;
    private BigDecimal gainCredite;
    private BigDecimal gainNet;

    @Column(nullable = false)
    private boolean depassementLimite;

    private String motifDepassement;
    private String note;

    @Enumerated(EnumType.STRING)
    private Ressenti ressenti;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Origine origine;

    @Column(nullable = false)
    private int nbSelections;

    @OneToMany(mappedBy = "ticket", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("ordre")
    private List<Selection> selections = new ArrayList<>();

    protected Ticket() {
    }

    public Ticket(Instant datePose, CategorieTicket categorie, BigDecimal mise, boolean freebet,
            BigDecimal coteFinale) {
        setDatePose(datePose);
        this.categorie = Objects.requireNonNull(categorie);
        this.mise = Montants.euros(mise);
        this.freebet = freebet;
        this.coteFinale = Montants.cote(coteFinale);
    }

    /** Ajoute une sélection en fin de ticket (ordre 1, 2, 3…). */
    public void ajouterSelection(Selection selection) {
        selection.rattacher(this, selections.size() + 1);
        selections.add(selection);
    }

    /**
     * Remplace la liste des sélections : celles absentes de {@code nouvelles} sont supprimées, les nouvelles ajoutées,
     * et l'ordre (1, 2, 3…) suit celui de la liste. Appeler {@link #recalculer()} ensuite.
     */
    public void remplacerSelections(List<Selection> nouvelles) {
        if (nouvelles.isEmpty()) {
            throw new IllegalArgumentException("Un ticket a au moins une sélection");
        }
        selections.removeIf(s -> !nouvelles.contains(s));
        for (int i = 0; i < nouvelles.size(); i++) {
            Selection selection = nouvelles.get(i);
            if (!selections.contains(selection)) {
                selections.add(selection);
            }
            selection.rattacher(this, i + 1);
        }
        selections.sort(java.util.Comparator.comparingInt(Selection::getOrdre));
    }

    /** Recalcule statut (sauf CASH_OUT / ANNULE manuels), gain net, origine et nombre de sélections. */
    public void recalculer() {
        if (selections.isEmpty()) {
            throw new IllegalStateException("Un ticket a au moins une sélection");
        }
        statut = StatutDerive.deriver(statut, selections.stream().map(Selection::getResultat).toList());
        if (!statut.accepteGainCredite()) {
            gainCredite = null;
        }
        gainNet = CalculGainNet.calculer(reglement()).orElse(null);
        origine = CalculOrigine.calculer(selections.stream().map(Selection::estLiee).toList());
        nbSelections = selections.size();
    }

    /** Tony encaisse un cash out : statut manuel, conservé par les recalculs suivants. */
    public void poserCashOut(BigDecimal montant) {
        this.montantCashOut = Montants.euros(montant);
        this.statut = StatutTicket.CASH_OUT;
        recalculer();
    }

    /**
     * Annule un CASH_OUT ou ANNULE posé par erreur : le montant de cash out est effacé et le statut est recalculé
     * depuis les sélections.
     */
    public void revenirAuStatutDerive() {
        this.montantCashOut = null;
        this.statut = StatutDerive.depuisSelections(selections.stream().map(Selection::getResultat).toList());
        recalculer();
    }

    /** Ticket annulé chez Betclic : statut manuel, conservé par les recalculs suivants. */
    public void annuler() {
        this.statut = StatutTicket.ANNULE;
        recalculer();
    }

    /** Dépassement de limite accepté par Tony (SPEC §6). */
    public void accepterDepassement(String motif) {
        if (motif == null || motif.isBlank()) {
            throw new IllegalArgumentException("Motif de dépassement obligatoire");
        }
        this.depassementLimite = true;
        this.motifDepassement = motif.strip();
    }

    /** Cote recalculée si des sélections sont annulées (SPEC §5.3), à afficher comme « estimée ». */
    public Optional<BigDecimal> coteEstimee() {
        return CalculCote.estimeeApresAnnulation(coteFinale,
                selections.stream().map(s -> new CoteResultat(s.getCote(), s.getResultat())).toList());
    }

    public Optional<Selection> selectionFataleSeule() {
        return SelectionsFatales.fataleSeule(statut, selections, Selection::getResultat);
    }

    public ReglementTicket reglement() {
        return new ReglementTicket(statut, mise, freebet, coteFinale, montantCashOut, gainCredite);
    }

    public TicketBankroll versBankroll() {
        return new TicketBankroll(journeeJeu, statut, mise, freebet, gainNet);
    }

    @PrePersist
    void avantInsertion() {
        recalculer();
    }

    public Long getId() {
        return id;
    }

    public Instant getDatePose() {
        return datePose;
    }

    /** Met aussi à jour la journée de jeu (SPEC §3). */
    public void setDatePose(Instant datePose) {
        this.datePose = Objects.requireNonNull(datePose);
        this.journeeJeu = JourneeDeJeu.de(datePose);
    }

    public LocalDate getJourneeJeu() {
        return journeeJeu;
    }

    public CategorieTicket getCategorie() {
        return categorie;
    }

    public void setCategorie(CategorieTicket categorie) {
        this.categorie = Objects.requireNonNull(categorie);
    }

    public BigDecimal getMise() {
        return mise;
    }

    public void setMise(BigDecimal mise) {
        this.mise = Montants.euros(mise);
    }

    public boolean isFreebet() {
        return freebet;
    }

    public void setFreebet(boolean freebet) {
        this.freebet = freebet;
    }

    public BigDecimal getCoteFinale() {
        return coteFinale;
    }

    public void setCoteFinale(BigDecimal coteFinale) {
        this.coteFinale = Montants.cote(coteFinale);
    }

    public boolean isBoost() {
        return boost;
    }

    public void setBoost(boolean boost) {
        this.boost = boost;
    }

    public StatutTicket getStatut() {
        return statut;
    }

    public BigDecimal getMontantCashOut() {
        return montantCashOut;
    }

    public BigDecimal getGainCredite() {
        return gainCredite;
    }

    /** Montant réellement crédité par Betclic ; prime sur le calcul (SPEC §5.1). */
    public void setGainCredite(BigDecimal gainCredite) {
        this.gainCredite = Montants.eurosOuNull(gainCredite);
    }

    public BigDecimal getGainNet() {
        return gainNet;
    }

    public boolean isDepassementLimite() {
        return depassementLimite;
    }

    public String getMotifDepassement() {
        return motifDepassement;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public Ressenti getRessenti() {
        return ressenti;
    }

    public void setRessenti(Ressenti ressenti) {
        this.ressenti = ressenti;
    }

    public Origine getOrigine() {
        return origine;
    }

    public int getNbSelections() {
        return nbSelections;
    }

    public List<Selection> getSelections() {
        return Collections.unmodifiableList(selections);
    }
}
