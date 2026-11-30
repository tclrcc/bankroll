import { httpResource } from '@angular/common/http';
import { Location } from '@angular/common';
import { Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { map } from 'rxjs';

import { Categorie, PropositionsParMatch, RapportImport, Resume, Ticket } from '../core/api';
import { Brouillon } from '../nouveau-ticket/brouillon';
import { EtapeMise } from '../nouveau-ticket/etape-mise';
import { EtapePropositions } from '../nouveau-ticket/etape-propositions';
import { EtatMise } from '../nouveau-ticket/etat-mise';

/**
 * Modification d'un ticket (SPEC §8, Historique) avec les composants de « Nouveau ticket » : la saisie (étape 2) est
 * affichée d'abord, les sélections (étape 1) s'ouvrent par « ← Modifier » ({@code ?etape=1} dans l'URL, pour que le
 * bouton retour du téléphone revienne à la saisie sans perdre le brouillon).
 */
@Component({
  selector: 'app-edition-ticket',
  imports: [EtapePropositions, EtapeMise, RouterLink],
  providers: [Brouillon, EtatMise],
  templateUrl: './edition-ticket.html',
  styleUrl: './edition-ticket.scss',
})
export class EditionTicket {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly location = inject(Location);
  private readonly brouillon = inject(Brouillon);
  private readonly etat = inject(EtatMise);
  private avance = false;

  protected readonly id = Number(this.route.snapshot.paramMap.get('id'));

  protected readonly ticketRes = httpResource<Ticket>(() => `api/tickets/${this.id}`);
  protected readonly ticket = computed(() => (this.ticketRes.hasValue() ? this.ticketRes.value() : null));
  /** Propositions de la journée de jeu du ticket (pas forcément celle d'aujourd'hui). */
  protected readonly propositions = httpResource<PropositionsParMatch[]>(() => {
    const t = this.ticket();
    return t ? `api/propositions?journee=${t.journeeJeu}&sauf=${t.id}` : undefined;
  });
  protected readonly resume = httpResource<Resume>(() => 'api/bankroll/resume');
  protected readonly categories = httpResource<Categorie[]>(() => 'api/categories');
  protected readonly dernierImport = httpResource<RapportImport | null>(() => 'api/import/dernier');

  /** Vrai une fois brouillon et saisie remplis depuis le ticket (les composants d'étape sont alors créés). */
  protected readonly pret = signal(false);

  private readonly etapeUrl = toSignal(this.route.queryParamMap.pipe(map((p) => p.get('etape'))), { initialValue: null });
  protected readonly etape = computed(() => (this.etapeUrl() === '1' || this.brouillon.selections().length === 0 ? 1 : 2));

  protected readonly groupes = computed(() => (this.propositions.hasValue() ? this.propositions.value() : []));
  protected readonly journeeCourante = computed(() => {
    const r = this.resume.hasValue() ? this.resume.value() : null;
    return r?.configure ? r.journeeCourante : null;
  });
  protected readonly unite = computed(() => {
    const r = this.resume.hasValue() ? this.resume.value() : null;
    return r?.configure ? r.uniteDuMois : 0;
  });
  protected readonly alertes = computed(() => {
    const r = this.resume.hasValue() ? this.resume.value() : null;
    return r?.configure ? r.alertes : [];
  });
  /**
   * Le reste du jour compte déjà ce ticket : on lui rend sa propre mise s'il est de la journée courante, non freebet
   * et non annulé (le serveur l'exclut de la même façon à la revérification).
   */
  protected readonly resteSoiree = computed(() => {
    const r = this.resume.hasValue() ? this.resume.value() : null;
    const t = this.ticket();
    if (!r?.configure || r.resteSoiree == null) {
      return null;
    }
    const compte = t && t.journeeJeu === r.journeeCourante && !t.freebet && t.statut !== 'ANNULE';
    return compte ? Math.round((r.resteSoiree + t.mise) * 100) / 100 : r.resteSoiree;
  });
  /** Catégories actives, plus celle du ticket même désactivée. */
  protected readonly categoriesProposees = computed(() => {
    const courante = this.ticket()?.categorie.id;
    return (this.categories.hasValue() ? this.categories.value() : []).filter((c) => c.active || c.id === courante);
  });
  protected readonly chargement = computed(() =>
    [this.ticketRes, this.resume, this.categories].some((r) => r.status() === 'loading') && !this.pret(),
  );
  protected readonly erreurChargement = computed(
    () => this.ticketRes.error() !== undefined || this.resume.error() !== undefined || this.categories.error() !== undefined,
  );
  protected readonly dernier = computed(() => (this.dernierImport.hasValue() ? this.dernierImport.value() : null));

  constructor() {
    effect(() => {
      const t = this.ticket();
      if (t && !untracked(() => this.pret())) {
        untracked(() => {
          this.brouillon.charger(t.selections);
          this.etat.preremplir(t);
          this.pret.set(true);
        });
      }
    });
  }

  protected apresSynchro(): void {
    this.propositions.reload();
    this.dernierImport.reload();
  }

  protected versSelections(): void {
    this.avance = true;
    void this.router.navigate([], { relativeTo: this.route, queryParams: { etape: 1 } });
  }

  protected versSaisie(): void {
    if (this.avance) {
      this.location.back();
    } else {
      void this.router.navigate([], { relativeTo: this.route, queryParams: { etape: null }, replaceUrl: true });
    }
  }
}
