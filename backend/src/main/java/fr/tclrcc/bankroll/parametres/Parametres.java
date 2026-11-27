package fr.tclrcc.bankroll.parametres;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

import fr.tclrcc.bankroll.bankroll.domaine.LimitesMise;
import fr.tclrcc.bankroll.parametres.domaine.ModeUnite;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Paramètres de l'appli, une seule ligne d'id 1 (SPEC §4.1). */
@Entity
@Table(name = "parametres")
public class Parametres {

    public static final short ID_UNIQUE = 1;

    @Id
    private Short id = ID_UNIQUE;

    @Column(nullable = false)
    private BigDecimal capitalInitial;

    @Column(nullable = false)
    private LocalDate dateDebut;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ModeUnite modeUnite;

    @Column(nullable = false)
    private BigDecimal valeurUnite;

    private BigDecimal budgetDepotMensuel;
    private BigDecimal plafondSoiree;
    private BigDecimal stopLossMensuel;
    private BigDecimal stopLossHebdo;

    protected Parametres() {
    }

    public Parametres(BigDecimal capitalInitial, LocalDate dateDebut, ModeUnite modeUnite, BigDecimal valeurUnite) {
        this.capitalInitial = Objects.requireNonNull(capitalInitial);
        this.dateDebut = Objects.requireNonNull(dateDebut);
        this.modeUnite = Objects.requireNonNull(modeUnite);
        this.valeurUnite = Objects.requireNonNull(valeurUnite);
    }

    public LimitesMise limites() {
        return new LimitesMise(plafondSoiree, stopLossHebdo, stopLossMensuel, budgetDepotMensuel);
    }

    public Short getId() {
        return id;
    }

    public BigDecimal getCapitalInitial() {
        return capitalInitial;
    }

    public void setCapitalInitial(BigDecimal capitalInitial) {
        this.capitalInitial = capitalInitial;
    }

    public LocalDate getDateDebut() {
        return dateDebut;
    }

    public void setDateDebut(LocalDate dateDebut) {
        this.dateDebut = dateDebut;
    }

    public ModeUnite getModeUnite() {
        return modeUnite;
    }

    public void setModeUnite(ModeUnite modeUnite) {
        this.modeUnite = modeUnite;
    }

    public BigDecimal getValeurUnite() {
        return valeurUnite;
    }

    public void setValeurUnite(BigDecimal valeurUnite) {
        this.valeurUnite = valeurUnite;
    }

    public BigDecimal getBudgetDepotMensuel() {
        return budgetDepotMensuel;
    }

    public void setBudgetDepotMensuel(BigDecimal budgetDepotMensuel) {
        this.budgetDepotMensuel = budgetDepotMensuel;
    }

    public BigDecimal getPlafondSoiree() {
        return plafondSoiree;
    }

    public void setPlafondSoiree(BigDecimal plafondSoiree) {
        this.plafondSoiree = plafondSoiree;
    }

    public BigDecimal getStopLossMensuel() {
        return stopLossMensuel;
    }

    public void setStopLossMensuel(BigDecimal stopLossMensuel) {
        this.stopLossMensuel = stopLossMensuel;
    }

    public BigDecimal getStopLossHebdo() {
        return stopLossHebdo;
    }

    public void setStopLossHebdo(BigDecimal stopLossHebdo) {
        this.stopLossHebdo = stopLossHebdo;
    }
}
