import { Injectable, inject, signal } from '@angular/core';
import { AbstractControl, NonNullableFormBuilder, ValidationErrors, Validators } from '@angular/forms';

import { Depassement, Ressenti } from '../core/api';
import { lireDecimal, versSaisie } from '../core/format';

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
}
