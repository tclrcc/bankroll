import { instantVersSaisieParis, saisieParisVersInstant } from './format';

describe('heure de Paris pour les champs date/heure', () => {
  it('convertit un instant en heure murale de Paris, hiver (+1) comme été (+2)', () => {
    expect(instantVersSaisieParis('2026-11-27T17:30:00Z')).toBe('2026-11-27T18:30');
    expect(instantVersSaisieParis('2026-07-15T18:00:00Z')).toBe('2026-07-15T20:00');
    expect(instantVersSaisieParis('2026-11-27T18:30:00+01:00')).toBe('2026-11-27T18:30');
    expect(instantVersSaisieParis('n’importe quoi')).toBe('');
  });

  it('convertit une saisie en instant UTC selon le décalage de la date', () => {
    expect(saisieParisVersInstant('2026-11-27T18:30')).toBe('2026-11-27T17:30:00.000Z');
    expect(saisieParisVersInstant('2026-07-15T20:00')).toBe('2026-07-15T18:00:00.000Z');
  });

  it('passage à l’heure d’été (29 mars 2026, 02:00 → 03:00)', () => {
    expect(saisieParisVersInstant('2026-03-29T01:30')).toBe('2026-03-29T00:30:00.000Z'); // CET
    expect(saisieParisVersInstant('2026-03-29T03:30')).toBe('2026-03-29T01:30:00.000Z'); // CEST
    // 02:30 n'existe pas : on avance d'une heure (03:30 à Paris)
    expect(instantVersSaisieParis(saisieParisVersInstant('2026-03-29T02:30')!)).toBe('2026-03-29T03:30');
  });

  it('passage à l’heure d’hiver (25 octobre 2026, 03:00 → 02:00) : 02:30 prend la première occurrence', () => {
    expect(saisieParisVersInstant('2026-10-25T01:30')).toBe('2026-10-24T23:30:00.000Z'); // CEST
    expect(saisieParisVersInstant('2026-10-25T02:30')).toBe('2026-10-25T00:30:00.000Z'); // CEST (1re fois)
    expect(saisieParisVersInstant('2026-10-25T04:00')).toBe('2026-10-25T03:00:00.000Z'); // CET
  });

  it('fait l’aller-retour sans dérive, y compris autour des changements d’heure', () => {
    for (const saisie of ['2026-01-10T00:05', '2026-03-29T01:59', '2026-03-29T03:00', '2026-10-25T04:00', '2026-12-31T23:59']) {
      expect(instantVersSaisieParis(saisieParisVersInstant(saisie)!)).toBe(saisie);
    }
  });

  it('refuse une saisie illisible ou une date impossible', () => {
    expect(saisieParisVersInstant('')).toBeNull();
    expect(saisieParisVersInstant('27/11/2026 18:30')).toBeNull();
    expect(saisieParisVersInstant('2026-02-30T10:00')).toBeNull();
  });
});
