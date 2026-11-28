import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, ReactiveFormsModule, ValidationErrors, ValidatorFn, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { merge } from 'rxjs';

import { Api, Depassement, Mouvement, MouvementRequete, TypeMouvement, problemeDe } from '../core/api';
import {
  EurosPipe,
  aujourdhuiParis,
  classeGain,
  formatEuros,
  formatJour,
  lireMontantSigne,
  versSaisie,
} from '../core/format';

const TYPES: { valeur: TypeMouvement; libelle: string }[] = [
  { valeur: 'DEPOT', libelle: 'Dépôt' },
  { valeur: 'RETRAIT', libelle: 'Retrait' },
  { valeur: 'FREEBET_RECU', libelle: 'Freebet reçu' },
  { valeur: 'AJUSTEMENT', libelle: 'Ajustement' },
];

/** Montant > 0, sauf pour un AJUSTEMENT : signé et non nul (SPEC §4.2). */
const montantSelonType: ValidatorFn = (groupe): ValidationErrors | null => {
  const type = groupe.get('type')?.value as TypeMouvement;
  const montant = lireMontantSigne(groupe.get('montant')?.value as string);
  if (montant === null) {
    return { montant: true };
  }
  return type === 'AJUSTEMENT' ? (montant !== 0 ? null : { montant: true }) : montant > 0 ? null : { montant: true };
};

/**
 * Écran Mouvements (SPEC §8) : dépôts, retraits, freebets reçus, ajustements. Un dépôt qui dépasse le budget mensuel
 * (SPEC §6) est refusé par l'API (409) : le bandeau rouge apparaît dans le formulaire avec la case « Je dépasse
 * volontairement ma limite » et le motif, comme pour un ticket.
 */
@Component({
  selector: 'app-mouvements',
  imports: [ReactiveFormsModule, RouterLink, EurosPipe],
  templateUrl: './mouvements.html',
  styleUrl: './mouvements.scss',
})
export class Mouvements implements OnInit {
  private readonly api = inject(Api);

  protected readonly types = TYPES;
  protected readonly gain = classeGain;
  protected readonly jour = formatJour;

  protected readonly liste = signal<Mouvement[]>([]);
  protected readonly chargement = signal(true);
  protected readonly erreurListe = signal<string | null>(null);
  protected readonly enCours = signal(false);
  protected readonly erreur = signal<string | null>(null);
  protected readonly confirmation = signal<string | null>(null);
  /** Mouvement en cours de modification (null : nouveau mouvement). */
  protected readonly edition = signal<number | null>(null);
  /** Mouvement dont la suppression attend une confirmation. */
  protected readonly suppression = signal<number | null>(null);
  /** Dépassements bloquants renvoyés par le 409 : affichent la case « Je dépasse… » et le motif. */
  protected readonly depassements = signal<Depassement[]>([]);

  protected readonly form = inject(NonNullableFormBuilder).group(
    {
      type: ['DEPOT' as TypeMouvement],
      date: [aujourdhuiParis(), Validators.required],
      montant: ['', Validators.required],
      commentaire: [''],
      depassementAccepte: [false],
      motifDepassement: [''],
    },
    { validators: montantSelonType },
  );
  private readonly valeurs = toSignal(this.form.valueChanges, { initialValue: this.form.getRawValue() });
  protected readonly estAjustement = computed(() => this.valeurs().type === 'AJUSTEMENT');
  protected readonly peutEnregistrer = computed(() => {
    const v = this.valeurs();
    if (this.enCours() || this.form.invalid) {
      return false;
    }
    return this.depassements().length === 0 || (v.depassementAccepte === true && (v.motifDepassement ?? '').trim() !== '');
  });

  constructor() {
    // Le dépassement vient d'un calcul sur type, date et montant : s'ils changent, il n'est plus d'actualité.
    merge(this.form.controls.type.valueChanges, this.form.controls.date.valueChanges, this.form.controls.montant.valueChanges)
      .pipe(takeUntilDestroyed())
      .subscribe(() => {
        if (this.depassements().length > 0) {
          this.depassements.set([]);
          this.form.patchValue({ depassementAccepte: false, motifDepassement: '' });
        }
      });
  }

  ngOnInit(): void {
    this.charger();
  }

  protected charger(): void {
    this.api.mouvements().subscribe({
      next: (liste) => {
        this.liste.set(liste);
        this.erreurListe.set(null);
        this.chargement.set(false);
      },
      error: () => {
        this.erreurListe.set('Impossible de charger les mouvements.');
        this.chargement.set(false);
      },
    });
  }

  protected libelleType(type: TypeMouvement): string {
    return TYPES.find((t) => t.valeur === type)?.libelle ?? type;
  }

  /** Montant affiché avec son effet sur la bankroll : un retrait sort de l'argent, un freebet n'en change pas. */
  protected effet(m: Mouvement): number {
    return m.type === 'RETRAIT' ? -m.montant : m.montant;
  }

  protected libelleDepassement(d: Depassement): string {
    return d.type === 'BUDGET_DEPOT'
      ? `Budget dépôts du mois dépassé : ${formatEuros(d.valeur)} déposés ce mois avec ce dépôt pour un budget de ${formatEuros(d.seuil)}.`
      : `Limite dépassée : ${formatEuros(d.valeur)} pour un seuil de ${formatEuros(d.seuil)}.`;
  }

  protected modifier(m: Mouvement): void {
    this.edition.set(m.id);
    this.suppression.set(null);
    this.erreur.set(null);
    this.confirmation.set(null);
    this.depassements.set([]);
    this.form.reset({
      type: m.type,
      date: m.date,
      montant: versSaisie(m.montant),
      commentaire: m.commentaire ?? '',
      depassementAccepte: false,
      motifDepassement: '',
    });
  }

  protected annulerEdition(): void {
    this.reinitialiser();
  }

  protected demanderSuppression(m: Mouvement): void {
    this.suppression.set(m.id);
  }

  protected supprimer(m: Mouvement): void {
    this.api.supprimerMouvement(m.id).subscribe({
      next: () => {
        this.suppression.set(null);
        if (this.edition() === m.id) {
          this.reinitialiser();
        }
        this.confirmation.set('Mouvement supprimé.');
        this.charger();
      },
      error: () => this.erreur.set('Suppression impossible. Réessayez.'),
    });
  }

  protected enregistrer(): void {
    if (!this.peutEnregistrer()) {
      this.form.markAllAsTouched();
      return;
    }
    const v = this.form.getRawValue();
    const requete: MouvementRequete = {
      date: v.date,
      type: v.type,
      montant: lireMontantSigne(v.montant)!,
      commentaire: v.commentaire.trim() || null,
      depassementAccepte: v.depassementAccepte,
      motifDepassement: v.depassementAccepte ? v.motifDepassement.trim() || null : null,
    };
    const id = this.edition();
    this.enCours.set(true);
    this.erreur.set(null);
    (id === null ? this.api.creerMouvement(requete) : this.api.modifierMouvement(id, requete)).subscribe({
      next: (enregistre) => {
        this.enCours.set(false);
        this.reinitialiser(v.type);
        this.confirmation.set(
          enregistre.depassementLimite ? 'Mouvement enregistré (dépassement du budget noté).' : 'Mouvement enregistré.',
        );
        this.charger();
      },
      error: (error: unknown) => {
        this.enCours.set(false);
        const pb = problemeDe(error);
        if (error instanceof HttpErrorResponse && error.status === 409 && pb?.type === 'depassement-limite') {
          this.depassements.set((pb.depassements ?? []).filter((d) => d.bloquant));
        } else if (error instanceof HttpErrorResponse && (error.status === 400 || error.status === 409)) {
          this.erreur.set(pb?.detail ?? 'Valeurs invalides.');
        } else {
          this.erreur.set('Enregistrement impossible. Réessayez.');
        }
      },
    });
  }

  private reinitialiser(type: TypeMouvement = 'DEPOT'): void {
    this.edition.set(null);
    this.depassements.set([]);
    this.form.reset({
      type,
      date: aujourdhuiParis(),
      montant: '',
      commentaire: '',
      depassementAccepte: false,
      motifDepassement: '',
    });
  }
}
