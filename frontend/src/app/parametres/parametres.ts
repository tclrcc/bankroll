import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { AbstractControl, NonNullableFormBuilder, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';

import { Api, ModeUnite, ParametresRequete, problemeDe } from '../core/api';
import { Configuration } from '../core/configuration';
import { aujourdhuiParis, lireDecimal, versSaisie } from '../core/format';
import { ParametresCategories } from './categories';
import { ParametresImport } from './etat-import';

function decimalPositif(control: AbstractControl<string>): ValidationErrors | null {
  const v = lireDecimal(control.value);
  return v !== null && v > 0 ? null : { decimalPositif: true };
}

function decimalPositifOuNul(control: AbstractControl<string>): ValidationErrors | null {
  const v = lireDecimal(control.value);
  return v !== null && v >= 0 ? null : { decimalPositifOuNul: true };
}

/** Limite facultative : vide = non appliquée, sinon un montant strictement positif. */
function decimalPositifOuVide(control: AbstractControl<string>): ValidationErrors | null {
  if ((control.value ?? '').trim() === '') {
    return null;
  }
  return decimalPositif(control);
}

/** Saisie facultative → montant, ou null si le champ est vide (limite retirée). */
function limite(saisie: string): number | null {
  return saisie.trim() === '' ? null : lireDecimal(saisie);
}

/**
 * Paramètres (SPEC §4.1) : capital, date de début, unité, puis le cadre de mise (SPEC §6) : budget dépôts,
 * plafond soirée, stop-loss hebdo et mensuel. Sous le formulaire : catégories, état du dernier import et bouton
 * « Synchroniser » (SPEC §8) ; ces sections n'apparaissent qu'une fois l'appli configurée (au premier lancement le
 * seul geste utile est de saisir capital et unité, et le journal n'est pas encore consulté).
 */
@Component({
  selector: 'app-parametres',
  imports: [ReactiveFormsModule, RouterLink, ParametresCategories, ParametresImport],
  templateUrl: './parametres.html',
  styleUrl: './parametres.scss',
})
export class Parametres implements OnInit {
  private readonly api = inject(Api);
  private readonly configuration = inject(Configuration);
  private readonly router = inject(Router);

  protected readonly form = inject(NonNullableFormBuilder).group({
    capitalInitial: ['', [Validators.required, decimalPositifOuNul]],
    dateDebut: [aujourdhuiParis(), Validators.required],
    modeUnite: ['FIXE' as ModeUnite],
    valeurUnite: ['', [Validators.required, decimalPositif]],
    budgetDepotMensuel: ['', decimalPositifOuVide],
    plafondSoiree: ['', decimalPositifOuVide],
    stopLossHebdo: ['', decimalPositifOuVide],
    stopLossMensuel: ['', decimalPositifOuVide],
  });
  protected readonly chargement = signal(true);
  protected readonly premierLancement = signal(true);
  protected readonly enCours = signal(false);
  protected readonly erreur = signal<string | null>(null);

  ngOnInit(): void {
    this.api.parametres().subscribe({
      next: (p) => {
        if (p.configure) {
          this.premierLancement.set(false);
          this.form.setValue({
            capitalInitial: versSaisie(p.capitalInitial),
            dateDebut: p.dateDebut,
            modeUnite: p.modeUnite,
            valeurUnite: versSaisie(p.valeurUnite),
            budgetDepotMensuel: p.budgetDepotMensuel === null ? '' : versSaisie(p.budgetDepotMensuel),
            plafondSoiree: p.plafondSoiree === null ? '' : versSaisie(p.plafondSoiree),
            stopLossHebdo: p.stopLossHebdo === null ? '' : versSaisie(p.stopLossHebdo),
            stopLossMensuel: p.stopLossMensuel === null ? '' : versSaisie(p.stopLossMensuel),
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
      budgetDepotMensuel: limite(v.budgetDepotMensuel),
      plafondSoiree: limite(v.plafondSoiree),
      stopLossMensuel: limite(v.stopLossMensuel),
      stopLossHebdo: limite(v.stopLossHebdo),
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
