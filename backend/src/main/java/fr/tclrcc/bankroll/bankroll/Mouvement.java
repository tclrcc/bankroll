package fr.tclrcc.bankroll.bankroll;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

import fr.tclrcc.bankroll.bankroll.domaine.MouvementBankroll;
import fr.tclrcc.bankroll.bankroll.domaine.TypeMouvement;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Argent réel entre la banque et le compte Betclic (SPEC §4.2). */
@Entity
@Table(name = "mouvement")
public class Mouvement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "date_mouvement", nullable = false)
    private LocalDate date;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TypeMouvement type;

    @Column(nullable = false)
    private BigDecimal montant;

    private String commentaire;

    @Column(nullable = false)
    private boolean depassementLimite;

    private String motifDepassement;

    protected Mouvement() {
    }

    public Mouvement(LocalDate date, TypeMouvement type, BigDecimal montant, String commentaire) {
        this.date = Objects.requireNonNull(date);
        this.type = Objects.requireNonNull(type);
        this.montant = Objects.requireNonNull(montant);
        this.commentaire = commentaire;
    }

    /** Dépôt au-delà du budget mensuel accepté par Tony (SPEC §6). */
    public void accepterDepassement(String motif) {
        if (motif == null || motif.isBlank()) {
            throw new IllegalArgumentException("Motif de dépassement obligatoire");
        }
        this.depassementLimite = true;
        this.motifDepassement = motif.strip();
    }

    public void effacerDepassement() {
        this.depassementLimite = false;
        this.motifDepassement = null;
    }

    public boolean isDepassementLimite() {
        return depassementLimite;
    }

    public String getMotifDepassement() {
        return motifDepassement;
    }

    public MouvementBankroll versDomaine() {
        return new MouvementBankroll(date, type, montant);
    }

    public Long getId() {
        return id;
    }

    public LocalDate getDate() {
        return date;
    }

    public void setDate(LocalDate date) {
        this.date = date;
    }

    public TypeMouvement getType() {
        return type;
    }

    public void setType(TypeMouvement type) {
        this.type = type;
    }

    public BigDecimal getMontant() {
        return montant;
    }

    public void setMontant(BigDecimal montant) {
        this.montant = montant;
    }

    public String getCommentaire() {
        return commentaire;
    }

    public void setCommentaire(String commentaire) {
        this.commentaire = commentaire;
    }
}
