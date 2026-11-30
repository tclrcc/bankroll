/** Raccourcis de période de l'écran Stats ; les bornes sont des journées de jeu AAAA-MM-JJ (incluses). */
export type RaccourciPeriode = '7j' | 'mois' | 'moisDernier' | '30j' | 'tout' | 'perso';

export interface Periode {
  du: string | null;
  au: string | null;
}

export const RACCOURCIS: { valeur: Exclude<RaccourciPeriode, 'perso'>; libelle: string }[] = [
  { valeur: '7j', libelle: '7 jours' },
  { valeur: 'mois', libelle: 'Ce mois' },
  { valeur: 'moisDernier', libelle: 'Mois dernier' },
  { valeur: '30j', libelle: '30 jours' },
  { valeur: 'tout', libelle: 'Tout' },
];

function versJour(date: Date): string {
  return date.toISOString().slice(0, 10);
}

function depuisJour(jour: string): Date {
  return new Date(`${jour}T00:00:00Z`);
}

/** Décale une journée AAAA-MM-JJ de {@code n} jours (calcul en UTC : pas de décalage d'heure d'été). */
export function decalerJour(jour: string, n: number): string {
  const date = depuisJour(jour);
  date.setUTCDate(date.getUTCDate() + n);
  return versJour(date);
}

/** Période d'un raccourci, `aujourdhui` étant la journée courante AAAA-MM-JJ. */
export function periodeDe(raccourci: Exclude<RaccourciPeriode, 'perso'>, aujourdhui: string): Periode {
  const [annee, mois] = aujourdhui.split('-').map(Number);
  switch (raccourci) {
    case '7j':
      return { du: decalerJour(aujourdhui, -6), au: aujourdhui };
    case '30j':
      return { du: decalerJour(aujourdhui, -29), au: aujourdhui };
    case 'mois':
      return { du: versJour(new Date(Date.UTC(annee, mois - 1, 1))), au: aujourdhui };
    case 'moisDernier':
      return {
        du: versJour(new Date(Date.UTC(annee, mois - 2, 1))),
        au: versJour(new Date(Date.UTC(annee, mois - 1, 0))),
      };
    case 'tout':
      return { du: null, au: null };
  }
}
