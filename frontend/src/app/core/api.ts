import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';

/* Contrats de l'API du lot 3 (montants et cotes : nombres JSON). URLs relatives : résolues sous /bankroll/. */

export type StatutTicket = 'EN_COURS' | 'GAGNE' | 'PERDU' | 'REMBOURSE' | 'CASH_OUT' | 'ANNULE';
export type ResultatSelection = 'EN_ATTENTE' | 'GAGNE' | 'PERDU' | 'ANNULE';
export type ResultatProposition = 'EN_ATTENTE' | 'GAGNE' | 'PERDU' | 'REMBOURSE';
export type Ressenti = 'SUIVI_ANALYSE' | 'CONTRE_ANALYSE' | 'SANS_AVIS';
export type ModeUnite = 'FIXE' | 'POURCENTAGE';
export type TypeDepassement =
  | 'PLAFOND_SOIREE'
  | 'STOP_LOSS_HEBDO'
  | 'STOP_LOSS_MENSUEL'
  | 'BUDGET_DEPOT'
  | 'MISE_SUPERIEURE_5_UNITES';

export interface Depassement {
  type: TypeDepassement;
  bloquant: boolean;
  seuil: number;
  valeur: number;
}

/* --- Paramètres --- */

export interface ParametresNonConfigures {
  configure: false;
}

export interface ParametresConfigures {
  configure: true;
  capitalInitial: number;
  dateDebut: string;
  modeUnite: ModeUnite;
  valeurUnite: number;
  budgetDepotMensuel: number | null;
  plafondSoiree: number | null;
  stopLossMensuel: number | null;
  stopLossHebdo: number | null;
}

export type Parametres = ParametresNonConfigures | ParametresConfigures;

export type ParametresRequete = Omit<ParametresConfigures, 'configure'>;

/* --- Résumé --- */

export interface Bilan {
  du: string;
  au: string;
  gainNet: number;
  nbTicketsRegles: number;
}

export interface Alerte {
  depassement: Depassement;
  jusquau: string;
}

export interface ResumeConfigure {
  configure: true;
  journeeCourante: string;
  bankrollCourante: number;
  disponible: number;
  misesEngagees: number;
  soldeFreebet: number;
  uniteDuMois: number;
  bilanJour: Bilan;
  bilanSemaine: Bilan;
  bilanMois: Bilan;
  aRegler: number;
  depassementsDuMois: number;
  alertes: Alerte[];
  /** Plafond soirée − mises non freebet non annulées de la journée courante ; null sans plafond (peut être < 0). */
  resteSoiree: number | null;
}

export type Resume = { configure: false } | ResumeConfigure;

/* --- Propositions --- */

export interface Proposition {
  id: number;
  marche: string;
  choix: string;
  cote: number;
  resultat: ResultatProposition;
  statutProposition: string | null;
  niveauPari: string | null;
  versionSkill: string | null;
  famille: string | null;
  commentaire: string | null;
  surface: string | null;
  niveauCompetition: string | null;
  /** Tickets non annulés qui contiennent déjà cette proposition (badge « Jouée ×n »). */
  nbTicketsJoues: number;
}

export interface PropositionsParMatch {
  date: string;
  sport: string | null;
  competition: string | null;
  match: string;
  propositions: Proposition[];
}

/* --- Tickets --- */

export interface Categorie {
  id: number;
  libelle: string;
  ordre: number;
  active: boolean;
}

export interface SelectionTicket {
  id: number;
  ordre: number;
  sport: string | null;
  competition: string | null;
  match: string;
  dateMatch: string | null;
  marche: string;
  choix: string;
  /** Cote réellement prise chez Betclic. */
  cote: number;
  /** Cote du journal au moment de la liaison ; null pour une sélection perso. */
  coteProposee: number | null;
  /** Variante « ou son remplaçant » (familles Buteur et Décisif) : le choix porte déjà le suffixe. */
  remplacant: boolean;
  famille: string | null;
  resultat: ResultatSelection;
  resultatImporte: boolean;
  propositionId: number | null;
  statutProposition: string | null;
  niveauPari: string | null;
  versionSkill: string | null;
  fataleSeule: boolean;
}

export interface Ticket {
  id: number;
  datePose: string;
  journeeJeu: string;
  categorie: Categorie;
  mise: number;
  freebet: boolean;
  coteFinale: number;
  boost: boolean;
  statut: StatutTicket;
  montantCashOut: number | null;
  gainCredite: number | null;
  gainNet: number | null;
  depassementLimite: boolean;
  motifDepassement: string | null;
  note: string | null;
  ressenti: Ressenti | null;
  origine: 'SKILL' | 'PERSO' | 'MIXTE';
  nbSelections: number;
  coteEstimee: number | null;
  selections: SelectionTicket[];
}

export interface TicketEnregistre {
  ticket: Ticket;
  avertissements: Depassement[];
}

export interface Page<T> {
  contenu: T[];
  page: number;
  taille: number;
  total: number;
  totalPages: number;
}

/** Sélection d'une création : liée (propositionId seul) ou perso (champs complets). */
export interface SelectionRequete {
  propositionId?: number;
  sport?: string | null;
  competition?: string | null;
  match?: string;
  marche?: string;
  choix?: string;
  /** Cote réellement prise (pour une liée : prime sur la cote du journal). */
  cote?: number;
  famille?: string | null;
  remplacant?: boolean;
}

export interface CreationTicketRequete {
  categorieId: number;
  mise: number;
  freebet: boolean;
  coteFinale: number;
  boost: boolean;
  ressenti: Ressenti | null;
  note: string | null;
  depassementAccepte: boolean;
  motifDepassement: string | null;
  selections: SelectionRequete[];
}

/** Modification d'un ticket (PUT /api/tickets/{id}) : `selections` absent = inchangées, présent = liste complète. */
export interface SelectionModifieeRequete {
  /** Id d'une sélection existante du ticket ; absent = nouvelle sélection (mêmes règles qu'à la création). */
  id?: number;
  propositionId?: number;
  sport?: string | null;
  competition?: string | null;
  match?: string;
  marche?: string;
  choix?: string;
  cote?: number;
  famille?: string | null;
  dateMatch?: string | null;
  remplacant?: boolean;
}

export interface ModificationTicketRequete {
  datePose: string;
  categorieId: number;
  mise: number;
  freebet: boolean;
  coteFinale: number;
  boost: boolean;
  ressenti: Ressenti | null;
  note: string | null;
  depassementAccepte: boolean;
  motifDepassement: string | null;
  selections?: SelectionModifieeRequete[];
}

/** Filtres de l'historique (GET /api/tickets) ; du/au = journées de jeu, bornes incluses. */
export interface FiltreTickets {
  du?: string;
  au?: string;
  categorieId?: number;
  statut?: StatutTicket;
  sport?: string;
  origine?: 'SKILL' | 'PERSO' | 'MIXTE';
  /** false = ignorer les tickets freebet (mise par défaut). */
  freebet?: boolean;
  page?: number;
  taille?: number;
}

/* --- Stats (GET /api/stats?du=&au=, journées de jeu incluses, bornes facultatives) --- */

/**
 * Ligne de bilan par ticket (tickets réglés non freebet). `roi` et `tauxReussite` sont des ratios (0,1234 = 12,34 %),
 * null quand le dénominateur est nul. `tauxReussite` = nbGagnes / (nbGagnes + nbPerdus + nbCashOut).
 * `cle` : libellé (catégorie, « 1 »…« 5+ », « Sans ressenti »…) ou nom d'enum (SKILL, PERSO, MIXTE, SUIVI_ANALYSE,
 * CONTRE_ANALYSE, SANS_AVIS, AUCUN pour un ressenti non renseigné).
 */
export interface LigneStatsTickets {
  cle: string;
  nbTickets: number;
  nbGagnes: number;
  nbPerdus: number;
  nbCashOut: number;
  nbRembourses: number;
  mises: number;
  gainNet: number;
  roi: number | null;
  tauxReussite: number | null;
}

/**
 * Ligne par sélection (famille, sport, version de skill, niveau de pari). `nbGagnees`/`nbPerdues` : sélections des
 * tickets réglés non freebet ; `tauxReussite` = nbGagnees / (nbGagnees + nbPerdues), les annulées sont exclues.
 * `simples` : bilan des seuls tickets simples (1 sélection) portant sur cette valeur : un combiné ne se répartit pas
 * entre ses sélections.
 */
export interface LigneStatsSelections {
  cle: string;
  nbGagnees: number;
  nbPerdues: number;
  nbAnnulees: number;
  tauxReussite: number | null;
  simples: LigneStatsTickets;
}

/** « Sélections fatales seules » : la seule PERDU d'un combiné PERDU. `taux` = nbFatales / nbEnCombine. */
export interface LigneFatales {
  cle: string;
  nbFatales: number;
  /** Sélections GAGNE ou PERDU de cette valeur dans les combinés réglés (non freebet). */
  nbEnCombine: number;
  taux: number | null;
}

export interface CourbeBankroll {
  /** Bankroll juste avant la première journée de la période. */
  depart: number;
  /** Une valeur par journée ayant un mouvement ou un ticket réglé : bankroll en fin de journée (freebets inclus). */
  points: { date: string; bankroll: number }[];
}

/** « Propositions Principal jouées en simple à 1 unité » (unité du mois de la proposition) contre le réel. */
export interface ComparaisonTheorique {
  nbPropositions: number;
  nbGagnees: number;
  nbPerdues: number;
  nbRemboursees: number;
  mises: number;
  gainTheorique: number;
  roiTheorique: number | null;
  /** Gain net des tickets réglés non freebet de la période (= `global.gainNet`). */
  gainReel: number;
  roiReel: number | null;
  /** gainReel − gainTheorique. */
  ecart: number;
}

export interface StatsReponse {
  du: string | null;
  au: string | null;
  /** Tous les tickets réglés non freebet de la période (`cle` = « Total »). */
  global: LigneStatsTickets;
  /** Tickets freebet réglés, à part (exclus de tout le reste). */
  freebets: { nbTickets: number; gainNet: number };
  courbe: CourbeBankroll;
  parCategorie: LigneStatsTickets[];
  parNombreSelections: LigneStatsTickets[];
  parOrigine: LigneStatsTickets[];
  parRessenti: LigneStatsTickets[];
  parFamille: LigneStatsSelections[];
  parSport: LigneStatsSelections[];
  parVersionSkill: LigneStatsSelections[];
  parNiveauPari: LigneStatsSelections[];
  fatales: {
    nbCombinesPerdus: number;
    parFamille: LigneFatales[];
    parMarche: LigneFatales[];
    parStatutProposition: LigneFatales[];
  };
  theorique: ComparaisonTheorique;
}

/* --- Mouvements --- */

export type TypeMouvement = 'DEPOT' | 'RETRAIT' | 'FREEBET_RECU' | 'AJUSTEMENT';

export interface Mouvement {
  id: number;
  date: string;
  type: TypeMouvement;
  montant: number;
  commentaire: string | null;
  depassementLimite: boolean;
  motifDepassement: string | null;
}

/** Montant > 0, sauf pour un AJUSTEMENT où il est signé et non nul. */
export interface MouvementRequete {
  date: string;
  type: TypeMouvement;
  montant: number;
  commentaire: string | null;
  depassementAccepte: boolean;
  motifDepassement: string | null;
}

/* --- Import --- */

export interface RapportImport {
  id: number;
  date: string;
  declencheur: string;
  succes: boolean;
  erreur: string | null;
  lues: number;
  creees: number;
  misesAJour: number;
  inchangees: number;
  ignorees: number;
  devenuesAbsentes: number;
  resultatsReportes: number;
  /** Lignes ignorées regroupées par raison (numéros de ligne du Sheets). */
  raisons?: { raison: string; nombre: number; lignes: number[] }[];
}

/** Corps d'erreur ProblemDetail (RFC 9457) de l'API. */
export interface ProblemDetail {
  type?: string;
  title?: string;
  detail?: string;
  depassements?: Depassement[];
}

/* --- Lecture d'une capture (SPEC §13) --- */

export type ChampLu = 'MATCH' | 'MARCHE' | 'CHOIX' | 'COTE' | 'COTE_TOTALE' | 'MISE' | 'GAINS_POSSIBLES';

export interface AvertissementCapture {
  type: 'ECART_COTE_TOTALE' | 'ECART_GAINS' | 'NB_SELECTIONS' | 'PLUSIEURS_TICKETS';
  lu: number | null;
  calcule: number | null;
}

/** Sélection telle que lue sur la capture ; un champ illisible vaut null et figure dans `aVerifier`. */
export interface SelectionLue {
  match: string | null;
  marche: string | null;
  choix: string | null;
  cote: number | null;
  remplacant: boolean;
  famille: string | null;
  aVerifier: ChampLu[];
  /** Proposition du journal reconnue ; null : sélection perso. */
  propositionId: number | null;
  /** Match reconnu au journal, même sans proposition liée. */
  matchJournal: Pick<PropositionsParMatch, 'date' | 'sport' | 'competition' | 'match'> | null;
}

export interface LectureCapture {
  type: 'SIMPLE' | 'COMBINE';
  nbAnnonce: number | null;
  coteTotale: number | null;
  mise: number | null;
  gainsPossibles: number | null;
  aVerifier: ChampLu[];
  avertissements: AvertissementCapture[];
  selections: SelectionLue[];
}

export function problemeDe(error: unknown): ProblemDetail | null {
  if (error instanceof HttpErrorResponse && error.error && typeof error.error === 'object') {
    return error.error as ProblemDetail;
  }
  return null;
}

@Injectable({ providedIn: 'root' })
export class Api {
  private readonly http = inject(HttpClient);

  parametres(): Observable<Parametres> {
    return this.http.get<Parametres>('api/parametres');
  }

  enregistrerParametres(requete: ParametresRequete): Observable<Parametres> {
    return this.http.put<Parametres>('api/parametres', requete);
  }

  /** Lit un ticket sur une capture, envoyée en corps brut. Rien n'est enregistré côté serveur. */
  lireCapture(image: Blob): Observable<LectureCapture> {
    return this.http.post<LectureCapture>('api/captures/lecture', image, { headers: { 'Content-Type': image.type } });
  }

  creerTicket(requete: CreationTicketRequete): Observable<TicketEnregistre> {
    return this.http.post<TicketEnregistre>('api/tickets', requete);
  }

  /** Dernier ticket non freebet posé dans cette catégorie (liste triée par date de pose décroissante), ou null. */
  dernierTicketDeCategorie(categorieId: number): Observable<Ticket | null> {
    return this.http
      .get<Page<Ticket>>('api/tickets', { params: { categorieId, freebet: false, taille: 1 } })
      .pipe(map((page) => page.contenu[0] ?? null));
  }

  /** Historique (plus récents d'abord). Les filtres absents ne sont pas envoyés. */
  tickets(filtre: FiltreTickets = {}): Observable<Page<Ticket>> {
    const params: Record<string, string | number | boolean> = {};
    for (const [cle, valeur] of Object.entries(filtre)) {
      if (valeur !== undefined && valeur !== null && valeur !== '') {
        params[cle] = valeur;
      }
    }
    return this.http.get<Page<Ticket>>('api/tickets', { params });
  }

  ticket(id: number): Observable<Ticket> {
    return this.http.get<Ticket>(`api/tickets/${id}`);
  }

  modifierTicket(id: number, requete: ModificationTicketRequete): Observable<TicketEnregistre> {
    return this.http.put<TicketEnregistre>(`api/tickets/${id}`, requete);
  }

  supprimerTicket(id: number): Observable<void> {
    return this.http.delete<void>(`api/tickets/${id}`);
  }

  stats(du?: string | null, au?: string | null): Observable<StatsReponse> {
    const params: Record<string, string> = {};
    if (du) {
      params['du'] = du;
    }
    if (au) {
      params['au'] = au;
    }
    return this.http.get<StatsReponse>('api/stats', { params });
  }

  /** Toutes les catégories, désactivées comprises (Paramètres). */
  categories(): Observable<Categorie[]> {
    return this.http.get<Categorie[]>('api/categories');
  }

  creerCategorie(libelle: string): Observable<Categorie> {
    return this.http.post<Categorie>('api/categories', { libelle });
  }

  modifierCategorie(id: number, libelle: string, active: boolean): Observable<Categorie> {
    return this.http.put<Categorie>(`api/categories/${id}`, { libelle, active });
  }

  /** Tous les identifiants, dans le nouvel ordre. */
  reordonnerCategories(ids: number[]): Observable<Categorie[]> {
    return this.http.put<Categorie[]>('api/categories/ordre', { ids });
  }

  /** Rapport du dernier import (réussi ou en échec) ; null (204) si aucun import n'a encore eu lieu. */
  dernierImport(): Observable<RapportImport | null> {
    return this.http.get<RapportImport | null>('api/import/dernier');
  }

  ticketsEnCours(): Observable<Page<Ticket>> {
    return this.http.get<Page<Ticket>>('api/tickets', { params: { statut: 'EN_COURS', taille: 100 } });
  }

  regler(ticketId: number, selectionId: number, resultat: ResultatSelection): Observable<Ticket> {
    return this.http.put<Ticket>(`api/tickets/${ticketId}/selections/${selectionId}/resultat`, { resultat });
  }

  cashOut(ticketId: number, montant: number): Observable<Ticket> {
    return this.http.post<Ticket>(`api/tickets/${ticketId}/cash-out`, { montant });
  }

  revenirAuStatutDerive(ticketId: number): Observable<Ticket> {
    return this.http.post<Ticket>(`api/tickets/${ticketId}/statut-derive`, null);
  }

  gainCredite(ticketId: number, gainCredite: number | null): Observable<Ticket> {
    return this.http.put<Ticket>(`api/tickets/${ticketId}/gain-credite`, { gainCredite });
  }

  mouvements(): Observable<Mouvement[]> {
    return this.http.get<Mouvement[]>('api/mouvements');
  }

  creerMouvement(requete: MouvementRequete): Observable<Mouvement> {
    return this.http.post<Mouvement>('api/mouvements', requete);
  }

  modifierMouvement(id: number, requete: MouvementRequete): Observable<Mouvement> {
    return this.http.put<Mouvement>(`api/mouvements/${id}`, requete);
  }

  supprimerMouvement(id: number): Observable<void> {
    return this.http.delete<void>(`api/mouvements/${id}`);
  }

  synchroniserJournal(): Observable<RapportImport> {
    return this.http.post<RapportImport>('api/import/journal', null);
  }
}
