import { Component, inject, input, output, signal } from '@angular/core';

import { Api, ResultatSelection, SelectionTicket, Ticket, problemeDe } from '../core/api';
import { CotePipe, EurosPipe, classeGain, lireDecimal, versSaisie } from '../core/format';

export const LIBELLES_STATUT: Record<string, string> = {
  EN_COURS: 'En cours',
  GAGNE: 'Gagné',
  PERDU: 'Perdu',
  REMBOURSE: 'Remboursé',
  CASH_OUT: 'Cash out',
  ANNULE: 'Annulé',
};

/**
 * Règlement d'un ticket (SPEC §8, « À régler ») : G / P / A par sélection en un tap, cote estimée, statut et gain net,
 * gain crédité, cash out. Partagé par « À régler » et le détail de l'Historique : chaque appel renvoie le ticket mis à
 * jour via {@code ticketChange}.
 */
@Component({
  selector: 'app-reglement-ticket',
  imports: [CotePipe, EurosPipe],
  templateUrl: './reglement-ticket.html',
  styleUrl: './reglement-ticket.scss',
  host: { '[attr.aria-busy]': 'occupe()' },
})
export class ReglementTicket {
  private readonly api = inject(Api);

  readonly ticket = input.required<Ticket>();
  /** Détail de l'Historique : métadonnées de chaque sélection et badge « fatale ». */
  readonly detail = input(false);
  /** Le serveur a répondu : ticket recalculé (statut, gain net, sélections). */
  readonly ticketChange = output<Ticket>();

  protected readonly occupe = signal(false);
  protected readonly cashOutOuvert = signal(false);
  protected readonly erreur = signal<string | null>(null);
  protected readonly gain = classeGain;

  protected readonly boutons: { resultat: ResultatSelection; lettre: string; libelle: string }[] = [
    { resultat: 'GAGNE', lettre: 'G', libelle: 'Gagné' },
    { resultat: 'PERDU', lettre: 'P', libelle: 'Perdu' },
    { resultat: 'ANNULE', lettre: 'A', libelle: 'Annulé' },
  ];

  protected readonly present = (valeur: string | null): boolean => !!valeur;

  protected libelleStatut(t: Ticket): string {
    return LIBELLES_STATUT[t.statut] ?? t.statut;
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
    this.appliquer(this.api.regler(t.id, s.id, cible));
  }

  protected validerCashOut(t: Ticket, saisie: string): void {
    const montant = lireDecimal(saisie);
    if (montant === null) {
      this.erreur.set('Montant de cash out invalide.');
      return;
    }
    this.cashOutOuvert.set(false);
    this.appliquer(this.api.cashOut(t.id, montant));
  }

  protected annulerCashOut(t: Ticket): void {
    this.appliquer(this.api.revenirAuStatutDerive(t.id));
  }

  protected validerGainCredite(t: Ticket, saisie: string): void {
    const vide = saisie.trim() === '';
    const montant = lireDecimal(saisie);
    if (!vide && montant === null) {
      this.erreur.set('Montant crédité invalide.');
      return;
    }
    this.appliquer(this.api.gainCredite(t.id, vide ? null : montant));
  }

  private appliquer(appel: ReturnType<Api['regler']>): void {
    if (this.occupe()) {
      return;
    }
    this.occupe.set(true);
    this.erreur.set(null);
    appel.subscribe({
      next: (maj) => {
        this.ticketChange.emit(maj);
        this.occupe.set(false);
      },
      error: (error: unknown) => {
        this.occupe.set(false);
        this.erreur.set(problemeDe(error)?.detail ?? 'Mise à jour impossible. Réessayez.');
      },
    });
  }
}
