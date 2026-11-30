import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, Injector, afterNextRender, computed, effect, inject, input, output, signal, untracked, viewChild, viewChildren } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { Observable, catchError, filter, of, switchMap } from 'rxjs';

import { Alerte, Api, Categorie, Depassement, Ressenti, Ticket, TicketEnregistre, problemeDe } from '../core/api';
import { CotePipe, EurosPipe, formatEuros, lireDecimal, saisieParisVersInstant, versSaisie } from '../core/format';
import { Preferences } from '../core/preferences';
import { Toast } from '../core/toast';
import { Brouillon } from './brouillon';
import { SelectionChoisie, construireCreation, construireModification, familleAvecRemplacant, miseUneUnite, raccourcisMise } from './calculs-ticket';
import { EtatMise } from './etat-mise';

const RESSENTIS: { valeur: Ressenti; libelle: string }[] = [
  { valeur: 'SUIVI_ANALYSE', libelle: "Suivi l'analyse" },
  { valeur: 'CONTRE_ANALYSE', libelle: "Contre l'analyse" },
  { valeur: 'SANS_AVIS', libelle: 'Sans avis' },
];

/** Cote saisie valide : au moins 1,01 (SPEC §4.3). */
function coteSaisieValide(texte: string): boolean {
  return (lireDecimal(texte) ?? 0) >= 1.01;
}

/**
 * Étape 2 (SPEC §8) : cote prise par sélection (éditable, pré-remplie avec la cote du journal), variante « + remplaçant »,
 * cote finale pré-remplie, mise, catégorie, freebet, ressenti, note ; gestion du 409.
 * La mise par défaut est la dernière mise de la catégorie choisie, sinon 1 unité ; elle suit la catégorie tant que
 * Tony ne l'a pas modifiée. La saisie vit dans {@link EtatMise} : elle survit à un passage par l'étape 1.
 */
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
  protected readonly etat = inject(EtatMise);

  /** Unité du mois (€) : sert aux raccourcis « 1 u » / « 2 u » et à l'avertissement > 5 unités. */
  readonly unite = input.required<number>();
  readonly categories = input.required<Categorie[]>();
  /** Reste du plafond soirée (resume.resteSoiree, ajusté par l'écran en édition) ; null : pas de plafond. */
  readonly resteSoiree = input<number | null>(null);
  /** Stop-loss atteints (resume.alertes) : bandeau dès l'ouverture, le 409 reste le contrôle final. */
  readonly alertes = input<Alerte[]>([]);
  /** Ticket en cours de modification (SPEC §8, Historique) ; null : création. */
  readonly ticketEdite = input<Ticket | null>(null);
  readonly modifier = output<void>();

  protected readonly ressentis = RESSENTIS;
  protected readonly raccourcis = computed(() => raccourcisMise(this.unite()));
  protected readonly enCours = signal(false);
  protected readonly erreur = signal<string | null>(null);
  protected readonly depassements = this.etat.depassements;
  protected readonly blocDepassement = viewChild<ElementRef<HTMLElement>>('blocDepassement');

  protected readonly form = this.etat.form;
  private readonly valeurs = toSignal(this.form.valueChanges, { initialValue: this.form.getRawValue() });
  protected readonly mise = computed(() => lireDecimal(this.valeurs().mise));
  protected readonly cote = computed(() => lireDecimal(this.valeurs().coteFinale));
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
  protected readonly resteDepasse = computed(() => {
    const reste = this.resteSoiree();
    const mise = this.mise();
    return reste !== null && mise !== null && !this.valeurs().freebet && mise > reste;
  });
  /** Stop-loss déjà connus et pas encore signalés par un 409 (qui les affiche dans le bloc de dépassement). */
  protected readonly alertesAffichees = computed(() =>
    this.valeurs().freebet ? [] : this.alertes().filter((a) => !this.depassements().some((d) => d.type === a.depassement.type)),
  );
  protected readonly coteProduit = this.brouillon.coteProduit;

  /** Texte en cours de saisie dans la cote d'une sélection (clé = clé de la sélection) ; absent = valeur du brouillon. */
  protected readonly textesCote = signal<Record<string, string>>({});
  protected readonly champsCote = viewChildren<ElementRef<HTMLInputElement>>('coteSelection');
  protected readonly aCoteSelectionInvalide = computed(() => this.brouillon.selections().some((s) => this.coteInvalide(s)));

  /** Correction d'une sélection existante (édition) : clé de la ligne ouverte et petit formulaire. */
  protected readonly correction = signal<string | null>(null);
  protected readonly formCorrection = inject(NonNullableFormBuilder).group({
    match: ['', Validators.required],
    marche: ['', Validators.required],
    choix: ['', Validators.required],
  });
  protected readonly coteModifiee = computed(
    () => this.cote() !== null && this.coteProduit() !== null && this.cote() !== this.coteProduit(),
  );
  protected readonly peutEnregistrer = computed(() => {
    const v = this.valeurs();
    if (this.enCours() || this.form.invalid || this.aCoteSelectionInvalide()) {
      return false;
    }
    return this.depassements().length === 0 || (v.depassementAccepte === true && (v.motifDepassement ?? '').trim() !== '');
  });

  constructor() {
    // Valeurs par défaut : cote = produit des cotes (§5.4) tant qu'elle n'est pas saisie, mise = dernière mise de la
    // catégorie (sinon 1 unité), dernière catégorie utilisée.
    effect(() => {
      const produit = this.brouillon.coteProduit();
      untracked(() => this.etat.synchroniserCote(produit));
    });
    this.form.controls.categorieId.valueChanges
      .pipe(
        filter((id) => id > 0 && !this.etat.miseManuelle()),
        switchMap((id) => this.api.dernierTicketDeCategorie(id).pipe(catchError(() => of(null)))),
        takeUntilDestroyed(),
      )
      .subscribe((dernier) => {
        if (!this.etat.miseManuelle()) {
          this.form.controls.mise.setValue(versSaisie(dernier?.mise ?? this.miseParDefaut()));
        }
      });
    effect(() => {
      // Les entrées sont fournies après la construction : initialisation à leur arrivée (une seule fois).
      const unite = this.unite();
      const categories = this.categories();
      if (this.form.controls.mise.value === '' && unite > 0 && !this.etat.miseManuelle()) {
        this.form.controls.mise.setValue(versSaisie(miseUneUnite(unite)));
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

  /** 1 unité : mise des catégories sans ticket (ou si la recherche du dernier ticket échoue). */
  private miseParDefaut(): number {
    return miseUneUnite(this.unite());
  }

  protected choisirMise(montant: number): void {
    this.etat.miseManuelle.set(true);
    this.form.controls.mise.setValue(versSaisie(montant));
  }

  protected texteCote(s: SelectionChoisie): string {
    return this.textesCote()[s.cle] ?? versSaisie(s.cote);
  }

  protected coteInvalide(s: SelectionChoisie): boolean {
    const texte = this.textesCote()[s.cle];
    return texte !== undefined && !coteSaisieValide(texte);
  }

  /**
   * Cote réellement prise d'une sélection. Pour un simple, cote de la sélection et cote finale restent synchronisées ;
   * pour un combiné, la cote finale pré-remplie suit le produit, sauf si elle a été saisie à la main (§5.4).
   */
  protected saisirCote(s: SelectionChoisie, texte: string): void {
    this.textesCote.update((textes) => ({ ...textes, [s.cle]: texte }));
    const valeur = lireDecimal(texte);
    if (valeur === null || valeur < 1.01) {
      return;
    }
    this.brouillon.changerCote(s.cle, valeur);
    if (this.brouillon.selections().length === 1) {
      this.form.controls.coteFinale.setValue(versSaisie(valeur));
    }
  }

  /** Quitte le champ : une saisie valide est réaffichée au format normal (1,7 → 1,70 n'est pas imposé, 1.7 → 1,7). */
  protected finirCote(s: SelectionChoisie): void {
    if (!this.coteInvalide(s)) {
      this.oublierTexte(s.cle);
    }
  }

  private oublierTexte(cle: string): void {
    this.textesCote.update((textes) => {
      const { [cle]: _oublie, ...reste } = textes;
      return reste;
    });
  }

  /**
   * Cote finale saisie à la main : elle n'est plus recalculée (règle du lot 6). Pour un simple, elle devient aussi la
   * cote de la sélection (synchronisation dans les deux sens).
   */
  protected saisirCoteFinale(texte: string): void {
    this.etat.coteManuelle.set(true);
    const selections = this.brouillon.selections();
    const valeur = lireDecimal(texte);
    if (selections.length === 1 && valeur !== null && valeur >= 1.01) {
      this.brouillon.changerCote(selections[0].cle, valeur);
      this.oublierTexte(selections[0].cle);
    }
  }

  protected remplacable(s: SelectionChoisie): boolean {
    return familleAvecRemplacant(s.famille);
  }

  /** « + remplaçant » : ajoute « (ou son remplaçant) » au choix et met le focus sur la cote (elle change souvent). */
  protected basculerRemplacant(s: SelectionChoisie): void {
    const activer = !s.remplacant;
    this.brouillon.basculerRemplacant(s.cle);
    if (activer) {
      afterNextRender(
        () => {
          const champ = this.champsCote().find((c) => c.nativeElement.dataset['cle'] === s.cle)?.nativeElement;
          champ?.focus();
          champ?.select();
        },
        { injector: this.injector },
      );
    }
  }

  /** Remet la cote pré-remplie et la laisse de nouveau suivre les sélections. */
  protected recalculerCote(): void {
    this.etat.coteManuelle.set(false);
    this.etat.synchroniserCote(this.coteProduit());
  }

  protected choisirRessenti(valeur: Ressenti): void {
    const controle = this.form.controls.ressenti;
    controle.setValue(controle.value === valeur ? null : valeur);
  }

  protected ouvrirCorrection(s: SelectionChoisie): void {
    this.formCorrection.setValue({ match: s.match, marche: s.marche, choix: s.choix });
    this.correction.set(s.cle);
  }

  protected validerCorrection(): void {
    const cle = this.correction();
    if (cle === null || this.formCorrection.invalid) {
      this.formCorrection.markAllAsTouched();
      return;
    }
    const v = this.formCorrection.getRawValue();
    this.brouillon.corriger(cle, {
      match: v.match.trim(),
      marche: v.marche.trim(),
      choix: v.choix.trim(),
    });
    this.correction.set(null);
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
    const valeurs = {
      categorieId: v.categorieId,
      mise: lireDecimal(v.mise)!,
      freebet: v.freebet,
      coteFinale: lireDecimal(v.coteFinale)!,
      boost: v.boost,
      ressenti: v.ressenti,
      note: v.note,
      depassementAccepte: v.depassementAccepte,
      motifDepassement: v.motifDepassement,
    };
    const edite = this.ticketEdite();
    let appel: Observable<TicketEnregistre>;
    if (edite) {
      const datePose = saisieParisVersInstant(v.datePose);
      if (datePose === null) {
        this.erreur.set('Date et heure de pose invalides.');
        return;
      }
      appel = this.api.modifierTicket(edite.id, construireModification({ ...valeurs, datePose }, this.brouillon.selections()));
    } else {
      appel = this.api.creerTicket(construireCreation(valeurs, this.brouillon.selections()));
    }
    this.enCours.set(true);
    this.erreur.set(null);
    appel.subscribe({
      next: (reponse) => {
        if (!edite) {
          this.preferences.memoriserCategorie(v.categorieId);
        }
        this.toast.afficher(
          edite ? 'Ticket modifié' : 'Ticket enregistré',
          reponse.avertissements.filter((a) => a.type === 'MISE_SUPERIEURE_5_UNITES').map(() =>
            `Mise supérieure à 5 unités (${formatEuros(reponse.ticket.mise)}).`),
        );
        this.enCours.set(false);
        void this.router.navigate(edite ? ['/historique', reponse.ticket.id] : ['/']);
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
