import {
  Categorie,
  Proposition,
  PropositionsParMatch,
  RapportImport,
  ResumeConfigure,
  SelectionTicket,
  Ticket,
} from '../core/api';

/** Espaces insécables des formats français → espaces ordinaires, pour comparer des libellés. */
export function norm(texte: string | null | undefined): string {
  return (texte ?? '').replace(/[  ]/g, ' ').replace(/\s+/g, ' ').trim();
}

export function proposition(id: number, surcharge: Partial<Proposition> = {}): Proposition {
  return {
    id,
    marche: 'Plus de 2,5 buts',
    choix: `Choix ${id}`,
    cote: 1.5,
    resultat: 'EN_ATTENTE',
    statutProposition: 'Principal',
    niveauPari: '✅',
    versionSkill: 'Skill v3',
    famille: 'Buts du match',
    commentaire: null,
    surface: null,
    niveauCompetition: null,
    nbTicketsJoues: 0,
    ...surcharge,
  };
}

export function groupe(match: string, propositions: Proposition[], surcharge: Partial<PropositionsParMatch> = {}): PropositionsParMatch {
  return { date: '2026-11-27', sport: 'Football', competition: 'Ligue 1', match, propositions, ...surcharge };
}

/** Trois propositions sur deux matchs, plus une retirée et un match de tennis. */
export function propositionsDuJour(): PropositionsParMatch[] {
  return [
    groupe('PSG - OM', [
      proposition(1, { choix: 'PSG', marche: 'Résultat', cote: 1.54 }),
      proposition(2, { choix: 'Plus de 2,5 buts', marche: 'Buts du match', cote: 1.5 }),
      proposition(9, { choix: 'Score 2-1', marche: 'Score exact', cote: 9.5, statutProposition: 'Retiré' }),
    ]),
    groupe('Lyon - Nice', [proposition(3, { choix: 'Les deux marquent', marche: 'Buts', cote: 2 })]),
    groupe('Gojo - Humbert', [proposition(4, { choix: 'Gojo', marche: 'Vainqueur', cote: 1.54 })], {
      sport: 'Tennis',
      competition: 'ATP Stockholm',
    }),
  ];
}

export const CATEGORIES: Categorie[] = [
  { id: 1, libelle: 'Confiance', ordre: 1, active: true },
  { id: 2, libelle: 'Fun', ordre: 2, active: true },
];

export function resume(surcharge: Partial<ResumeConfigure> = {}): ResumeConfigure {
  const bilan = (gainNet: number, nb: number) => ({ du: '2026-11-01', au: '2026-11-30', gainNet, nbTicketsRegles: nb });
  return {
    configure: true,
    journeeCourante: '2026-11-27',
    bankrollCourante: 263,
    disponible: 253,
    misesEngagees: 10,
    soldeFreebet: 15,
    uniteDuMois: 5,
    bilanJour: bilan(8.5, 1),
    bilanSemaine: bilan(-12, 3),
    bilanMois: bilan(0, 0),
    aRegler: 2,
    depassementsDuMois: 0,
    alertes: [],
    resteSoiree: null,
    ...surcharge,
  };
}

export function rapportImport(surcharge: Partial<RapportImport> = {}): RapportImport {
  return {
    id: 1,
    date: new Date().toISOString(),
    declencheur: 'PLANIFIE',
    succes: true,
    erreur: null,
    lues: 10,
    creees: 1,
    misesAJour: 2,
    inchangees: 7,
    ignorees: 0,
    devenuesAbsentes: 0,
    resultatsReportes: 0,
    ...surcharge,
  };
}

export function selectionTicket(id: number, surcharge: Partial<SelectionTicket> = {}): SelectionTicket {
  return {
    id,
    ordre: id,
    sport: 'Football',
    competition: 'Ligue 1',
    match: 'PSG - OM',
    dateMatch: null,
    marche: 'Résultat',
    choix: `Choix ${id}`,
    cote: 1.5,
    coteProposee: null,
    remplacant: false,
    famille: null,
    resultat: 'EN_ATTENTE',
    resultatImporte: false,
    propositionId: null,
    statutProposition: null,
    niveauPari: null,
    versionSkill: null,
    fataleSeule: false,
    ...surcharge,
  };
}

export function ticket(id: number, selections: SelectionTicket[], surcharge: Partial<Ticket> = {}): Ticket {
  return {
    id,
    datePose: '2026-11-27T18:30:00+01:00',
    journeeJeu: '2026-11-27',
    categorie: CATEGORIES[0],
    mise: 5,
    freebet: false,
    coteFinale: 4.62,
    boost: false,
    statut: 'EN_COURS',
    montantCashOut: null,
    gainCredite: null,
    gainNet: null,
    depassementLimite: false,
    motifDepassement: null,
    note: null,
    ressenti: null,
    origine: 'SKILL',
    nbSelections: selections.length,
    coteEstimee: null,
    selections,
    ...surcharge,
  };
}
