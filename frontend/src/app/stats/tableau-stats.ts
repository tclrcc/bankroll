import { Component, input } from '@angular/core';

/** Colonne d'un tableau de stats : le texte vient tout fait de l'API (le front n'affiche que). */
export interface Colonne<T> {
  titre: string;
  valeur: (ligne: T) => string;
  /** Classe CSS de la cellule (`positif` / `negatif`). */
  classe?: (ligne: T) => string;
  /** Pas d'alignement à droite (colonne de libellés). */
  texte?: boolean;
}

/**
 * Tableau générique des stats : défilement horizontal sur mobile, première colonne collante, chiffres tabulaires.
 */
@Component({
  selector: 'app-tableau-stats',
  templateUrl: './tableau-stats.html',
  styleUrl: './tableau-stats.scss',
})
export class TableauStats<T> {
  readonly titre = input.required<string>();
  readonly colonnes = input.required<Colonne<T>[]>();
  readonly lignes = input.required<readonly T[]>();
  readonly note = input<string | null>(null);
}
