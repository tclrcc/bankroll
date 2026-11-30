import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

import { Api, Categorie, FiltreTickets, StatutTicket, Ticket } from '../core/api';
import { CotePipe, EurosPipe, aujourdhuiParis, classeGain, formatDateHeure } from '../core/format';
import { LIBELLES_STATUT } from '../a-regler/reglement-ticket';
import { LIBELLES_ORIGINE, jourMoinsJours, premierDuMois } from './libelles';

const TAILLE_PAGE = 20;

type Periode = 'tout' | '7j' | 'mois' | 'perso';

/** Historique (SPEC §8) : liste filtrable des tickets, plus récents d'abord, « Charger plus » ; détail au tap. */
@Component({
  selector: 'app-historique',
  imports: [RouterLink, CotePipe, EurosPipe],
  templateUrl: './historique.html',
  styleUrl: './historique.scss',
})
export class Historique implements OnInit {
  private readonly api = inject(Api);

  protected readonly du = signal('');
  protected readonly au = signal('');
  protected readonly categorieId = signal(0);
  protected readonly statut = signal<StatutTicket | ''>('');
  protected readonly sport = signal('');
  protected readonly origine = signal<'SKILL' | 'PERSO' | 'MIXTE' | ''>('');

  protected readonly categories = signal<Categorie[]>([]);
  protected readonly tickets = signal<Ticket[]>([]);
  protected readonly total = signal(0);
  protected readonly page = signal(0);
  protected readonly totalPages = signal(0);
  protected readonly chargement = signal(true);
  protected readonly erreur = signal<string | null>(null);

  /** Réponses plus anciennes que la dernière requête lancée : ignorées. */
  private sequence = 0;

  protected readonly statuts = Object.entries(LIBELLES_STATUT).map(([valeur, libelle]) => ({ valeur: valeur as StatutTicket, libelle }));
  protected readonly origines = Object.entries(LIBELLES_ORIGINE).map(([valeur, libelle]) => ({ valeur, libelle }));
  protected readonly sportsUsuels = ['Football', 'Tennis', 'Rugby'];

  protected readonly periode = computed<Periode>(() => {
    const auj = aujourdhuiParis();
    const du = this.du();
    const au = this.au();
    if (du === '' && au === '') {
      return 'tout';
    }
    if (au === '' && du === jourMoinsJours(auj, 6)) {
      return '7j';
    }
    if (au === '' && du === premierDuMois(auj)) {
      return 'mois';
    }
    return 'perso';
  });
  protected readonly nbFiltres = computed(
    () =>
      [this.du() !== '' || this.au() !== '', this.categorieId() > 0, this.statut() !== '', this.sport().trim() !== '', this.origine() !== ''].filter(
        Boolean,
      ).length,
  );
  protected readonly resteAcharger = computed(() => this.page() + 1 < this.totalPages());
  protected readonly gain = classeGain;
  protected readonly dateHeure = formatDateHeure;
  protected readonly libelleStatut = (t: Ticket): string => LIBELLES_STATUT[t.statut] ?? t.statut;

  ngOnInit(): void {
    this.api.categories().subscribe({ next: (c) => this.categories.set(c), error: () => this.categories.set([]) });
    this.charger(0);
  }

  protected titre(t: Ticket): string {
    return t.nbSelections > 1 ? `Combiné ×${t.nbSelections}` : 'Simple';
  }

  /** Résumé d'une ligne : « PSG, Plus de 2,5 buts… ». */
  protected resume(t: Ticket): string {
    const [premiere, ...autres] = t.selections;
    return premiere ? `${premiere.choix}${autres.length > 0 ? ` +${autres.length}` : ''}` : '';
  }

  protected choisirPeriode(periode: Periode): void {
    const auj = aujourdhuiParis();
    this.au.set('');
    this.du.set(periode === '7j' ? jourMoinsJours(auj, 6) : periode === 'mois' ? premierDuMois(auj) : '');
    this.charger(0);
  }

  protected changer(champ: 'du' | 'au' | 'sport', valeur: string): void {
    this[champ].set(valeur);
    this.charger(0);
  }

  protected changerCategorie(valeur: string): void {
    this.categorieId.set(Number(valeur) || 0);
    this.charger(0);
  }

  protected changerStatut(valeur: string): void {
    this.statut.set(valeur as StatutTicket | '');
    this.charger(0);
  }

  protected changerOrigine(valeur: string): void {
    this.origine.set(valeur as 'SKILL' | 'PERSO' | 'MIXTE' | '');
    this.charger(0);
  }

  protected reinitialiser(): void {
    this.du.set('');
    this.au.set('');
    this.categorieId.set(0);
    this.statut.set('');
    this.sport.set('');
    this.origine.set('');
    this.charger(0);
  }

  protected recharger(): void {
    this.charger(0);
  }

  protected chargerPlus(): void {
    this.charger(this.page() + 1);
  }

  private filtre(page: number): FiltreTickets {
    const sport = this.sport().trim();
    return {
      du: this.du() || undefined,
      au: this.au() || undefined,
      categorieId: this.categorieId() > 0 ? this.categorieId() : undefined,
      statut: this.statut() || undefined,
      sport: sport || undefined,
      origine: this.origine() || undefined,
      page,
      taille: TAILLE_PAGE,
    };
  }

  private charger(page: number): void {
    const numero = ++this.sequence;
    this.chargement.set(true);
    this.erreur.set(null);
    this.api.tickets(this.filtre(page)).subscribe({
      next: (reponse) => {
        if (numero !== this.sequence) {
          return;
        }
        this.tickets.update((liste) => (page === 0 ? reponse.contenu : [...liste, ...reponse.contenu]));
        this.page.set(reponse.page);
        this.total.set(reponse.total);
        this.totalPages.set(reponse.totalPages);
        this.chargement.set(false);
      },
      error: () => {
        if (numero !== this.sequence) {
          return;
        }
        this.erreur.set("Impossible de charger l'historique.");
        this.chargement.set(false);
      },
    });
  }
}
