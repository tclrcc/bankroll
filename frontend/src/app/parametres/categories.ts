import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormControl, ReactiveFormsModule, Validators } from '@angular/forms';
import { Observable } from 'rxjs';

import { Api, Categorie, problemeDe } from '../core/api';

/**
 * Catégories de ticket (SPEC §4.6, §8) : renommer, réordonner, désactiver / réactiver, ajouter. La liste contient
 * aussi les catégories désactivées. Réordonner = boutons monter / descendre (pas de glisser-déposer au pouce).
 */
@Component({
  selector: 'app-parametres-categories',
  imports: [ReactiveFormsModule],
  templateUrl: './categories.html',
  styleUrl: './categories.scss',
})
export class ParametresCategories implements OnInit {
  private readonly api = inject(Api);

  protected readonly categories = signal<Categorie[]>([]);
  protected readonly chargement = signal(true);
  protected readonly erreur = signal<string | null>(null);
  protected readonly occupe = signal(false);
  /** Catégorie dont le libellé est en cours de modification. */
  protected readonly edition = signal<number | null>(null);
  protected readonly libelleEdite = new FormControl('', { nonNullable: true, validators: [Validators.required] });
  protected readonly nouveau = new FormControl('', { nonNullable: true, validators: [Validators.required] });
  protected readonly dernier = computed(() => this.categories().length - 1);

  ngOnInit(): void {
    this.api.categories().subscribe({
      next: (liste) => {
        this.categories.set(trier(liste));
        this.chargement.set(false);
      },
      error: () => {
        this.erreur.set('Impossible de charger les catégories.');
        this.chargement.set(false);
      },
    });
  }

  protected commencerEdition(c: Categorie): void {
    this.libelleEdite.setValue(c.libelle);
    this.edition.set(c.id);
    this.erreur.set(null);
  }

  protected renommer(c: Categorie): void {
    const libelle = this.libelleEdite.value.trim();
    if (libelle === '') {
      return;
    }
    this.appliquer(this.api.modifierCategorie(c.id, libelle, c.active), (maj) => {
      this.remplacer(maj);
      this.edition.set(null);
    });
  }

  protected basculer(c: Categorie): void {
    this.appliquer(this.api.modifierCategorie(c.id, c.libelle, !c.active), (maj) => this.remplacer(maj));
  }

  protected deplacer(index: number, sens: -1 | 1): void {
    const liste = [...this.categories()];
    const cible = index + sens;
    if (cible < 0 || cible >= liste.length) {
      return;
    }
    [liste[index], liste[cible]] = [liste[cible], liste[index]];
    this.appliquer(this.api.reordonnerCategories(liste.map((c) => c.id)), (maj) => this.categories.set(trier(maj)));
  }

  protected ajouter(): void {
    const libelle = this.nouveau.value.trim();
    if (libelle === '') {
      return;
    }
    this.appliquer(this.api.creerCategorie(libelle), (cree) => {
      this.categories.update((liste) => trier([...liste, cree]));
      this.nouveau.reset('');
    });
  }

  private remplacer(maj: Categorie): void {
    this.categories.update((liste) => liste.map((c) => (c.id === maj.id ? maj : c)));
  }

  private appliquer<T>(appel: Observable<T>, apres: (v: T) => void): void {
    if (this.occupe()) {
      return;
    }
    this.occupe.set(true);
    this.erreur.set(null);
    appel.subscribe({
      next: (valeur) => {
        apres(valeur);
        this.occupe.set(false);
      },
      error: (error: unknown) => {
        this.occupe.set(false);
        this.erreur.set(problemeDe(error)?.detail ?? 'Modification impossible. Réessayez.');
      },
    });
  }
}

function trier(liste: Categorie[]): Categorie[] {
  return [...liste].sort((a, b) => a.ordre - b.ordre || a.id - b.id);
}
