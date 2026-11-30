import { Component, computed, effect, inject, output, signal, untracked } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { ReactiveFormsModule } from '@angular/forms';

import { AvertissementCapture, ChampLu, Proposition, SelectionLue } from '../core/api';
import { CotePipe, EurosPipe, formatCote, formatEuros, lireDecimal, versSaisie } from '../core/format';
import { Brouillon } from './brouillon';
import { SelectionChoisie, estRetiree } from './calculs-ticket';
import { EtatCapture } from './etat-capture';
import { EtatMise } from './etat-mise';

const SPORTS = ['Football', 'Tennis', 'Rugby'];

/**
 * Vérification d'une capture lue (SPEC §13), avant l'étape 2 : sélections (liées au journal ou perso), cote totale et
 * mise, champs douteux surlignés et avertissements non bloquants. Rien n'est enregistré ici.
 */
@Component({
  selector: 'app-verification-capture',
  imports: [ReactiveFormsModule, CotePipe, EurosPipe],
  templateUrl: './verification-capture.html',
  styleUrl: './verification-capture.scss',
})
export class VerificationCapture {
  protected readonly brouillon = inject(Brouillon);
  protected readonly capture = inject(EtatCapture);
  protected readonly etat = inject(EtatMise);

  readonly continuer = output<void>();
  readonly abandonner = output<void>();

  protected readonly form = this.etat.form;
  private readonly valeurs = toSignal(this.form.valueChanges, { initialValue: this.form.getRawValue() });
  protected readonly mise = computed(() => lireDecimal(this.valeurs().mise));
  protected readonly coteTotale = computed(() => lireDecimal(this.valeurs().coteFinale));
  protected readonly miseInvalide = computed(() => (this.mise() ?? 0) <= 0);
  protected readonly coteTotaleInvalide = computed(() => (this.coteTotale() ?? 0) < 1.01);
  protected readonly avertissements = computed(() =>
    this.capture.avertissements(this.coteTotale(), this.mise()).map(libelleAvertissement),
  );
  protected readonly nbAVerifier = computed(
    () =>
      [...this.capture.aVerifier()].filter((c) => c !== 'GAINS_POSSIBLES').length +
      this.brouillon.selections().reduce((n, s) => n + this.champsAVerifier(s).length, 0),
  );
  protected readonly peutContinuer = computed(
    () => this.capture.complete() && !this.miseInvalide() && !this.coteTotaleInvalide(),
  );

  /** Texte en cours de saisie dans une cote (clé de la sélection) ; absent = valeur du brouillon. */
  private readonly textesCote = signal<Record<string, string>>({});

  constructor() {
    // Cote totale illisible : pré-remplie avec le produit des cotes (§5.4), et toujours « à vérifier ».
    effect(() => {
      const produit = this.brouillon.coteProduit();
      untracked(() => this.etat.synchroniserCote(produit));
    });
  }

  protected sports(s: SelectionChoisie): string[] {
    return s.sport === null || SPORTS.includes(s.sport) ? SPORTS : [s.sport, ...SPORTS];
  }

  /** Propositions du match reconnu : celle déjà liée, et celles qui ne sont pas dans le ticket. */
  protected choixLien(s: SelectionChoisie): Proposition[] {
    const prises = this.brouillon.propositionsCochees();
    return (this.capture.origines()[s.cle]?.groupe?.propositions ?? []).filter(
      (p) => p.id === s.propositionId || !prises.has(p.id),
    );
  }

  protected retiree(p: Proposition): boolean {
    return estRetiree(p.statutProposition);
  }

  protected lue(s: SelectionChoisie): SelectionLue | null {
    return this.capture.origines()[s.cle]?.lue ?? null;
  }

  /** « Match · marché · choix » tels que lus, pour contrôler un lien au journal. */
  protected texteLu(s: SelectionChoisie): string {
    const lue = this.lue(s);
    return [lue?.match, lue?.marche, lue?.choix].map((t) => t ?? '?').join(' · ');
  }

  protected douteux(s: SelectionChoisie, champ: ChampLu): boolean {
    return this.capture.origines()[s.cle]?.aVerifier.has(champ) ?? false;
  }

  /** Textes d'une sélection liée : un seul repère, sur la ligne « Lu sur la capture ». */
  protected texteDouteux(s: SelectionChoisie): boolean {
    return (['MATCH', 'MARCHE', 'CHOIX'] as const).some((c) => this.douteux(s, c));
  }

  private champsAVerifier(s: SelectionChoisie): ChampLu[] {
    return [...(this.capture.origines()[s.cle]?.aVerifier ?? [])];
  }

  protected corriger(s: SelectionChoisie, champ: 'match' | 'marche' | 'choix', valeur: string): void {
    // Un match corrigé n'est plus forcément celui du journal : sa compétition ne vaut plus.
    this.brouillon.corriger(s.cle, champ === 'match' ? { match: valeur, competition: null } : { [champ]: valeur });
    this.capture.verifie(s.cle, ({ match: 'MATCH', marche: 'MARCHE', choix: 'CHOIX' } as const)[champ]);
  }

  protected choisirSport(s: SelectionChoisie, sport: string): void {
    this.brouillon.corriger(s.cle, { sport: sport || null });
  }

  protected relier(s: SelectionChoisie, valeur: string): void {
    this.oublierTexte(s.cle);
    this.capture.relier(s.cle, valeur === '' ? null : Number(valeur));
  }

  protected retirer(s: SelectionChoisie): void {
    this.oublierTexte(s.cle);
    this.capture.retirer(s.cle);
  }

  protected texteCote(s: SelectionChoisie): string {
    return this.textesCote()[s.cle] ?? (s.cote > 0 ? versSaisie(s.cote) : '');
  }

  protected saisirCote(s: SelectionChoisie, texte: string): void {
    this.textesCote.update((textes) => ({ ...textes, [s.cle]: texte }));
    const valeur = lireDecimal(texte);
    this.capture.changerCote(s.cle, valeur !== null && valeur >= 1.01 ? valeur : 0);
  }

  protected finirCote(s: SelectionChoisie): void {
    if (s.cote >= 1.01) {
      this.oublierTexte(s.cle);
    }
  }

  protected saisirCoteTotale(texte: string): void {
    this.capture.changerCoteTotale(texte);
    if (this.brouillon.selections().length === 1) {
      this.oublierTexte(this.brouillon.selections()[0].cle);
    }
  }

  private oublierTexte(cle: string): void {
    this.textesCote.update(({ [cle]: _oublie, ...reste }) => reste);
  }
}

function libelleAvertissement(a: AvertissementCapture): string {
  switch (a.type) {
    case 'ECART_COTE_TOTALE':
      return `Cote totale ${formatCote(a.lu!)}, mais le produit des cotes donne ${formatCote(a.calcule!)} : boost ou erreur de lecture.`;
    case 'ECART_GAINS':
      return `Gains possibles lus : ${formatEuros(a.lu!)}, mais mise × cote totale donne ${formatEuros(a.calcule!)} : boost ou erreur de lecture.`;
    case 'NB_SELECTIONS':
      return `La capture annonce ${a.calcule} sélection${a.calcule! > 1 ? 's' : ''}, le ticket en compte ${a.lu}.`;
    case 'PLUSIEURS_TICKETS':
      return 'La capture contient plusieurs tickets : seul le premier a été lu.';
  }
}
