import { Pipe, PipeTransform } from '@angular/core';

/** Formats français (SPEC §8) : `1 234,50 €`, `1,85`, signe toujours affiché pour les gains. */

const EUROS = new Intl.NumberFormat('fr-FR', { style: 'currency', currency: 'EUR' });
const EUROS_SIGNES = new Intl.NumberFormat('fr-FR', {
  style: 'currency',
  currency: 'EUR',
  signDisplay: 'exceptZero',
});
const COTE = new Intl.NumberFormat('fr-FR', { minimumFractionDigits: 2, maximumFractionDigits: 3 });

/** Montant en euros ; {@code signe} : `+8,50 €` / `−5,00 €` (zéro sans signe). */
export function formatEuros(valeur: number, signe = false): string {
  return (signe ? EUROS_SIGNES : EUROS).format(valeur);
}

/** Cote à 2 décimales (3 si la cote stockée en a 3 significatives) : `1,85`. */
export function formatCote(valeur: number): string {
  return COTE.format(valeur);
}

const POURCENT = new Intl.NumberFormat('fr-FR', { style: 'percent', minimumFractionDigits: 1, maximumFractionDigits: 1 });
const POURCENT_SIGNE = new Intl.NumberFormat('fr-FR', {
  style: 'percent',
  minimumFractionDigits: 1,
  maximumFractionDigits: 1,
  signDisplay: 'exceptZero',
});

/** Ratio de l'API (0,1234) → `12,3 %` ; `signe` : `+12,3 %` (ROI). « — » quand il n'y a pas de valeur. */
export function formatPourcent(ratio: number | null | undefined, signe = false): string {
  if (ratio === null || ratio === undefined) {
    return '—';
  }
  return (signe ? POURCENT_SIGNE : POURCENT).format(ratio);
}

const JOUR = new Intl.DateTimeFormat('fr-FR', { day: 'numeric', month: 'short', timeZone: 'UTC' });
const DATE_HEURE = new Intl.DateTimeFormat('fr-FR', {
  weekday: 'short',
  day: 'numeric',
  month: 'short',
  hour: '2-digit',
  minute: '2-digit',
  timeZone: 'Europe/Paris',
});

/** Journée AAAA-MM-JJ → `29 nov.` */
export function formatJour(jour: string): string {
  return JOUR.format(new Date(`${jour}T00:00:00Z`));
}

/** Instant ISO → `ven. 27 nov., 18:30` (Europe/Paris). */
export function formatDateHeure(instant: string): string {
  return DATE_HEURE.format(new Date(instant));
}

/** Classe CSS de couleur d'un gain : vert positif, rouge négatif (SPEC §8). */
export function classeGain(valeur: number): string {
  return valeur > 0 ? 'positif' : valeur < 0 ? 'negatif' : '';
}

/** Lit un nombre saisi à la française (`1 234,50`, `1,85`) ou à l'anglaise (`1.85`) ; null si invalide. */
export function lireDecimal(saisie: string | number | null | undefined): number | null {
  if (typeof saisie === 'number') {
    return Number.isFinite(saisie) ? saisie : null;
  }
  const propre = (saisie ?? '').replace(/[\s  ]/g, '').replace(',', '.');
  if (!/^\d+(\.\d+)?$/.test(propre)) {
    return null;
  }
  return Number(propre);
}

/** Comme {@link lireDecimal} mais accepte un signe (`-5`, `−5`, `+5,50`) : ajustements de bankroll. */
export function lireMontantSigne(saisie: string | null | undefined): number | null {
  const propre = (saisie ?? '').trim();
  const negatif = /^[-−–]/.test(propre);
  const valeur = lireDecimal(propre.replace(/^[-−–+]\s*/, ''));
  return valeur === null ? null : negatif ? -valeur : valeur;
}

/** Date du jour au format AAAA-MM-JJ, fuseau Europe/Paris. */
export function aujourdhuiParis(): string {
  return new Intl.DateTimeFormat('sv-SE', { timeZone: 'Europe/Paris' }).format(new Date());
}

/** Nombre → valeur de champ de saisie : `4,62` (virgule, sans séparateur de milliers). */
export function versSaisie(valeur: number): string {
  return String(valeur).replace('.', ',');
}

const PARTIES_PARIS = new Intl.DateTimeFormat('en-CA', {
  timeZone: 'Europe/Paris',
  hourCycle: 'h23',
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
  hour: '2-digit',
  minute: '2-digit',
  second: '2-digit',
});

/** Heure murale de Paris à l'instant {@code ms}, relue comme si c'était de l'UTC (ms). */
function muraleParisEnMs(ms: number): number {
  const p: Record<string, number> = {};
  for (const partie of PARTIES_PARIS.formatToParts(new Date(ms))) {
    p[partie.type] = Number(partie.value);
  }
  return Date.UTC(p['year'], p['month'] - 1, p['day'], p['hour'], p['minute'], p['second']);
}

/** Instant ISO → valeur d'un champ `datetime-local` à l'heure de Paris : `2026-11-27T18:30`. */
export function instantVersSaisieParis(instant: string): string {
  const ms = Date.parse(instant);
  if (Number.isNaN(ms)) {
    return '';
  }
  return new Date(muraleParisEnMs(ms)).toISOString().slice(0, 16);
}

/**
 * Valeur d'un champ `datetime-local` (heure de Paris, `2026-11-27T18:30`) → instant ISO UTC ; null si illisible.
 * Le décalage est celui de Paris à la date saisie (hiver +1, été +2) ; une heure inexistante (saut de mars) est
 * décalée d'une heure vers l'avant, une heure répétée (octobre) prend la première occurrence (heure d'été).
 */
export function saisieParisVersInstant(saisie: string): string | null {
  const m = /^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})$/.exec((saisie ?? '').trim());
  if (!m) {
    return null;
  }
  const [annee, mois, jour, heure, minute] = m.slice(1).map(Number);
  const mural = Date.UTC(annee, mois - 1, jour, heure, minute);
  if (Number.isNaN(mural) || new Date(mural).getUTCMonth() !== mois - 1) {
    return null;
  }
  // Essaie les deux décalages possibles (été puis hiver) et garde celui qui redonne l'heure saisie.
  for (const decalageHeures of [2, 1]) {
    const candidat = mural - decalageHeures * 3_600_000;
    if (muraleParisEnMs(candidat) === mural) {
      return new Date(candidat).toISOString();
    }
  }
  // Heure inexistante (02:30 le jour du passage à l'heure d'été) : on avance d'une heure.
  return new Date(mural - 3_600_000).toISOString();
}

@Pipe({ name: 'euros' })
export class EurosPipe implements PipeTransform {
  transform(valeur: number | null | undefined, signe = false): string {
    return valeur === null || valeur === undefined ? '' : formatEuros(valeur, signe);
  }
}

@Pipe({ name: 'cote' })
export class CotePipe implements PipeTransform {
  transform(valeur: number | null | undefined): string {
    return valeur === null || valeur === undefined ? '' : formatCote(valeur);
  }
}
