package fr.tclrcc.bankroll.proposition;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

import fr.tclrcc.bankroll.proposition.domaine.PropositionLue;
import fr.tclrcc.bankroll.proposition.domaine.ResultatProposition;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Copie en lecture seule d'une ligne du journal Google Sheets (SPEC §4.5). */
@Entity
@Table(name = "proposition")
public class Proposition {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 80)
    private String cleStable;

    @Column(name = "date_pari", nullable = false)
    private LocalDate date;

    private String sport;
    private String competition;

    @Column(name = "nom_match", nullable = false)
    private String match;

    private String marche;
    private String choix;
    private BigDecimal cote;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ResultatProposition resultat = ResultatProposition.EN_ATTENTE;

    private String commentaire;
    private String surface;
    private String niveauCompetition;
    private String statutProposition;
    private String niveauPari;
    private String versionSkill;
    private String famille;
    private Integer ligneSource;

    @Column(nullable = false)
    private boolean vueAuDernierImport = true;

    @Column(nullable = false)
    private Instant importeLe;

    protected Proposition() {
    }

    public Proposition(String cleStable, PropositionLue lue, Instant importeLe) {
        this.cleStable = Objects.requireNonNull(cleStable);
        mettreAJour(lue, importeLe);
    }

    /** Recopie la ligne du journal (upsert par clé stable). */
    public void mettreAJour(PropositionLue lue, Instant importeLe) {
        this.date = lue.date();
        this.sport = lue.sport();
        this.competition = lue.competition();
        this.match = lue.match();
        this.marche = lue.marche();
        this.choix = lue.choix();
        this.cote = lue.cote();
        this.resultat = lue.resultat();
        this.commentaire = lue.commentaire();
        this.surface = lue.surface();
        this.niveauCompetition = lue.niveauCompetition();
        this.statutProposition = lue.statutProposition();
        this.niveauPari = lue.niveauPari();
        this.versionSkill = lue.versionSkill();
        this.famille = lue.famille();
        this.ligneSource = lue.ligneSource();
        this.vueAuDernierImport = true;
        this.importeLe = Objects.requireNonNull(importeLe);
    }

    public Long getId() {
        return id;
    }

    public String getCleStable() {
        return cleStable;
    }

    public LocalDate getDate() {
        return date;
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

    public String getMarche() {
        return marche;
    }

    public String getChoix() {
        return choix;
    }

    public BigDecimal getCote() {
        return cote;
    }

    public ResultatProposition getResultat() {
        return resultat;
    }

    public String getCommentaire() {
        return commentaire;
    }

    public String getSurface() {
        return surface;
    }

    public String getNiveauCompetition() {
        return niveauCompetition;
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

    public String getFamille() {
        return famille;
    }

    public Integer getLigneSource() {
        return ligneSource;
    }

    public boolean isVueAuDernierImport() {
        return vueAuDernierImport;
    }

    public void setVueAuDernierImport(boolean vueAuDernierImport) {
        this.vueAuDernierImport = vueAuDernierImport;
    }

    public Instant getImporteLe() {
        return importeLe;
    }
}
