import { LigneFatales, LigneStatsSelections, LigneStatsTickets } from '../core/api';
import { classeGain, formatEuros, formatPourcent } from '../core/format';
import { Colonne } from './tableau-stats';

/** Libellés français des `cle` qui sont des noms d'enum (origine, ressenti). */
const LIBELLES_ENUM: Record<string, string> = {
  SKILL: 'Skill',
  PERSO: 'Perso',
  MIXTE: 'Mixte',
  SUIVI_ANALYSE: "Suivi l'analyse",
  CONTRE_ANALYSE: "Contre l'analyse",
  SANS_AVIS: 'Sans avis',
  AUCUN: 'Sans ressenti',
};

export function libelleCle(cle: string): string {
  return LIBELLES_ENUM[cle] ?? cle;
}

/** Montant signé, ou « — ». */
export const euros = (valeur: number | null): string => (valeur === null ? '—' : formatEuros(valeur, true));
const montant = (valeur: number): string => formatEuros(valeur);
const nombre = (valeur: number): string => String(valeur);
const classeRatio = (valeur: number | null): string => (valeur === null ? '' : classeGain(valeur));

export function colonnesTickets(titreCle: string): Colonne<LigneStatsTickets>[] {
  return [
    { titre: titreCle, valeur: (l) => libelleCle(l.cle), texte: true },
    { titre: 'Tickets', valeur: (l) => nombre(l.nbTickets) },
    { titre: 'G', valeur: (l) => nombre(l.nbGagnes) },
    { titre: 'P', valeur: (l) => nombre(l.nbPerdus) },
    { titre: 'CO', valeur: (l) => nombre(l.nbCashOut) },
    { titre: 'R', valeur: (l) => nombre(l.nbRembourses) },
    { titre: 'Mises', valeur: (l) => montant(l.mises) },
    { titre: 'Bilan', valeur: (l) => euros(l.gainNet), classe: (l) => classeGain(l.gainNet) },
    { titre: 'ROI', valeur: (l) => formatPourcent(l.roi, true), classe: (l) => classeRatio(l.roi) },
    { titre: 'Réussite', valeur: (l) => formatPourcent(l.tauxReussite) },
  ];
}

export function colonnesSelections(titreCle: string): Colonne<LigneStatsSelections>[] {
  return [
    { titre: titreCle, valeur: (l) => libelleCle(l.cle), texte: true },
    { titre: 'G', valeur: (l) => nombre(l.nbGagnees) },
    { titre: 'P', valeur: (l) => nombre(l.nbPerdues) },
    { titre: 'A', valeur: (l) => nombre(l.nbAnnulees) },
    { titre: 'Réussite', valeur: (l) => formatPourcent(l.tauxReussite) },
    { titre: 'Simples', valeur: (l) => nombre(l.simples.nbTickets) },
    { titre: 'Bilan simples', valeur: (l) => euros(l.simples.gainNet), classe: (l) => classeGain(l.simples.gainNet) },
    { titre: 'ROI simples', valeur: (l) => formatPourcent(l.simples.roi, true), classe: (l) => classeRatio(l.simples.roi) },
  ];
}

export function colonnesFatales(titreCle: string): Colonne<LigneFatales>[] {
  return [
    { titre: titreCle, valeur: (l) => libelleCle(l.cle), texte: true },
    { titre: 'Fatales', valeur: (l) => nombre(l.nbFatales) },
    { titre: 'En combiné', valeur: (l) => nombre(l.nbEnCombine) },
    { titre: 'Part fatale', valeur: (l) => formatPourcent(l.taux) },
  ];
}
