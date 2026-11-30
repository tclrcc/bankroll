import { Injectable, computed, inject, signal } from '@angular/core';

import { AvertissementCapture, ChampLu, LectureCapture, PropositionsParMatch, SelectionLue } from '../core/api';
import { lireDecimal, versSaisie } from '../core/format';
import { Brouillon } from './brouillon';
import { SelectionChoisie, avecRemplacant, cleMatch, depuisProposition } from './calculs-ticket';
import { EtatMise } from './etat-mise';

/** Ce que la capture disait d'une sélection du brouillon : sert à surligner, à lier et à délier. */
export interface OrigineCapture {
  lue: SelectionLue;
  /** Match reconnu au journal, avec ses propositions ; null : match inconnu. */
  groupe: PropositionsParMatch | null;
  /** Champs encore à vérifier : un champ corrigé à la main en sort. */
  aVerifier: ReadonlySet<ChampLu>;
}

interface Avant {
  selections: SelectionChoisie[];
  mise: ReturnType<EtatMise['instantane']>;
}

/** Sélection enregistrable : textes renseignés et cote d'au moins 1,01 (0 = cote illisible). */
export function selectionComplete(s: SelectionChoisie): boolean {
  return s.match.trim() !== '' && s.marche.trim() !== '' && s.choix.trim() !== '' && s.cote >= 1.01;
}

/** Vrai si la lecture lie une proposition ou un match absent de la liste chargée (journal importé entre-temps). */
export function journalPerime(lecture: LectureCapture, groupes: readonly PropositionsParMatch[]): boolean {
  return lecture.selections.some((s) => {
    const groupe = groupeDe(s, groupes);
    return (
      (s.matchJournal !== null && groupe === null) ||
      (s.propositionId !== null && !groupe?.propositions.some((p) => p.id === s.propositionId))
    );
  });
}

function groupeDe(lue: SelectionLue, groupes: readonly PropositionsParMatch[]): PropositionsParMatch | null {
  const journal = lue.matchJournal;
  return journal === null ? null : (groupes.find((g) => cleMatch(g) === cleMatch(journal)) ?? null);
}

/** Centimes ou centièmes de cote : les contrôles se font en entiers. */
function centiemes(valeur: number): number {
  return Math.round(valeur * 100);
}

/** Écart de plus de 2 % de la valeur lue (mêmes règles que `ControlesCapture` côté serveur). */
export function ecartCoteTotale(coteTotale: number, produit: number): boolean {
  const lue = centiemes(coteTotale);
  return Math.abs(lue - centiemes(produit)) * 100 > lue * 2;
}

/** Plus de 2 % et plus d'un centime d'écart (arrondi des petites mises). */
export function ecartGains(gains: number, mise: number, coteTotale: number): boolean {
  const lus = centiemes(gains) * 100;
  const ecart = Math.abs(lus - centiemes(mise) * centiemes(coteTotale));
  return ecart * 100 > lus * 2 && ecart > 100;
}

/**
 * Lecture de capture en cours de vérification (SPEC §13). Les sélections, la cote et la mise vivent dans
 * {@link Brouillon} et {@link EtatMise}, comme pour une saisie à la main : l'étape 2 reprend donc toutes les
 * corrections. Ici : ce que la capture disait, et de quoi revenir en arrière.
 */
@Injectable()
export class EtatCapture {
  private readonly brouillon = inject(Brouillon);
  private readonly etat = inject(EtatMise);
  private readonly avant = signal<Avant | null>(null);

  readonly lecture = signal<LectureCapture | null>(null);
  /** Par clé de sélection du brouillon. */
  readonly origines = signal<Readonly<Record<string, OrigineCapture>>>({});
  /** Champs du ticket (cote totale, mise, gains) encore à vérifier. */
  readonly aVerifier = signal<ReadonlySet<ChampLu>>(new Set());
  /** Sélections déjà choisies que la capture a remplacées. */
  readonly nbRemplacees = computed(() => this.avant()?.selections.length ?? 0);
  readonly complete = computed(() => this.brouillon.selections().every(selectionComplete));

  demarrer(lecture: LectureCapture, groupes: readonly PropositionsParMatch[]): void {
    if (this.lecture() === null) {
      // Une seconde capture remplace la première : « Abandonner » ramène toujours à la saisie d'origine.
      this.avant.set({ selections: this.brouillon.selections(), mise: this.etat.instantane() });
    }
    const origines: Record<string, OrigineCapture> = {};
    const selections = lecture.selections.map((lue) => {
      const groupe = groupeDe(lue, groupes);
      const selection = this.construire(lue, groupe, lue.propositionId);
      origines[selection.cle] = { lue, groupe, aVerifier: new Set(lue.aVerifier) };
      return selection;
    });
    this.brouillon.selections.set(selections);
    this.etat.reprendreCapture(lecture.coteTotale, lecture.mise);
    this.origines.set(origines);
    this.aVerifier.set(new Set(lecture.aVerifier));
    this.lecture.set(lecture);
  }

  /** Retrouve les sélections et la saisie d'avant la capture. */
  abandonner(): void {
    const avant = this.avant();
    if (avant) {
      this.brouillon.selections.set(avant.selections);
      this.etat.restaurer(avant.mise);
    }
    this.avant.set(null);
    this.lecture.set(null);
    this.origines.set({});
    this.aVerifier.set(new Set());
  }

  /** Lie la sélection à une proposition du match reconnu, ou la rend perso (null). La cote saisie est gardée. */
  relier(cle: string, propositionId: number | null): void {
    const origine = this.origines()[cle];
    const actuelle = this.brouillon.selections().find((s) => s.cle === cle);
    if (!origine || !actuelle) {
      return;
    }
    const nouvelle = this.construire(origine.lue, origine.groupe, propositionId);
    if (actuelle.cote > 0) {
      nouvelle.cote = actuelle.cote;
    }
    this.brouillon.remplacer(cle, nouvelle);
    this.origines.update(({ [cle]: _ancienne, ...reste }) => ({ ...reste, [nouvelle.cle]: origine }));
  }

  retirer(cle: string): void {
    this.brouillon.retirer(cle);
    this.synchroniserSimple();
  }

  /** Cote d'une sélection ; 0 tant que la saisie n'est pas valide, ce qui bloque la suite. */
  changerCote(cle: string, cote: number): void {
    this.brouillon.changerCote(cle, cote);
    this.verifie(cle, 'COTE');
    this.synchroniserSimple();
  }

  /** Cote totale saisie à la main ; avec une seule sélection, c'est aussi sa cote (§5.4). */
  changerCoteTotale(texte: string): void {
    this.etat.coteManuelle.set(true);
    this.ticketVerifie('COTE_TOTALE');
    const selections = this.brouillon.selections();
    const valeur = lireDecimal(texte);
    if (selections.length === 1 && valeur !== null && valeur >= 1.01) {
      this.brouillon.changerCote(selections[0].cle, valeur);
      this.verifie(selections[0].cle, 'COTE');
    }
  }

  verifie(cle: string, champ: ChampLu): void {
    this.origines.update((origines) => {
      const origine = origines[cle];
      return origine?.aVerifier.has(champ)
        ? { ...origines, [cle]: { ...origine, aVerifier: sans(origine.aVerifier, champ) } }
        : origines;
    });
  }

  ticketVerifie(champ: ChampLu): void {
    this.aVerifier.update((champs) => sans(champs, champ));
  }

  /** Avertissements recalculés sur les valeurs corrigées. */
  avertissements(coteTotale: number | null, mise: number | null): AvertissementCapture[] {
    const lecture = this.lecture();
    if (lecture === null) {
      return [];
    }
    const nb = this.brouillon.selections().length;
    const produit = this.brouillon.coteProduit();
    const liste = lecture.avertissements.filter((a) => a.type === 'PLUSIEURS_TICKETS');
    if (lecture.nbAnnonce !== null && lecture.nbAnnonce !== nb) {
      liste.push({ type: 'NB_SELECTIONS', lu: nb, calcule: lecture.nbAnnonce });
    }
    if (nb > 1 && coteTotale !== null && produit !== null && ecartCoteTotale(coteTotale, produit)) {
      liste.push({ type: 'ECART_COTE_TOTALE', lu: coteTotale, calcule: produit });
    }
    const gains = lecture.gainsPossibles;
    if (gains !== null && mise !== null && coteTotale !== null && ecartGains(gains, mise, coteTotale)) {
      liste.push({ type: 'ECART_GAINS', lu: gains, calcule: Math.round(mise * coteTotale * 100) / 100 });
    }
    return liste;
  }

  private synchroniserSimple(): void {
    const selections = this.brouillon.selections();
    if (selections.length === 1 && selections[0].cote >= 1.01) {
      this.etat.form.controls.coteFinale.setValue(versSaisie(selections[0].cote));
      this.ticketVerifie('COTE_TOTALE');
    }
  }

  private construire(lue: SelectionLue, groupe: PropositionsParMatch | null, propositionId: number | null): SelectionChoisie {
    const p = groupe?.propositions.find((x) => x.id === propositionId);
    if (groupe && p) {
      const liee = depuisProposition(groupe, p);
      return {
        ...liee,
        cote: lue.cote ?? p.cote ?? 0,
        remplacant: lue.remplacant,
        choix: lue.remplacant ? avecRemplacant(p.choix) : p.choix,
      };
    }
    const choix = lue.choix ?? '';
    return {
      cle: this.brouillon.nouvelleClePerso(),
      propositionId: null,
      // Match reconnu : même nom, sport et compétition qu'au journal, comme « + Sélection perso ».
      sport: groupe?.sport ?? null,
      competition: groupe?.competition ?? null,
      match: groupe?.match ?? lue.match ?? '',
      marche: lue.marche ?? '',
      choix: lue.remplacant && choix ? avecRemplacant(choix) : choix,
      cote: lue.cote ?? 0,
      coteProposee: null,
      famille: lue.famille,
      remplacant: lue.remplacant,
      statutProposition: null,
      niveauPari: null,
    };
  }
}

function sans(champs: ReadonlySet<ChampLu>, champ: ChampLu): ReadonlySet<ChampLu> {
  return new Set([...champs].filter((c) => c !== champ));
}
