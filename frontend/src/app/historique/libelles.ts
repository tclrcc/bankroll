import { Ressenti, Ticket } from '../core/api';

type Origine = Ticket['origine'];

export const LIBELLES_ORIGINE: Record<Origine, string> = {
  SKILL: 'Skill',
  PERSO: 'Perso',
  MIXTE: 'Mixte',
};

export const LIBELLES_RESSENTI: Record<Ressenti, string> = {
  SUIVI_ANALYSE: "Suivi l'analyse",
  CONTRE_ANALYSE: "Contre l'analyse",
  SANS_AVIS: 'Sans avis',
};

/**
 * Titre d'une ligne de l'Historique : simple → « Match · choix » ; combiné → « Combiné (4) · A - B, C - D +2 » (les
 * deux premiers matchs distincts, puis le nombre de matchs restants).
 */
export function titreTicket(t: Pick<Ticket, 'nbSelections' | 'selections'>): string {
  if (t.nbSelections <= 1) {
    const s = t.selections[0];
    return s ? `${s.match} · ${s.choix}` : 'Simple';
  }
  const matchs = [...new Set(t.selections.map((s) => s.match))];
  const restants = matchs.length - 2;
  return `Combiné (${t.nbSelections}) · ${matchs.slice(0, 2).join(', ')}${restants > 0 ? ` +${restants}` : ''}`;
}

/** Raccourcis de période de l'Historique (journées de jeu, bornes incluses). */
export function jourMoinsJours(jour: string, jours: number): string {
  const d = new Date(`${jour}T00:00:00Z`);
  d.setUTCDate(d.getUTCDate() - jours);
  return d.toISOString().slice(0, 10);
}

export function premierDuMois(jour: string): string {
  return `${jour.slice(0, 7)}-01`;
}
