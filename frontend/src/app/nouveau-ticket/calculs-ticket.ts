import {
  CreationTicketRequete,
  ModificationTicketRequete,
  Proposition,
  PropositionsParMatch,
  RapportImport,
  Ressenti,
  SelectionModifieeRequete,
  SelectionRequete,
  SelectionTicket,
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
  /** Cote réellement prise : pré-remplie avec celle du journal, éditable à l'étape 2. */
  cote: number;
  /** Cote du journal au moment de la liaison ; null pour une sélection perso. */
  coteProposee: number | null;
  famille: string | null;
  /** Variante « ou son remplaçant » : le choix porte le suffixe (familles Buteur et Décisif seulement). */
  remplacant: boolean;
  statutProposition: string | null;
  niveauPari: string | null;
  /** Id de la sélection existante (édition d'un ticket) ; absent pour une sélection ajoutée dans le brouillon. */
  id?: number | null;
}

/** Clé locale d'une sélection existante : sa proposition si elle est liée (même case cochée qu'à la création). */
export function cleSelectionExistante(s: Pick<SelectionTicket, 'id' | 'propositionId'>): string {
  return s.propositionId !== null ? cleProposition(s.propositionId) : `s-${s.id}`;
}

export function depuisSelectionTicket(s: SelectionTicket): SelectionChoisie {
  return {
    cle: cleSelectionExistante(s),
    id: s.id,
    propositionId: s.propositionId,
    sport: s.sport,
    competition: s.competition,
    match: s.match,
    marche: s.marche,
    choix: s.choix,
    cote: s.cote,
    coteProposee: s.coteProposee,
    famille: s.famille,
    remplacant: s.remplacant,
    statutProposition: s.statutProposition,
    niveauPari: s.niveauPari,
  };
}

/** Sélection liée à une proposition du journal, à sa cote (point de départ de la cote prise). */
export function depuisProposition(groupe: PropositionsParMatch, p: Proposition): SelectionChoisie {
  return {
    cle: cleProposition(p.id),
    propositionId: p.id,
    sport: groupe.sport,
    competition: groupe.competition,
    match: groupe.match,
    marche: p.marche,
    choix: p.choix,
    cote: p.cote,
    coteProposee: p.cote,
    famille: p.famille,
    remplacant: false,
    statutProposition: p.statutProposition,
    niveauPari: p.niveauPari,
  };
}

export const SUFFIXE_REMPLACANT = ' (ou son remplaçant)';

/** « Krstovic » → « Krstovic (ou son remplaçant) » (une seule fois). Même règle que `Remplacant` côté serveur. */
export function avecRemplacant(choix: string): string {
  const propre = choix.trim();
  return propre.toLowerCase().endsWith(SUFFIXE_REMPLACANT.trim()) ? propre : propre + SUFFIXE_REMPLACANT;
}

/** « Krstovic (ou son remplaçant) » → « Krstovic ». */
export function sansRemplacant(choix: string): string {
  const propre = choix.trim();
  return propre.toLowerCase().endsWith(SUFFIXE_REMPLACANT.trim())
    ? propre.slice(0, propre.length - SUFFIXE_REMPLACANT.length + 1).trim()
    : propre;
}

/** Familles du journal qui proposent la bascule « + remplaçant » : Buteur et Décisif (sans casse ni accent). */
export function familleAvecRemplacant(famille: string | null | undefined): boolean {
  const f = (famille ?? '')
    .normalize('NFD')
    .replace(/\p{Diacritic}/gu, '')
    .trim()
    .toLowerCase();
  return f === 'buteur' || f === 'decisif';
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

/** Identité d'un match de la liste (un même nom peut revenir un autre jour ou dans une autre compétition). */
export function cleMatch(g: Pick<PropositionsParMatch, 'date' | 'sport' | 'competition' | 'match'>): string {
  return `${g.date}|${g.sport ?? ''}|${g.competition ?? ''}|${g.match}`;
}

/** Match terminé : toutes ses propositions ont un résultat G / P / R au journal. */
export function matchTermine(g: PropositionsParMatch): boolean {
  return g.propositions.length > 0 && g.propositions.every((p) => p.resultat !== 'EN_ATTENTE');
}

/** Sépare les matchs à jouer des matchs terminés (section repliée en bas de liste) ; l'ordre est conservé. */
export function separerTermines(groupes: readonly PropositionsParMatch[]): {
  aJouer: PropositionsParMatch[];
  termines: PropositionsParMatch[];
} {
  return {
    aJouer: groupes.filter((g) => !matchTermine(g)),
    termines: groupes.filter((g) => matchTermine(g)),
  };
}

/** Nombre de propositions du match déjà cochées. */
export function nombreCochees(g: PropositionsParMatch, cochees: ReadonlySet<number>): number {
  return g.propositions.filter((p) => cochees.has(p.id)).length;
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

/** `fraction` d'unité en euros, arrondie au centime HALF_UP (calcul en entiers : pas d'erreur de flottant). */
function fractionUnite(unite: number, numerateur: number, denominateur: number): number {
  const centimes = Math.round(unite * 100);
  return Math.floor((centimes * numerateur + denominateur / 2) / denominateur) / 100;
}

/** Raccourcis de mise (SPEC §8) : 0,25 u, 0,5 u, 1 u, 2 u, 5 €, 10 €, arrondis au centime HALF_UP. */
export function raccourcisMise(unite: number): Raccourci[] {
  return [
    { libelle: '0,25 u', montant: fractionUnite(unite, 25, 100) },
    { libelle: '0,5 u', montant: fractionUnite(unite, 50, 100) },
    { libelle: '1 u', montant: fractionUnite(unite, 1, 1) },
    { libelle: '2 u', montant: fractionUnite(unite, 2, 1) },
    { libelle: '5 €', montant: 5 },
    { libelle: '10 €', montant: 10 },
  ];
}

/** Mise par défaut : 1 unité. */
export function miseUneUnite(unite: number): number {
  return fractionUnite(unite, 1, 1);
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

function persoVersRequete(s: SelectionChoisie): SelectionRequete {
  return {
    sport: s.sport,
    competition: s.competition,
    match: s.match,
    marche: s.marche,
    choix: s.choix,
    cote: s.cote,
    famille: s.famille,
    remplacant: s.remplacant,
  };
}

/**
 * Corps de {@code POST /api/tickets} : proposition liée = son id (le serveur copie le snapshot) + la cote réellement
 * prise et la variante « remplaçant ».
 */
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
        ? { propositionId: s.propositionId, cote: s.cote, remplacant: s.remplacant }
        : persoVersRequete(s),
    ),
  };
}

export interface ValeursModification extends ValeursTicket {
  /** Instant ISO de la pose (déjà converti depuis la saisie à l'heure de Paris). */
  datePose: string;
}

/**
 * Corps de {@code PUT /api/tickets/{id}} : liste complète des sélections dans l'ordre. Une sélection existante est
 * envoyée avec son id et ses champs corrigeables (le lien à la proposition ne se change pas) ; une nouvelle
 * proposition par son id, sa cote et sa variante remplaçant ; une nouvelle sélection perso avec ses champs complets.
 */
export function construireModification(
  valeurs: ValeursModification,
  selections: readonly SelectionChoisie[],
): ModificationTicketRequete {
  return {
    datePose: valeurs.datePose,
    categorieId: valeurs.categorieId,
    mise: valeurs.mise,
    freebet: valeurs.freebet,
    coteFinale: valeurs.coteFinale,
    boost: valeurs.boost,
    ressenti: valeurs.ressenti,
    note: valeurs.note.trim() || null,
    depassementAccepte: valeurs.depassementAccepte,
    motifDepassement: valeurs.depassementAccepte ? valeurs.motifDepassement.trim() || null : null,
    selections: selections.map<SelectionModifieeRequete>((s) =>
      s.id != null
        ? { id: s.id, match: s.match, marche: s.marche, choix: s.choix, cote: s.cote, remplacant: s.remplacant }
        : s.propositionId !== null
          ? { propositionId: s.propositionId, cote: s.cote, remplacant: s.remplacant }
          : persoVersRequete(s),
    ),
  };
}
