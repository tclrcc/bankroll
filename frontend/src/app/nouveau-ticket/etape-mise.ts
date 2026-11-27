import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, afterNextRender, computed, effect, inject, input, output, signal, viewChild, Injector } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { AbstractControl, NonNullableFormBuilder, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import { Router } from '@angular/router';

import { Api, Categorie, Depassement, Ressenti, problemeDe } from '../core/api';
import { CotePipe, EurosPipe, formatEuros, lireDecimal, versSaisie } from '../core/format';
import { Preferences } from '../core/preferences';
import { Toast } from '../core/toast';
import { Brouillon } from './brouillon';
import { construireCreation, raccourcisMise } from './calculs-ticket';

function coteValide(c: AbstractControl<string>): ValidationErrors | null {
  const v = lireDecimal(c.value);
  return v !== null && v >= 1.01 ? null : { cote: true };
}

function miseValide(c: AbstractControl<string>): ValidationErrors | null {
  const v = lireDecimal(c.value);
  return v !== null && v > 0 ? null : { mise: true };
}

const RESSENTIS: { valeur: Ressenti; libelle: string }[] = [
  { valeur: 'SUIVI_ANALYSE', libelle: "Suivi l'analyse" },
  { valeur: 'CONTRE_ANALYSE', libelle: "Contre l'analyse" },
  { valeur: 'SANS_AVIS', libelle: 'Sans avis' },
];

/** Étape 2 (SPEC §8) : cote finale pré-remplie, mise, catégorie, freebet, ressenti, note ; gestion du 409. */
@Component({
  selector: 'app-etape-mise',
  imports: [ReactiveFormsModule, CotePipe, EurosPipe],
  templateUrl: './etape-mise.html',
  styleUrl: './etape-mise.scss',
})
export class EtapeMise {
  private readonly api = inject(Api);
  private readonly router = inject(Router);
  private readonly toast = inject(Toast);
  private readonly preferences = inject(Preferences);
  private readonly injector = inject(Injector);
  protected readonly brouillon = inject(Brouillon);

  /** Unité du mois (€) : sert aux raccourcis « 1 u » / « 2 u » et à l'avertissement > 5 unités. */
  readonly unite = input.required<number>();
  readonly categories = input.required<Categorie[]>();
  readonly modifier = output<void>();

  protected readonly ressentis = RESSENTIS;
  protected readonly raccourcis = computed(() => raccourcisMise(this.unite()));
  protected readonly enCours = signal(false);
  protected readonly erreur = signal<string | null>(null);
  /** Dépassements bloquants renvoyés par le 409 : active la case « Je dépasse volontairement ma limite ». */
  protected readonly depassements = signal<Depassement[]>([]);
  protected readonly blocDepassement = viewChild<ElementRef<HTMLElement>>('blocDepassement');

  protected readonly form = inject(NonNullableFormBuilder).group({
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

  private readonly valeurs = toSignal(this.form.valueChanges, { initialValue: this.form.getRawValue() });
  protected readonly mise = computed(() => lireDecimal(this.valeurs().mise));
  protected readonly cote = computed(() => lireDecimal(this.valeurs().coteFinale));
  protected readonly miseActive = computed(() => this.raccourcis().find((r) => r.montant === this.mise())?.libelle ?? null);
  protected readonly gainPossible = computed(() => {
    const mise = this.mise();
    const cote = this.cote();
    return mise !== null && cote !== null && cote > 1 ? Math.round(mise * (cote - 1) * 100) / 100 : null;
  });
  protected readonly alerteCinqUnites = computed(() => {
    const mise = this.mise();
    const seuil = this.unite() * 5;
    return mise !== null && this.unite() > 0 && mise > seuil ? formatEuros(seuil) : null;
  });
  protected readonly coteProduit = this.brouillon.coteProduit;
  protected readonly coteModifiee = computed(
    () => this.cote() !== null && this.coteProduit() !== null && this.cote() !== this.coteProduit(),
  );
  protected readonly peutEnregistrer = computed(() => {
    const v = this.valeurs();
    if (this.enCours() || this.form.invalid) {
      return false;
    }
    return this.depassements().length === 0 || (v.depassementAccepte === true && (v.motifDepassement ?? '').trim() !== '');
  });

  constructor() {
    // Valeurs par défaut : cote = produit des cotes (§5.4), mise = 1 unité, dernière catégorie utilisée.
    const produit = this.brouillon.coteProduit();
    if (produit !== null) {
      this.form.controls.coteFinale.setValue(versSaisie(produit));
    }
    effect(() => {
      // Les entrées sont fournies après la construction : initialisation unique à leur arrivée.
      const unite = this.unite();
      const categories = this.categories();
      if (this.form.controls.mise.value === '' && unite > 0) {
        this.form.controls.mise.setValue(versSaisie(raccourcisMise(unite)[0].montant));
      }
      if (this.form.controls.categorieId.value === 0 && categories.length > 0) {
        const derniere = this.preferences.derniereCategorie();
        const choisie = categories.find((c) => c.id === derniere) ?? categories[0];
        this.form.controls.categorieId.setValue(choisie.id);
      }
    });
  }

  /** La case « Je dépasse… » révèle le champ motif : on le ramène au-dessus de la barre d'action. */
  protected defilerVersMotif(): void {
    afterNextRender(() => this.blocDepassement()?.nativeElement.scrollIntoView?.({ block: 'end' }), {
      injector: this.injector,
    });
  }

  protected choisirMise(montant: number): void {
    this.form.controls.mise.setValue(versSaisie(montant));
  }

  protected recalculerCote(): void {
    const produit = this.coteProduit();
    if (produit !== null) {
      this.form.controls.coteFinale.setValue(versSaisie(produit));
    }
  }

  protected choisirRessenti(valeur: Ressenti): void {
    const controle = this.form.controls.ressenti;
    controle.setValue(controle.value === valeur ? null : valeur);
  }

  protected libelleDepassement(d: Depassement): string {
    switch (d.type) {
      case 'PLAFOND_SOIREE':
        return `Plafond de la soirée dépassé : ${formatEuros(d.valeur)} misés avec ce ticket pour une limite de ${formatEuros(d.seuil)}.`;
      case 'STOP_LOSS_HEBDO':
        return `Stop-loss hebdomadaire atteint : perte nette de ${formatEuros(d.valeur)} (seuil ${formatEuros(d.seuil)}).`;
      case 'STOP_LOSS_MENSUEL':
        return `Stop-loss mensuel atteint : perte nette de ${formatEuros(d.valeur)} (seuil ${formatEuros(d.seuil)}).`;
      default:
        return `Limite dépassée : ${formatEuros(d.valeur)} pour un seuil de ${formatEuros(d.seuil)}.`;
    }
  }

  protected enregistrer(): void {
    if (!this.peutEnregistrer()) {
      this.form.markAllAsTouched();
      return;
    }
    const v = this.form.getRawValue();
    const requete = construireCreation(
      {
        categorieId: v.categorieId,
        mise: lireDecimal(v.mise)!,
        freebet: v.freebet,
        coteFinale: lireDecimal(v.coteFinale)!,
        boost: v.boost,
        ressenti: v.ressenti,
        note: v.note,
        depassementAccepte: v.depassementAccepte,
        motifDepassement: v.motifDepassement,
      },
      this.brouillon.selections(),
    );
    this.enCours.set(true);
    this.erreur.set(null);
    this.api.creerTicket(requete).subscribe({
      next: (reponse) => {
        this.preferences.memoriserCategorie(v.categorieId);
        this.toast.afficher(
          'Ticket enregistré',
          reponse.avertissements.filter((a) => a.type === 'MISE_SUPERIEURE_5_UNITES').map(() =>
            `Mise supérieure à 5 unités (${formatEuros(reponse.ticket.mise)}).`),
        );
        this.enCours.set(false);
        void this.router.navigate(['/']);
      },
      error: (error: unknown) => {
        this.enCours.set(false);
        const pb = problemeDe(error);
        if (error instanceof HttpErrorResponse && error.status === 409 && pb?.type === 'depassement-limite') {
          this.depassements.set((pb.depassements ?? []).filter((d) => d.bloquant));
          afterNextRender(() => this.blocDepassement()?.nativeElement.scrollIntoView?.({ block: 'center' }), {
            injector: this.injector,
          });
        } else if (error instanceof HttpErrorResponse && error.status === 409) {
          this.erreur.set(pb?.detail ?? 'Enregistrement refusé.');
        } else if (error instanceof HttpErrorResponse && error.status === 400) {
          this.erreur.set(pb?.detail ?? 'Valeurs invalides.');
        } else {
          this.erreur.set('Enregistrement impossible. Réessayez.');
        }
      },
    });
  }
}
