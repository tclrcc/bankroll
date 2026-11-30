import { Component, computed, input } from '@angular/core';

import { CourbeBankroll } from '../core/api';
import { EurosPipe, formatEuros, formatJour } from '../core/format';

const LARGEUR = 360;
const HAUTEUR = 150;
const MARGE = 10;

/**
 * Courbe de bankroll en SVG inline (aucune dépendance) : départ de la période puis une valeur par journée active.
 * Les valeurs viennent de l'API ; ici, seulement la mise à l'échelle du dessin.
 */
@Component({
  selector: 'app-courbe-bankroll',
  imports: [EurosPipe],
  templateUrl: './courbe-bankroll.html',
  styleUrl: './courbe-bankroll.scss',
})
export class CourbeBankrollVue {
  readonly courbe = input.required<CourbeBankroll>();

  protected readonly largeur = LARGEUR;
  protected readonly hauteur = HAUTEUR;

  private readonly valeurs = computed(() => [this.courbe().depart, ...this.courbe().points.map((p) => p.bankroll)]);
  protected readonly minimum = computed(() => Math.min(...this.valeurs()));
  protected readonly maximum = computed(() => Math.max(...this.valeurs()));
  protected readonly derniere = computed(() => this.valeurs()[this.valeurs().length - 1]);
  protected readonly premiereJournee = computed(() => this.courbe().points[0]?.date ?? null);
  protected readonly derniereJournee = computed(() => this.courbe().points.at(-1)?.date ?? null);
  protected readonly montante = computed(() => this.derniere() >= this.courbe().depart);

  /** Coordonnées des points du tracé (départ compris). */
  protected readonly coordonnees = computed(() => {
    const valeurs = this.valeurs();
    const min = this.minimum();
    const etendue = this.maximum() - min;
    const pas = valeurs.length > 1 ? (LARGEUR - 2 * MARGE) / (valeurs.length - 1) : 0;
    return valeurs.map((v, i) => ({
      x: valeurs.length > 1 ? MARGE + i * pas : LARGEUR / 2,
      y: etendue === 0 ? HAUTEUR / 2 : HAUTEUR - MARGE - ((v - min) / etendue) * (HAUTEUR - 2 * MARGE),
    }));
  });
  protected readonly trace = computed(() => this.coordonnees().map((c) => `${c.x.toFixed(1)},${c.y.toFixed(1)}`).join(' '));
  protected readonly fin = computed(() => this.coordonnees().at(-1)!);
  protected readonly debut = computed(() => this.coordonnees()[0]);

  protected readonly description = computed(() => {
    const n = this.courbe().points.length;
    return n === 0
      ? `Courbe de bankroll : ${formatEuros(this.courbe().depart)}, aucun mouvement sur la période.`
      : `Courbe de bankroll : de ${formatEuros(this.courbe().depart)} à ${formatEuros(this.derniere())} sur ${n} journée${n > 1 ? 's' : ''}.`;
  });

  protected readonly jour = formatJour;
}
