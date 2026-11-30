import { httpResource } from '@angular/common/http';
import { Location } from '@angular/common';
import { Component, computed, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { map } from 'rxjs';

import { Categorie, PropositionsParMatch, RapportImport, Resume } from '../core/api';
import { Brouillon } from './brouillon';
import { EtatMise } from './etat-mise';
import { EtapeMise } from './etape-mise';
import { EtapePropositions } from './etape-propositions';

/**
 * « Nouveau ticket » (SPEC §8). L'étape courante vit dans l'URL ({@code ?etape=2}) pour que le bouton retour du
 * téléphone ramène à l'étape 1 sans perdre le brouillon.
 */
@Component({
  selector: 'app-nouveau-ticket',
  imports: [EtapePropositions, EtapeMise, RouterLink],
  providers: [Brouillon, EtatMise],
  templateUrl: './nouveau-ticket.html',
  styleUrl: './nouveau-ticket.scss',
})
export class NouveauTicket {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly location = inject(Location);
  private readonly brouillon = inject(Brouillon);
  private avance = false;

  protected readonly propositions = httpResource<PropositionsParMatch[]>(() => 'api/propositions');
  protected readonly resume = httpResource<Resume>(() => 'api/bankroll/resume');
  protected readonly categories = httpResource<Categorie[]>(() => 'api/categories?actives=true');
  protected readonly dernierImport = httpResource<RapportImport | null>(() => 'api/import/dernier');

  private readonly etapeUrl = toSignal(this.route.queryParamMap.pipe(map((p) => p.get('etape'))), { initialValue: null });
  protected readonly etape = computed(() => (this.etapeUrl() === '2' && this.brouillon.selections().length > 0 ? 2 : 1));

  protected readonly groupes = computed(() => (this.propositions.hasValue() ? this.propositions.value() : []));
  protected readonly journeeCourante = computed(() => {
    const r = this.resume.hasValue() ? this.resume.value() : null;
    return r?.configure ? r.journeeCourante : null;
  });
  protected readonly unite = computed(() => {
    const r = this.resume.hasValue() ? this.resume.value() : null;
    return r?.configure ? r.uniteDuMois : 0;
  });
  protected readonly resteSoiree = computed(() => {
    const r = this.resume.hasValue() ? this.resume.value() : null;
    return r?.configure ? (r.resteSoiree ?? null) : null;
  });
  protected readonly alertes = computed(() => {
    const r = this.resume.hasValue() ? this.resume.value() : null;
    return r?.configure ? r.alertes : [];
  });
  protected readonly categoriesActives = computed(() => (this.categories.hasValue() ? this.categories.value() : []));
  protected readonly chargement = computed(
    // Chargement initial seulement : un rechargement (synchro) ne doit pas détruire l'étape affichée.
    () => [this.propositions, this.resume, this.categories].some((r) => r.status() === 'loading'),
  );
  protected readonly erreurChargement = computed(
    () => this.propositions.error() !== undefined || this.resume.error() !== undefined || this.categories.error() !== undefined,
  );
  protected readonly dernier = computed(() => (this.dernierImport.hasValue() ? this.dernierImport.value() : null));

  protected apresSynchro(): void {
    this.propositions.reload();
    this.dernierImport.reload();
  }

  protected versEtape2(): void {
    this.avance = true;
    void this.router.navigate([], { relativeTo: this.route, queryParams: { etape: 2 } });
  }

  protected versEtape1(): void {
    if (this.avance) {
      this.location.back();
    } else {
      void this.router.navigate([], { relativeTo: this.route, queryParams: { etape: null }, replaceUrl: true });
    }
  }
}
