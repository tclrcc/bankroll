import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

import { Api, ResultatSelection, SelectionTicket, Ticket, problemeDe } from '../core/api';
import { CotePipe, EurosPipe, classeGain, formatDateHeure, lireDecimal, versSaisie } from '../core/format';

const LIBELLES_STATUT: Record<string, string> = {
  EN_COURS: 'En cours',
  GAGNE: 'Gagné',
  PERDU: 'Perdu',
  REMBOURSE: 'Remboursé',
  CASH_OUT: 'Cash out',
  ANNULE: 'Annulé',
};

/** « À régler » (SPEC §8) : tickets EN_COURS, G / P / A en un tap par sélection, cash out, gain crédité. */
@Component({
  selector: 'app-a-regler',
  imports: [RouterLink, CotePipe, EurosPipe],
  templateUrl: './a-regler.html',
  styleUrl: './a-regler.scss',
})
export class ARegler implements OnInit {
  private readonly api = inject(Api);

  protected readonly tickets = signal<Ticket[]>([]);
  protected readonly chargement = signal(true);
  protected readonly erreur = signal<string | null>(null);
  /** Ticket dont une requête est en vol (boutons désactivés). */
  protected readonly occupe = signal<number | null>(null);
  protected readonly cashOutOuvert = signal<number | null>(null);
  protected readonly nbEnCours = computed(() => this.tickets().filter((t) => t.statut === 'EN_COURS').length);
  protected readonly gain = classeGain;
  protected readonly dateHeure = formatDateHeure;

  protected readonly boutons: { resultat: ResultatSelection; lettre: string; libelle: string }[] = [
    { resultat: 'GAGNE', lettre: 'G', libelle: 'Gagné' },
    { resultat: 'PERDU', lettre: 'P', libelle: 'Perdu' },
    { resultat: 'ANNULE', lettre: 'A', libelle: 'Annulé' },
  ];

  ngOnInit(): void {
    this.api.ticketsEnCours().subscribe({
      next: (page) => {
        this.tickets.set(page.contenu);
        this.chargement.set(false);
      },
      error: () => {
        this.erreur.set('Impossible de charger les tickets.');
        this.chargement.set(false);
      },
    });
  }

  protected libelleStatut(t: Ticket): string {
    return LIBELLES_STATUT[t.statut] ?? t.statut;
  }

  protected titre(t: Ticket): string {
    return t.nbSelections > 1 ? `Combiné ×${t.nbSelections}` : 'Simple';
  }

  protected accepteGainCredite(t: Ticket): boolean {
    return t.statut === 'GAGNE' || t.statut === 'REMBOURSE';
  }

  protected valeurSaisie(valeur: number | null | undefined): string {
    return valeur == null ? '' : versSaisie(valeur);
  }

  /** Un tap sur le résultat déjà posé le remet « en attente ». */
  protected regler(t: Ticket, s: SelectionTicket, resultat: ResultatSelection): void {
    const cible = s.resultat === resultat ? 'EN_ATTENTE' : resultat;
    this.appliquer(t, this.api.regler(t.id, s.id, cible));
  }

  protected validerCashOut(t: Ticket, saisie: string): void {
    const montant = lireDecimal(saisie);
    if (montant === null) {
      this.erreur.set('Montant de cash out invalide.');
      return;
    }
    this.cashOutOuvert.set(null);
    this.appliquer(t, this.api.cashOut(t.id, montant));
  }

  protected annulerCashOut(t: Ticket): void {
    this.appliquer(t, this.api.revenirAuStatutDerive(t.id));
  }

  protected validerGainCredite(t: Ticket, saisie: string): void {
    const vide = saisie.trim() === '';
    const montant = lireDecimal(saisie);
    if (!vide && montant === null) {
      this.erreur.set('Montant crédité invalide.');
      return;
    }
    this.appliquer(t, this.api.gainCredite(t.id, vide ? null : montant));
  }

  private appliquer(t: Ticket, appel: ReturnType<Api['regler']>): void {
    if (this.occupe() !== null) {
      return;
    }
    this.occupe.set(t.id);
    this.erreur.set(null);
    appel.subscribe({
      next: (maj) => {
        this.tickets.update((liste) => liste.map((x) => (x.id === maj.id ? maj : x)));
        this.occupe.set(null);
      },
      error: (error: unknown) => {
        this.occupe.set(null);
        this.erreur.set(problemeDe(error)?.detail ?? 'Mise à jour impossible. Réessayez.');
      },
    });
  }
}
