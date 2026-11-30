import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

import { Api, Ticket } from '../core/api';
import { CotePipe, EurosPipe, formatDateHeure } from '../core/format';
import { ReglementTicket } from './reglement-ticket';

/** « À régler » (SPEC §8) : tickets EN_COURS ; le règlement lui-même est dans {@link ReglementTicket}. */
@Component({
  selector: 'app-a-regler',
  imports: [RouterLink, CotePipe, EurosPipe, ReglementTicket],
  templateUrl: './a-regler.html',
  styleUrl: './a-regler.scss',
})
export class ARegler implements OnInit {
  private readonly api = inject(Api);

  protected readonly tickets = signal<Ticket[]>([]);
  protected readonly chargement = signal(true);
  protected readonly erreur = signal<string | null>(null);
  protected readonly nbEnCours = computed(() => this.tickets().filter((t) => t.statut === 'EN_COURS').length);
  protected readonly dateHeure = formatDateHeure;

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

  protected titre(t: Ticket): string {
    return t.nbSelections > 1 ? `Combiné ×${t.nbSelections}` : 'Simple';
  }

  /** Un ticket réglé reste affiché jusqu'au prochain chargement. */
  protected maj(ticket: Ticket): void {
    this.tickets.update((liste) => liste.map((x) => (x.id === ticket.id ? ticket : x)));
  }
}
