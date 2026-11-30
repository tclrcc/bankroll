import { norm } from '../testing/fixtures';
import { classeGain, formatCote, formatDateHeure, formatEuros, formatJour, formatPourcent, lireDecimal, lireMontantSigne, versSaisie } from './format';

describe('format français', () => {
  it('formate les montants à la française', () => {
    expect(norm(formatEuros(1234.5))).toBe('1 234,50 €');
    expect(norm(formatEuros(0))).toBe('0,00 €');
  });

  it('affiche toujours le signe d’un gain (zéro sans signe)', () => {
    expect(norm(formatEuros(8.5, true))).toBe('+8,50 €');
    expect(norm(formatEuros(-5, true))).toMatch(/^[-−]5,00 €$/);
    expect(norm(formatEuros(0, true))).toBe('0,00 €');
  });

  it('formate les cotes avec une virgule et 2 décimales', () => {
    expect(formatCote(1.85)).toBe('1,85');
    expect(formatCote(2)).toBe('2,00');
    expect(formatCote(4.62)).toBe('4,62');
  });

  it('colore : vert positif, rouge négatif', () => {
    expect(classeGain(1)).toBe('positif');
    expect(classeGain(-1)).toBe('negatif');
    expect(classeGain(0)).toBe('');
  });

  it('lit les saisies françaises et anglaises', () => {
    expect(lireDecimal('1,85')).toBe(1.85);
    expect(lireDecimal('1.85')).toBe(1.85);
    expect(lireDecimal(' 1 234,5 ')).toBe(1234.5);
    expect(lireDecimal('12')).toBe(12);
    expect(lireDecimal('')).toBeNull();
    expect(lireDecimal('abc')).toBeNull();
    expect(lireDecimal('-3')).toBeNull();
    expect(lireDecimal('1,2,3')).toBeNull();
  });

  it('formate les dates à la française, fuseau Europe/Paris', () => {
    expect(formatJour('2026-11-29')).toBe('29 nov.');
    expect(norm(formatDateHeure('2026-11-27T17:30:00Z'))).toContain('27 nov.');
    expect(norm(formatDateHeure('2026-11-27T17:30:00Z'))).toContain('18:30');
  });

  it('remet un nombre en saisie à la française', () => {
    expect(versSaisie(4.62)).toBe('4,62');
    expect(versSaisie(5)).toBe('5');
  });

  it('lit un montant signé (ajustements) avec virgule, signe moins typographique ou plus', () => {
    expect(lireMontantSigne('-5,50')).toBe(-5.5);
    expect(lireMontantSigne('−12')).toBe(-12);
    expect(lireMontantSigne('+3')).toBe(3);
    expect(lireMontantSigne('7,25')).toBe(7.25);
    expect(lireMontantSigne('- 1 000,5')).toBe(-1000.5);
    expect(lireMontantSigne('')).toBeNull();
    expect(lireMontantSigne('-')).toBeNull();
    expect(lireMontantSigne('abc')).toBeNull();
    expect(lireMontantSigne('--5')).toBeNull();
  });

  it('formate un ratio en pourcentage à une décimale, avec signe pour le ROI, « — » sans valeur', () => {
    expect(norm(formatPourcent(0.1234))).toBe('12,3 %');
    expect(norm(formatPourcent(0.5))).toBe('50,0 %');
    expect(norm(formatPourcent(0.1234, true))).toBe('+12,3 %');
    expect(norm(formatPourcent(-0.056, true))).toMatch(/^[-−]5,6 %$/);
    expect(norm(formatPourcent(0, true))).toBe('0,0 %');
    expect(formatPourcent(null)).toBe('—');
    expect(formatPourcent(undefined, true)).toBe('—');
  });
});
