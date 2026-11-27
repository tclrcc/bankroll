package fr.tclrcc.bankroll.importjournal;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import fr.tclrcc.bankroll.importjournal.domaine.BilanImport;
import fr.tclrcc.bankroll.importjournal.domaine.Declencheur;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;

/** Rapport d'un import du journal : date, compteurs, lignes ignorées + raisons (SPEC §7). */
@Entity
@Table(name = "rapport_import")
public class RapportImport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Instant dateImport;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Declencheur declencheur;

    @Column(nullable = false)
    private boolean succes;

    private String erreur;

    private int lues;
    private int creees;
    @Column(name = "mises_a_jour")
    private int misesAJour;
    private int inchangees;
    private int ignorees;
    private int devenuesAbsentes;
    private int resultatsReportes;

    @ElementCollection
    @CollectionTable(name = "rapport_import_ignoree", joinColumns = @JoinColumn(name = "rapport_id"))
    @OrderColumn(name = "position")
    private List<LigneIgnoree> lignesIgnorees = new ArrayList<>();

    protected RapportImport() {
    }

    static RapportImport reussi(Instant dateImport, Declencheur declencheur, BilanImport bilan) {
        RapportImport r = new RapportImport();
        r.dateImport = dateImport;
        r.declencheur = declencheur;
        r.succes = true;
        r.lues = bilan.lues();
        r.creees = bilan.creees();
        r.misesAJour = bilan.misesAJour();
        r.inchangees = bilan.inchangees();
        r.ignorees = bilan.ignorees().size();
        r.devenuesAbsentes = bilan.devenuesAbsentes();
        r.resultatsReportes = bilan.resultatsReportes();
        bilan.ignorees().forEach(i -> r.lignesIgnorees.add(new LigneIgnoree(i.ligne(), i.raison())));
        return r;
    }

    static RapportImport echec(Instant dateImport, Declencheur declencheur, String erreur) {
        RapportImport r = new RapportImport();
        r.dateImport = dateImport;
        r.declencheur = declencheur;
        r.succes = false;
        r.erreur = erreur;
        return r;
    }

    public Long getId() {
        return id;
    }

    public Instant getDateImport() {
        return dateImport;
    }

    public Declencheur getDeclencheur() {
        return declencheur;
    }

    public boolean isSucces() {
        return succes;
    }

    public String getErreur() {
        return erreur;
    }

    public int getLues() {
        return lues;
    }

    public int getCreees() {
        return creees;
    }

    public int getMisesAJour() {
        return misesAJour;
    }

    public int getInchangees() {
        return inchangees;
    }

    public int getIgnorees() {
        return ignorees;
    }

    public int getDevenuesAbsentes() {
        return devenuesAbsentes;
    }

    public int getResultatsReportes() {
        return resultatsReportes;
    }

    public List<LigneIgnoree> getLignesIgnorees() {
        return lignesIgnorees;
    }
}
