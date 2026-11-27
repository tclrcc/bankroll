import {
  CreationTicketRequete,
  PropositionsParMatch,
  RapportImport,
  Ressenti,
  SelectionRequete,
} from '../core/api';
import { coteCombinee } from '../core/cote';

/** Sélection choisie à l'étape 1 : une proposition du journal, ou une sélection perso. */
export interface SelectionChoisie {
  /** Clé locale stable : `p-<id>` pour une proposition, `perso-<n>` pour une sélection perso. */
  cle: string;
  propositionId: number | null;
  sport: string | null;
  competition: string | null;
  match: string;
  marche: string;
  choix: string;
  cote: number;
  statutProposition: string | null;
  niveauPari: string | null;
}

export function cleProposition(id: number): string {
  return `p-${id}`;
}

/** « Retiré » dans la colonne Statut du journal (texte libre : on compare sans casse ni accent). */
export function estRetiree(statut: string | null | undefined): boolean {
  return (statut ?? '')
    .normalize('NFD')
    .replace(/\p{Diacritic}/gu, '')
    .trim()
    .toLowerCase()
    .startsWith('retire');
}

export interface FiltreGroupes {
  sport: string | null;
  afficherRetirees: boolean;
  /** Propositions cochées : jamais masquées, même retirées. */
  cochees: ReadonlySet<number>;
}

/** Filtre sport + masquage des retirées ; un match sans proposition visible disparaît. */
export function filtrerGroupes(groupes: readonly PropositionsParMatch[], filtre: FiltreGroupes): PropositionsParMatch[] {
  return groupes
    .filter((g) => filtre.sport === null || (g.sport ?? '').toLowerCase() === filtre.sport.toLowerCase())
    .map((g) => ({
      ...g,
      propositions: g.propositions.filter(
        (p) => filtre.afficherRetirees || !estRetiree(p.statutProposition) || filtre.cochees.has(p.id),
      ),
    }))
    .filter((g) => g.propositions.length > 0);
}

export function nombreRetirees(groupes: readonly PropositionsParMatch[]): number {
  return groupes.reduce((n, g) => n + g.propositions.filter((p) => estRetiree(p.statutProposition)).length, 0);
}

export function sportsDisponibles(groupes: readonly PropositionsParMatch[]): string[] {
  const sports = new Set<string>();
  for (const g of groupes) {
    if (g.sport) {
      sports.add(g.sport);
    }
  }
  return [...sports];
}

/** Matchs distincts de la journée, pour l'autocomplétion de « + Sélection perso ». */
export function matchsConnus(groupes: readonly PropositionsParMatch[]): PropositionsParMatch[] {
  const vus = new Map<string, PropositionsParMatch>();
  for (const g of groupes) {
    const cle = g.match.trim().toLowerCase();
    if (!vus.has(cle)) {
      vus.set(cle, g);
    }
  }
  return [...vus.values()];
}

/** Libellé du jour d'un match par rapport à la journée de jeu courante : vide si c'est la même. */
export function libelleJour(date: string, journeeCourante: string | null): string {
  if (!journeeCourante || date === journeeCourante) {
    return '';
  }
  const ecart = Math.round((Date.parse(date) - Date.parse(journeeCourante)) / 86_400_000);
  if (ecart === -1) {
    return 'Hier';
  }
  if (ecart === 1) {
    return 'Demain';
  }
  const [, mois, jour] = date.split('-');
  return `${jour}/${mois}`;
}

/** « il y a 4 min » à partir de l'instant du dernier import. */
export function libelleSynchro(dernier: RapportImport | null, maintenant: number): string {
  if (!dernier) {
    return 'Journal jamais synchronisé';
  }
  const minutes = Math.max(0, Math.floor((maintenant - Date.parse(dernier.date)) / 60_000));
  const duree =
    minutes < 1
      ? "à l'instant"
      : minutes < 60
        ? `il y a ${minutes} min`
        : minutes < 24 * 60
          ? `il y a ${Math.floor(minutes / 60)} h`
          : `il y a ${Math.floor(minutes / (24 * 60))} j`;
  return dernier.succes ? `Journal synchronisé ${duree}` : `Dernière synchronisation en échec ${duree}`;
}

export interface Raccourci {
  libelle: string;
  montant: number;
}

/** Raccourcis de mise (SPEC §8) : 1 u, 2 u, 5 €, 10 €. */
export function raccourcisMise(unite: number): Raccourci[] {
  const euros = (n: number) => Math.round(n * 100) / 100;
  return [
    { libelle: '1 u', montant: euros(unite) },
    { libelle: '2 u', montant: euros(unite * 2) },
    { libelle: '5 €', montant: 5 },
    { libelle: '10 €', montant: 10 },
  ];
}

/** Cote pré-remplie du combiné (SPEC §5.4) ; null tant qu'aucune sélection n'est choisie. */
export function coteProduit(selections: readonly SelectionChoisie[]): number | null {
  return coteCombinee(selections.map((s) => s.cote));
}

export interface ValeursTicket {
  categorieId: number;
  mise: number;
  freebet: boolean;
  coteFinale: number;
  boost: boolean;
  ressenti: Ressenti | null;
  note: string;
  depassementAccepte: boolean;
  motifDepassement: string;
}

/** Corps de {@code POST /api/tickets} : proposition liée = son id seul (le serveur copie le snapshot). */
export function construireCreation(
  valeurs: ValeursTicket,
  selections: readonly SelectionChoisie[],
): CreationTicketRequete {
  return {
    categorieId: valeurs.categorieId,
    mise: valeurs.mise,
    freebet: valeurs.freebet,
    coteFinale: valeurs.coteFinale,
    boost: valeurs.boost,
    ressenti: valeurs.ressenti,
    note: valeurs.note.trim() || null,
    depassementAccepte: valeurs.depassementAccepte,
    motifDepassement: valeurs.depassementAccepte ? valeurs.motifDepassement.trim() || null : null,
    selections: selections.map<SelectionRequete>((s) =>
      s.propositionId !== null
        ? { propositionId: s.propositionId }
        : { sport: s.sport, competition: s.competition, match: s.match, marche: s.marche, choix: s.choix, cote: s.cote },
    ),
  };
}
