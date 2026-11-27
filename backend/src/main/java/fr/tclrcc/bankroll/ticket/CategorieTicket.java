package fr.tclrcc.bankroll.ticket;

import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Catégorie de ticket, liste éditable (SPEC §4.6). */
@Entity
@Table(name = "categorie_ticket")
public class CategorieTicket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 60)
    private String libelle;

    @Column(nullable = false)
    private int ordre;

    @Column(nullable = false)
    private boolean active = true;

    protected CategorieTicket() {
    }

    public CategorieTicket(String libelle, int ordre) {
        this.libelle = Objects.requireNonNull(libelle);
        this.ordre = ordre;
    }

    public Long getId() {
        return id;
    }

    public String getLibelle() {
        return libelle;
    }

    public void setLibelle(String libelle) {
        this.libelle = libelle;
    }

    public int getOrdre() {
        return ordre;
    }

    public void setOrdre(int ordre) {
        this.ordre = ordre;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }
}
