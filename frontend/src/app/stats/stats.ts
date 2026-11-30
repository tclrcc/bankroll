import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Subscription } from 'rxjs';

import { Api, StatsReponse } from '../core/api';
import { EurosPipe, aujourdhuiParis, classeGain, formatPourcent } from '../core/format';
import { colonnesFatales, colonnesSelections, colonnesTickets } from './colonnes';
import { CourbeBankrollVue } from './courbe-bankroll';
import { Periode, RACCOURCIS, RaccourciPeriode, periodeDe } from './periode';
import { TableauStats } from './tableau-stats';

/**
 * Stats (SPEC §8 et §5.6) : tout est calculé par l'API ({@code GET /api/stats}) sur la période choisie (journées de
 * jeu) ; l'écran n'affiche que. Les freebets sont exclus des tableaux et comptés à part.
 */
@Component({
  selector: 'app-stats',
  imports: [RouterLink, EurosPipe, TableauStats, CourbeBankrollVue],
  templateUrl: './stats.html',
  styleUrl: './stats.scss',
})
export class Stats implements OnInit {
  private readonly api = inject(Api);
  private readonly destroyRef = inject(DestroyRef);
  private requete: Subscription | undefined;

  protected readonly raccourcis = RACCOURCIS;
  protected readonly raccourci = signal<RaccourciPeriode>('mois');
  protected readonly periode = signal<Periode>(periodeDe('mois', aujourdhuiParis()));
  protected readonly periodeInvalide = computed(() => {
    const { du, au } = this.periode();
    return du !== null && au !== null && du > au;
  });

  protected readonly stats = signal<StatsReponse | null>(null);
  protected readonly chargement = signal(true);
  /** `non-configure` : 409 (paramètres absents) ; `autre` : échec réseau ou serveur. */
  protected readonly erreur = signal<'non-configure' | 'autre' | null>(null);

  protected readonly gain = classeGain;
  protected readonly pourcent = formatPourcent;

  protected readonly colonnesCategorie = colonnesTickets('Catégorie');
  protected readonly colonnesNombre = colonnesTickets('Sélections');
  protected readonly colonnesOrigine = colonnesTickets('Origine');
  protected readonly colonnesRessenti = colonnesTickets('Ressenti');
  protected readonly colonnesFamille = colonnesSelections('Famille');
  protected readonly colonnesSport = colonnesSelections('Sport');
  protected readonly colonnesSkill = colonnesSelections('Version');
  protected readonly colonnesNiveau = colonnesSelections('Niveau');
  protected readonly fatalesFamille = colonnesFatales('Famille');
  protected readonly fatalesMarche = colonnesFatales('Marché');
  protected readonly fatalesStatut = colonnesFatales('Statut');

  protected readonly vide = computed(() => (this.stats()?.global.nbTickets ?? 0) === 0);

  ngOnInit(): void {
    this.destroyRef.onDestroy(() => this.requete?.unsubscribe());
    this.charger();
  }

  protected choisir(raccourci: Exclude<RaccourciPeriode, 'perso'>): void {
    this.raccourci.set(raccourci);
    this.periode.set(periodeDe(raccourci, aujourdhuiParis()));
    this.charger();
  }

  protected changerDate(borne: 'du' | 'au', valeur: string): void {
    this.raccourci.set('perso');
    this.periode.update((p) => ({ ...p, [borne]: valeur === '' ? null : valeur }));
    if (!this.periodeInvalide()) {
      this.charger();
    }
  }

  protected charger(): void {
    const { du, au } = this.periode();
    this.requete?.unsubscribe();
    this.chargement.set(true);
    this.erreur.set(null);
    this.requete = this.api.stats(du, au).subscribe({
      next: (reponse) => {
        this.stats.set(reponse);
        this.chargement.set(false);
      },
      error: (error: unknown) => {
        this.stats.set(null);
        this.erreur.set(error instanceof HttpErrorResponse && error.status === 409 ? 'non-configure' : 'autre');
        this.chargement.set(false);
      },
    });
  }
}
