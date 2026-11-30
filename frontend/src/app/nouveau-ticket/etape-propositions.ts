import { NgTemplateOutlet } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, computed, inject, input, output, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';

import { Api, PropositionsParMatch, RapportImport, problemeDe } from '../core/api';
import { CotePipe, lireDecimal } from '../core/format';
import { Brouillon } from './brouillon';
import {
  cleMatch,
  cleProposition,
  estRetiree,
  filtrerGroupes,
  libelleJour,
  libelleSynchro,
  matchsConnus,
  nombreCochees,
  nombreRetirees,
  separerTermines,
  sportsDisponibles,
} from './calculs-ticket';

const SPORTS_USUELS = ['Football', 'Tennis', 'Rugby'];

interface MessageSynchro {
  niveau: 'succes' | 'danger' | 'avertissement';
  texte: string;
}

/**
 * Étape 1 (SPEC §8) : propositions de la journée groupées par match, cases à cocher, sélection perso. Les matchs sont
 * pliés par défaut (un match avec une proposition cochée reste déplié) ; les matchs dont toutes les propositions ont
 * un résultat vont dans une section repliée « Matchs terminés » en bas de liste.
 */
@Component({
  selector: 'app-etape-propositions',
  imports: [ReactiveFormsModule, CotePipe, NgTemplateOutlet],
  templateUrl: './etape-propositions.html',
  styleUrl: './etape-propositions.scss',
})
export class EtapePropositions {
  private readonly api = inject(Api);
  protected readonly brouillon = inject(Brouillon);

  readonly groupes = input.required<PropositionsParMatch[]>();
  readonly journeeCourante = input<string | null>(null);
  readonly dernierImport = input<RapportImport | null>(null);

  /** Une synchronisation vient de réussir (ou d'échouer) : l'écran recharge propositions et dernier import. */
  readonly synchronise = output<void>();
  readonly continuer = output<void>();

  protected readonly sportFiltre = signal<string | null>(null);
  protected readonly afficherRetirees = signal(false);
  protected readonly persoOuvert = signal(false);
  protected readonly synchroEnCours = signal(false);
  protected readonly messageSynchro = signal<MessageSynchro | null>(null);
  private readonly maintenant = signal(Date.now());

  protected readonly sports = computed(() => sportsDisponibles(this.groupes()));
  protected readonly sportsPerso = computed(() => {
    const connus = this.sports();
    const manquants = SPORTS_USUELS.filter((s) => !connus.some((c) => c.toLowerCase() === s.toLowerCase()));
    return [...connus, ...manquants];
  });
  protected readonly nbRetirees = computed(() => nombreRetirees(this.groupes()));
  protected readonly matchs = computed(() => matchsConnus(this.groupes()));
  protected readonly groupesVisibles = computed(() =>
    filtrerGroupes(this.groupes(), {
      sport: this.sportFiltre(),
      afficherRetirees: this.afficherRetirees(),
      cochees: this.brouillon.propositionsCochees(),
    }),
  );
  protected readonly partition = computed(() => separerTermines(this.groupesVisibles()));
  protected readonly aJouer = computed(() => this.partition().aJouer);
  protected readonly termines = computed(() => this.partition().termines);

  /** Matchs dépliés à la main (clé = {@link cleMatch}) ; un match avec une proposition cochée est toujours déplié. */
  protected readonly ouverts = this.brouillon.matchsOuverts;
  protected readonly termineOuvert = this.brouillon.termineOuvert;
  protected readonly termineAffiche = computed(
    () => this.termineOuvert() || this.termines().some((g) => nombreCochees(g, this.brouillon.propositionsCochees()) > 0),
  );
  protected readonly toutEstOuvert = computed(
    () =>
      this.groupesVisibles().length > 0 &&
      this.groupesVisibles().every((g) => this.estOuvert(g)) &&
      (this.termines().length === 0 || this.termineAffiche()),
  );
  protected readonly selectionsPerso = computed(() => this.brouillon.selections().filter((s) => s.propositionId === null));
  /** Sélections liées d'un ticket en édition dont la proposition n'est pas dans la liste affichée (autre journée). */
  protected readonly liesHorsListe = computed(() => {
    const ids = new Set(this.groupes().flatMap((g) => g.propositions.map((p) => p.id)));
    return this.brouillon.selections().filter((s) => s.propositionId !== null && !ids.has(s.propositionId));
  });
  protected readonly libelleSynchro = computed(() => libelleSynchro(this.dernierImport(), this.maintenant()));
  protected readonly synchroEchec = computed(() => this.dernierImport()?.succes === false);

  protected readonly formPerso = inject(NonNullableFormBuilder).group({
    match: ['', Validators.required],
    sport: [''],
    marche: ['', Validators.required],
    choix: ['', Validators.required],
    cote: ['', [Validators.required, (c: { value: string }) => ((lireDecimal(c.value) ?? 0) >= 1.01 ? null : { cote: true })]],
  });

  constructor() {
    const minuteur = setInterval(() => this.maintenant.set(Date.now()), 30_000);
    inject(DestroyRef).onDestroy(() => clearInterval(minuteur));
  }

  protected nbCochees(g: PropositionsParMatch): number {
    return nombreCochees(g, this.brouillon.propositionsCochees());
  }

  protected estOuvert(g: PropositionsParMatch): boolean {
    return this.ouverts().has(cleMatch(g)) || this.nbCochees(g) > 0;
  }

  /** Plie / déplie un match ; sans effet tant qu'une de ses propositions est cochée. */
  protected basculerMatch(g: PropositionsParMatch): void {
    if (this.nbCochees(g) > 0) {
      return;
    }
    const cle = cleMatch(g);
    this.ouverts.update((ouverts) => {
      const suivant = new Set(ouverts);
      if (!suivant.delete(cle)) {
        suivant.add(cle);
      }
      return suivant;
    });
  }

  protected basculerTermines(): void {
    if (!this.termines().some((g) => this.nbCochees(g) > 0)) {
      this.termineOuvert.update((v) => !v);
    }
  }

  /** « Tout déplier / Tout replier » : agit sur tous les matchs et sur la section des matchs terminés. */
  protected toutBasculer(): void {
    if (this.toutEstOuvert()) {
      this.ouverts.set(new Set());
      this.termineOuvert.set(false);
    } else {
      this.ouverts.set(new Set(this.groupesVisibles().map(cleMatch)));
      this.termineOuvert.set(true);
    }
  }

  protected libelleCochees(n: number): string {
    return `${n} cochée${n > 1 ? 's' : ''}`;
  }

  protected cle(id: number): string {
    return cleProposition(id);
  }

  protected retiree(statut: string | null): boolean {
    return estRetiree(statut);
  }

  protected jour(date: string): string {
    return libelleJour(date, this.journeeCourante());
  }

  protected symboleResultat(resultat: string): string {
    return resultat === 'GAGNE' ? 'G' : resultat === 'PERDU' ? 'P' : resultat === 'REMBOURSE' ? 'R' : '';
  }

  protected ajouterPerso(): void {
    if (this.formPerso.invalid) {
      this.formPerso.markAllAsTouched();
      return;
    }
    const v = this.formPerso.getRawValue();
    const nom = v.match.trim();
    const connu = this.matchs().find((m) => m.match.trim().toLowerCase() === nom.toLowerCase());
    this.brouillon.ajouterPerso({
      sport: v.sport || connu?.sport || null,
      competition: connu?.competition ?? null,
      match: connu?.match ?? nom,
      marche: v.marche.trim(),
      choix: v.choix.trim(),
      cote: lireDecimal(v.cote)!,
    });
    this.formPerso.reset();
    this.persoOuvert.set(false);
  }

  protected synchroniser(): void {
    if (this.synchroEnCours()) {
      return;
    }
    this.synchroEnCours.set(true);
    this.messageSynchro.set(null);
    this.api.synchroniserJournal().subscribe({
      next: (r) => {
        this.synchroEnCours.set(false);
        this.messageSynchro.set({
          niveau: 'succes',
          texte: `Synchronisé : ${r.creees} nouvelle(s), ${r.misesAJour} mise(s) à jour.`,
        });
        this.synchronise.emit();
      },
      error: (error: unknown) => {
        this.synchroEnCours.set(false);
        this.messageSynchro.set(messageSynchroErreur(error));
        this.synchronise.emit();
      },
    });
  }
}

function messageSynchroErreur(error: unknown): MessageSynchro {
  const pb = problemeDe(error);
  if (error instanceof HttpErrorResponse) {
    if (error.status === 409 && pb?.type === 'import-en-cours') {
      return { niveau: 'avertissement', texte: 'Une synchronisation est déjà en cours, réessayez dans un instant.' };
    }
    if (error.status === 409 && pb?.type === 'import-non-configure') {
      return { niveau: 'danger', texte: `Import non configuré : ${pb.detail ?? 'journal manquant'}.` };
    }
    if (error.status === 502) {
      return { niveau: 'danger', texte: `Google Sheets est injoignable${pb?.detail ? ` : ${pb.detail}` : ''}.` };
    }
  }
  return { niveau: 'danger', texte: 'Synchronisation impossible. Réessayez.' };
}
