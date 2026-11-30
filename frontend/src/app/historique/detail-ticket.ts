import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';

import { ReglementTicket } from '../a-regler/reglement-ticket';
import { Api, Ticket, problemeDe } from '../core/api';
import { CotePipe, EurosPipe, classeGain, formatDateHeure, formatJour } from '../core/format';
import { Toast } from '../core/toast';
import { LIBELLES_ORIGINE, LIBELLES_RESSENTI } from './libelles';

/** Détail d'un ticket (SPEC §8) : règlement, modification, suppression avec confirmation. */
@Component({
  selector: 'app-detail-ticket',
  imports: [RouterLink, ReglementTicket, CotePipe, EurosPipe],
  templateUrl: './detail-ticket.html',
  styleUrl: './detail-ticket.scss',
})
export class DetailTicket implements OnInit {
  private readonly api = inject(Api);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly toast = inject(Toast);

  protected readonly ticket = signal<Ticket | null>(null);
  protected readonly chargement = signal(true);
  protected readonly erreur = signal<string | null>(null);
  protected readonly confirmation = signal(false);
  protected readonly suppressionEnCours = signal(false);
  protected readonly erreurSuppression = signal<string | null>(null);

  protected readonly titre = computed(() => {
    const t = this.ticket();
    return t ? (t.nbSelections > 1 ? `Combiné ×${t.nbSelections}` : 'Simple') : 'Ticket';
  });
  protected readonly origine = computed(() => LIBELLES_ORIGINE[this.ticket()?.origine ?? 'PERSO']);
  protected readonly ressenti = computed(() => {
    const r = this.ticket()?.ressenti;
    return r ? LIBELLES_RESSENTI[r] : null;
  });
  protected readonly gain = classeGain;
  protected readonly dateHeure = formatDateHeure;
  protected readonly jour = formatJour;

  ngOnInit(): void {
    const id = Number(this.route.snapshot.paramMap.get('id'));
    this.api.ticket(id).subscribe({
      next: (t) => {
        this.ticket.set(t);
        this.chargement.set(false);
      },
      error: () => {
        this.erreur.set('Ticket introuvable ou illisible.');
        this.chargement.set(false);
      },
    });
  }

  protected supprimer(): void {
    const t = this.ticket();
    if (!t || this.suppressionEnCours()) {
      return;
    }
    this.suppressionEnCours.set(true);
    this.erreurSuppression.set(null);
    this.api.supprimerTicket(t.id).subscribe({
      next: () => {
        this.toast.afficher('Ticket supprimé');
        void this.router.navigate(['/historique']);
      },
      error: (error: unknown) => {
        this.suppressionEnCours.set(false);
        this.erreurSuppression.set(problemeDe(error)?.detail ?? 'Suppression impossible. Réessayez.');
      },
    });
  }
}
