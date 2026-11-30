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

/** Raccourcis de période de l'Historique (journées de jeu, bornes incluses). */
export function jourMoinsJours(jour: string, jours: number): string {
  const d = new Date(`${jour}T00:00:00Z`);
  d.setUTCDate(d.getUTCDate() - jours);
  return d.toISOString().slice(0, 10);
}

export function premierDuMois(jour: string): string {
  return `${jour.slice(0, 7)}-01`;
}
