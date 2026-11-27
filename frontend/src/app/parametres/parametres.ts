import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { AbstractControl, NonNullableFormBuilder, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';

import { Api, ModeUnite, ParametresConfigures, ParametresRequete, problemeDe } from '../core/api';
import { Configuration } from '../core/configuration';
import { lireDecimal, versSaisie } from '../core/format';

function decimalPositif(control: AbstractControl<string>): ValidationErrors | null {
  const v = lireDecimal(control.value);
  return v !== null && v > 0 ? null : { decimalPositif: true };
}

function decimalPositifOuNul(control: AbstractControl<string>): ValidationErrors | null {
  const v = lireDecimal(control.value);
  return v !== null && v >= 0 ? null : { decimalPositifOuNul: true };
}

/** Paramètres minimaux du lot 5 (SPEC §4.1) : capital, date de début, unité. Limites et catégories : lot 6. */
@Component({
  selector: 'app-parametres',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './parametres.html',
  styleUrl: './parametres.scss',
})
export class Parametres implements OnInit {
  private readonly api = inject(Api);
  private readonly configuration = inject(Configuration);
  private readonly router = inject(Router);

  /** Limites déjà enregistrées, conservées telles quelles à l'enregistrement (cet écran ne les édite pas). */
  private existants: ParametresConfigures | null = null;

  protected readonly form = inject(NonNullableFormBuilder).group({
    capitalInitial: ['', [Validators.required, decimalPositifOuNul]],
    dateDebut: [aujourdhui(), Validators.required],
    modeUnite: ['FIXE' as ModeUnite],
    valeurUnite: ['', [Validators.required, decimalPositif]],
  });
  protected readonly chargement = signal(true);
  protected readonly premierLancement = signal(true);
  protected readonly enCours = signal(false);
  protected readonly erreur = signal<string | null>(null);

  ngOnInit(): void {
    this.api.parametres().subscribe({
      next: (p) => {
        if (p.configure) {
          this.existants = p;
          this.premierLancement.set(false);
          this.form.setValue({
            capitalInitial: versSaisie(p.capitalInitial),
            dateDebut: p.dateDebut,
            modeUnite: p.modeUnite,
            valeurUnite: versSaisie(p.valeurUnite),
          });
        }
        this.chargement.set(false);
      },
      error: () => {
        this.erreur.set('Impossible de charger les paramètres.');
        this.chargement.set(false);
      },
    });
  }

  protected get suffixeUnite(): string {
    return this.form.controls.modeUnite.value === 'FIXE' ? '€' : '% de la bankroll au 1er du mois';
  }

  protected enregistrer(): void {
    if (this.form.invalid || this.enCours()) {
      this.form.markAllAsTouched();
      return;
    }
    const v = this.form.getRawValue();
    const requete: ParametresRequete = {
      capitalInitial: lireDecimal(v.capitalInitial)!,
      dateDebut: v.dateDebut,
      modeUnite: v.modeUnite,
      valeurUnite: lireDecimal(v.valeurUnite)!,
      budgetDepotMensuel: this.existants?.budgetDepotMensuel ?? null,
      plafondSoiree: this.existants?.plafondSoiree ?? null,
      stopLossMensuel: this.existants?.stopLossMensuel ?? null,
      stopLossHebdo: this.existants?.stopLossHebdo ?? null,
    };
    this.enCours.set(true);
    this.erreur.set(null);
    this.api.enregistrerParametres(requete).subscribe({
      next: () => {
        this.configuration.marquerConfigure();
        this.enCours.set(false);
        void this.router.navigate(['/']);
      },
      error: (error: unknown) => {
        this.enCours.set(false);
        this.erreur.set(
          error instanceof HttpErrorResponse && error.status === 400
            ? (problemeDe(error)?.detail ?? 'Valeurs invalides.')
            : 'Enregistrement impossible. Réessayez.',
        );
      },
    });
  }
}

/** Date du jour au format AAAA-MM-JJ, fuseau Europe/Paris. */
function aujourdhui(): string {
  return new Intl.DateTimeFormat('sv-SE', { timeZone: 'Europe/Paris' }).format(new Date());
}
