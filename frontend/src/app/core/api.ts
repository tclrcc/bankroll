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
  cote: number;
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
  cote?: number;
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
}

/** Corps d'erreur ProblemDetail (RFC 9457) de l'API. */
export interface ProblemDetail {
  type?: string;
  title?: string;
  detail?: string;
  depassements?: Depassement[];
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

  creerTicket(requete: CreationTicketRequete): Observable<TicketEnregistre> {
    return this.http.post<TicketEnregistre>('api/tickets', requete);
  }

  /** Dernier ticket posé dans cette catégorie (liste triée par date de pose décroissante), ou null. */
  dernierTicketDeCategorie(categorieId: number): Observable<Ticket | null> {
    return this.http
      .get<Page<Ticket>>('api/tickets', { params: { categorieId, taille: 1 } })
      .pipe(map((page) => page.contenu[0] ?? null));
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
