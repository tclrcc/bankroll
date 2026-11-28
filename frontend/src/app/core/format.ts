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
