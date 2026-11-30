import { decalerJour, periodeDe } from './periode';

describe('périodes de l’écran Stats', () => {
  it('7 et 30 derniers jours incluent aujourd’hui', () => {
    expect(periodeDe('7j', '2026-11-30')).toEqual({ du: '2026-11-24', au: '2026-11-30' });
    expect(periodeDe('30j', '2026-11-30')).toEqual({ du: '2026-11-01', au: '2026-11-30' });
  });

  it('« ce mois » va du 1er à aujourd’hui, « mois dernier » couvre le mois précédent entier', () => {
    expect(periodeDe('mois', '2026-11-15')).toEqual({ du: '2026-11-01', au: '2026-11-15' });
    expect(periodeDe('moisDernier', '2026-11-15')).toEqual({ du: '2026-10-01', au: '2026-10-31' });
  });

  it('« mois dernier » passe l’année et gère février', () => {
    expect(periodeDe('moisDernier', '2026-01-10')).toEqual({ du: '2025-12-01', au: '2025-12-31' });
    expect(periodeDe('moisDernier', '2028-03-02')).toEqual({ du: '2028-02-01', au: '2028-02-29' });
  });

  it('« tout » n’envoie aucune borne', () => {
    expect(periodeDe('tout', '2026-11-30')).toEqual({ du: null, au: null });
  });

  it('décale une journée à travers les fins de mois', () => {
    expect(decalerJour('2026-03-01', -1)).toBe('2026-02-28');
    expect(decalerJour('2026-12-31', 1)).toBe('2027-01-01');
  });
});
