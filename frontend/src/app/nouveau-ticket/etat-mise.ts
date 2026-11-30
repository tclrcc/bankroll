import { Injectable, inject, signal } from '@angular/core';
import { AbstractControl, NonNullableFormBuilder, ValidationErrors, Validators } from '@angular/forms';

import { Depassement, Ressenti, Ticket } from '../core/api';
import { instantVersSaisieParis, lireDecimal, versSaisie } from '../core/format';

function coteValide(c: AbstractControl<string>): ValidationErrors | null {
  const v = lireDecimal(c.value);
  return v !== null && v >= 1.01 ? null : { cote: true };
}

function miseValide(c: AbstractControl<string>): ValidationErrors | null {
  const v = lireDecimal(c.value);
  return v !== null && v > 0 ? null : { mise: true };
}

/**
 * Saisie de l'étape 2, conservée quand on repasse par l'étape 1 (fourni par l'écran, comme {@link Brouillon}) :
 * revenir modifier les sélections ne réinitialise ni la mise, ni la catégorie, ni la note, ni la case « Je dépasse… ».
 */
@Injectable()
export class EtatMise {
  readonly form = inject(NonNullableFormBuilder).group({
    coteFinale: ['', [Validators.required, coteValide]],
    mise: ['', [Validators.required, miseValide]],
    categorieId: [0, Validators.min(1)],
    freebet: [false],
    boost: [false],
    ressenti: [null as Ressenti | null],
    note: [''],
    depassementAccepte: [false],
    motifDepassement: [''],
    /** Édition seulement : date et heure de pose à l'heure de Paris (`2026-11-27T18:30`). */
    datePose: [''],
  });

  /** Vrai dès que Tony a tapé ou choisi une mise : elle ne suit plus la catégorie (dernière mise utilisée). */
  readonly miseManuelle = signal(false);
  /** Vrai dès que Tony a saisi la cote : elle n'est plus recalculée quand les sélections changent. */
  readonly coteManuelle = signal(false);
  /** Dépassements bloquants renvoyés par le 409 : activent la case « Je dépasse volontairement ma limite ». */
  readonly depassements = signal<Depassement[]>([]);

  /**
   * Cote pré-remplie (SPEC §5.4) : suit le produit des cotes tant qu'elle n'a pas été saisie à la main. Tant
   * qu'elle est automatique elle vaut l'ancien produit, donc seul un changement de sélections la modifie.
   */
  synchroniserCote(produit: number | null): void {
    if (produit !== null && !this.coteManuelle()) {
      this.form.controls.coteFinale.setValue(versSaisie(produit));
    }
  }

  /** État complet de la saisie, pour y revenir si la lecture d'une capture est abandonnée. */
  instantane() {
    return {
      valeurs: this.form.getRawValue(),
      miseManuelle: this.miseManuelle(),
      coteManuelle: this.coteManuelle(),
      depassements: this.depassements(),
    };
  }

  restaurer(instantane: ReturnType<EtatMise['instantane']>): void {
    this.form.setValue(instantane.valeurs);
    this.miseManuelle.set(instantane.miseManuelle);
    this.coteManuelle.set(instantane.coteManuelle);
    this.depassements.set(instantane.depassements);
  }

  /**
   * Cote totale et mise lues sur une capture : elles comptent comme saisies à la main, rien ne les écrase. Une mise
   * illisible reste vide (jamais 1 unité par défaut) ; une cote totale illisible suit le produit des cotes (§5.4).
   * Un dépassement accepté pour le brouillon précédent ne vaut pas pour ce ticket.
   */
  reprendreCapture(coteTotale: number | null, mise: number | null): void {
    this.coteManuelle.set(coteTotale !== null);
    this.miseManuelle.set(true);
    this.depassements.set([]);
    this.form.patchValue({
      coteFinale: coteTotale === null ? '' : versSaisie(coteTotale),
      mise: mise === null ? '' : versSaisie(mise),
      depassementAccepte: false,
      motifDepassement: '',
    });
  }

  /** Édition : la saisie reprend le ticket ; cote et mise sont « saisies » (ne suivent plus sélections ni catégorie). */
  preremplir(ticket: Ticket): void {
    this.form.setValue({
      coteFinale: versSaisie(ticket.coteFinale),
      mise: versSaisie(ticket.mise),
      categorieId: ticket.categorie.id,
      freebet: ticket.freebet,
      boost: ticket.boost,
      ressenti: ticket.ressenti,
      note: ticket.note ?? '',
      depassementAccepte: false,
      motifDepassement: '',
      datePose: instantVersSaisieParis(ticket.datePose),
    });
    this.coteManuelle.set(true);
    this.miseManuelle.set(true);
  }
}
