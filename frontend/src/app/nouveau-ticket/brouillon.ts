import { Injectable, computed, signal } from '@angular/core';

import { PropositionsParMatch, Proposition } from '../core/api';
import { SelectionChoisie, cleProposition, coteProduit } from './calculs-ticket';

/** Brouillon du ticket en cours de saisie : partagé entre l'étape 1 et l'étape 2 (fourni par l'écran). */
@Injectable()
export class Brouillon {
  private compteurPerso = 0;

  readonly selections = signal<SelectionChoisie[]>([]);
  readonly coteProduit = computed(() => coteProduit(this.selections()));
  readonly propositionsCochees = computed(
    () => new Set(this.selections().flatMap((s) => (s.propositionId !== null ? [s.propositionId] : []))),
  );

  estChoisie(cle: string): boolean {
    return this.selections().some((s) => s.cle === cle);
  }

  basculerProposition(groupe: PropositionsParMatch, p: Proposition): void {
    const cle = cleProposition(p.id);
    if (this.estChoisie(cle)) {
      this.retirer(cle);
      return;
    }
    this.selections.update((liste) => [
      ...liste,
      {
        cle,
        propositionId: p.id,
        sport: groupe.sport,
        competition: groupe.competition,
        match: groupe.match,
        marche: p.marche,
        choix: p.choix,
        cote: p.cote,
        statutProposition: p.statutProposition,
        niveauPari: p.niveauPari,
      },
    ]);
  }

  ajouterPerso(s: Omit<SelectionChoisie, 'cle' | 'propositionId' | 'statutProposition' | 'niveauPari'>): void {
    this.compteurPerso += 1;
    this.selections.update((liste) => [
      ...liste,
      { ...s, cle: `perso-${this.compteurPerso}`, propositionId: null, statutProposition: null, niveauPari: null },
    ]);
  }

  retirer(cle: string): void {
    this.selections.update((liste) => liste.filter((s) => s.cle !== cle));
  }
}
