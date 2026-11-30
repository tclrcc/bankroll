import { HttpClient, httpResource } from '@angular/common/http';
import { Location } from '@angular/common';
import { Component, computed, effect, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { map } from 'rxjs';

import { Categorie, LectureCapture, PropositionsParMatch, RapportImport, Resume } from '../core/api';
import { Brouillon } from './brouillon';
import { EtatCapture, journalPerime } from './etat-capture';
import { EtatMise } from './etat-mise';
import { EtapeMise } from './etape-mise';
import { EtapePropositions } from './etape-propositions';
import { VerificationCapture } from './verification-capture';
import { ZoneCapture } from './zone-capture';

/**
 * « Nouveau ticket » (SPEC §8). L'étape courante vit dans l'URL ({@code ?etape=2}) pour que le bouton retour du
 * téléphone ramène à l'étape 1 sans perdre le brouillon. Une capture lue (SPEC §13) passe d'abord par la
 * vérification ({@code ?etape=verification}).
 */
@Component({
  selector: 'app-nouveau-ticket',
  imports: [EtapePropositions, EtapeMise, VerificationCapture, ZoneCapture, RouterLink],
  providers: [Brouillon, EtatMise, EtatCapture],
  templateUrl: './nouveau-ticket.html',
  styleUrl: './nouveau-ticket.scss',
})
export class NouveauTicket {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly location = inject(Location);
  private readonly brouillon = inject(Brouillon);
  private readonly capture = inject(EtatCapture);
  private readonly http = inject(HttpClient);
  private avance = false;

  protected readonly propositions = httpResource<PropositionsParMatch[]>(() => 'api/propositions');
  protected readonly resume = httpResource<Resume>(() => 'api/bankroll/resume');
  protected readonly categories = httpResource<Categorie[]>(() => 'api/categories?actives=true');
  protected readonly dernierImport = httpResource<RapportImport | null>(() => 'api/import/dernier');

  private readonly etapeUrl = toSignal(this.route.queryParamMap.pipe(map((p) => p.get('etape'))), { initialValue: null });
  protected readonly etape = computed<1 | 2 | 'verification'>(() => {
    const demandee = this.etapeUrl();
    if (this.brouillon.selections().length === 0 || (demandee !== '2' && demandee !== 'verification')) {
      return 1;
    }
    // Une sélection lue incomplète ne passe pas à l'étape 2 : retour à la vérification.
    if (this.capture.lecture() !== null && (demandee === 'verification' || !this.capture.complete())) {
      return 'verification';
    }
    return demandee === '2' ? 2 : 1;
  });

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

  constructor() {
    // L'URL suit l'écran : sans cela, compléter une cote ferait passer à l'étape 2 en pleine frappe.
    effect(() => {
      if (this.etape() === 'verification' && this.etapeUrl() === '2') {
        void this.router.navigate([], {
          relativeTo: this.route,
          queryParams: { etape: 'verification' },
          replaceUrl: true,
        });
      }
    });
  }

  protected apresSynchro(): void {
    this.propositions.reload();
    this.dernierImport.reload();
  }

  /** Capture lue : brouillon rempli, puis vérification (la liste est rechargée si le journal a changé entre-temps). */
  protected captureLue(lecture: LectureCapture): void {
    if (!journalPerime(lecture, this.groupes())) {
      this.verifier(lecture);
      return;
    }
    this.http.get<PropositionsParMatch[]>('api/propositions').subscribe({
      next: (groupes) => {
        this.propositions.set(groupes);
        this.verifier(lecture);
      },
      // Sans la liste à jour, les sélections introuvables restent perso.
      error: () => this.verifier(lecture),
    });
  }

  private verifier(lecture: LectureCapture): void {
    this.capture.demarrer(lecture, this.groupes());
    this.avance = true;
    void this.router.navigate([], { relativeTo: this.route, queryParams: { etape: 'verification' } });
  }

  protected abandonnerCapture(): void {
    this.capture.abandonner();
    this.avance = false;
    void this.router.navigate([], { relativeTo: this.route, queryParams: { etape: null }, replaceUrl: true });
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
