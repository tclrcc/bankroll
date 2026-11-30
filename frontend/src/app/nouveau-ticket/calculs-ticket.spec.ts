import { propositionsDuJour, proposition, groupe, rapportImport, selectionTicket } from '../testing/fixtures';
import {
  SelectionChoisie,
  avecRemplacant,
  cleMatch,
  coteProduit,
  construireCreation,
  construireModification,
  depuisSelectionTicket,
  estRetiree,
  familleAvecRemplacant,
  filtrerGroupes,
  libelleJour,
  libelleSynchro,
  matchTermine,
  matchsConnus,
  miseUneUnite,
  nombreCochees,
  nombreRetirees,
  raccourcisMise,
  sansRemplacant,
  separerTermines,
  sportsDisponibles,
} from './calculs-ticket';

function choisie(surcharge: Partial<SelectionChoisie>): SelectionChoisie {
  return {
    cle: 'p-1',
    propositionId: 1,
    sport: 'Football',
    competition: 'Ligue 1',
    match: 'PSG - OM',
    marche: 'Résultat',
    choix: 'PSG',
    cote: 1.54,
    coteProposee: 1.54,
    famille: 'Résultat',
    remplacant: false,
    statutProposition: 'Principal',
    niveauPari: '✅',
    ...surcharge,
  };
}

describe('calculs du formulaire Nouveau ticket', () => {
  describe('propositions retirées', () => {
    it('reconnaît « Retiré » sans tenir compte de la casse ni des accents', () => {
      expect(estRetiree('Retiré')).toBe(true);
      expect(estRetiree(' retire ')).toBe(true);
      expect(estRetiree('RETIRÉ')).toBe(true);
      expect(estRetiree('Principal')).toBe(false);
      expect(estRetiree(null)).toBe(false);
    });

    it('masque les retirées par défaut et les montre à la demande', () => {
      const groupes = propositionsDuJour();
      const cache = filtrerGroupes(groupes, { sport: null, afficherRetirees: false, cochees: new Set() });
      expect(cache.flatMap((g) => g.propositions.map((p) => p.id))).toEqual([1, 2, 3, 4]);

      const montre = filtrerGroupes(groupes, { sport: null, afficherRetirees: true, cochees: new Set() });
      expect(montre.flatMap((g) => g.propositions.map((p) => p.id))).toEqual([1, 2, 9, 3, 4]);
      expect(nombreRetirees(groupes)).toBe(1);
    });

    it('garde visible une retirée déjà cochée', () => {
      const visibles = filtrerGroupes(propositionsDuJour(), { sport: null, afficherRetirees: false, cochees: new Set([9]) });
      expect(visibles[0].propositions.map((p) => p.id)).toContain(9);
    });

    it('fait disparaître un match dont toutes les propositions sont retirées', () => {
      const groupes = [groupe('A - B', [proposition(1, { statutProposition: 'Retiré' })])];
      expect(filtrerGroupes(groupes, { sport: null, afficherRetirees: false, cochees: new Set() })).toEqual([]);
    });
  });

  it('filtre par sport sans tenir compte de la casse', () => {
    const tennis = filtrerGroupes(propositionsDuJour(), { sport: 'tennis', afficherRetirees: false, cochees: new Set() });
    expect(tennis.map((g) => g.match)).toEqual(['Gojo - Humbert']);
    expect(sportsDisponibles(propositionsDuJour())).toEqual(['Football', 'Tennis']);
  });

  it('liste les matchs du jour sans doublon pour l’autocomplétion', () => {
    const groupes = [...propositionsDuJour(), groupe('psg - om', [proposition(20)])];
    expect(matchsConnus(groupes).map((g) => g.match)).toEqual(['PSG - OM', 'Lyon - Nice', 'Gojo - Humbert']);
  });

  describe('cote pré-remplie', () => {
    it('est le produit des cotes des sélections choisies (SPEC §5.4)', () => {
      const selections = [choisie({ cote: 1.54 }), choisie({ cle: 'p-2', cote: 1.5 }), choisie({ cle: 'p-3', cote: 2 })];
      expect(coteProduit(selections)).toBe(4.62);
    });

    it('est nulle sans sélection', () => {
      expect(coteProduit([])).toBeNull();
    });
  });

  describe('raccourcis de mise', () => {
    it('donne 0,25 u, 0,5 u, 1 u, 2 u, 5 € et 10 €', () => {
      expect(raccourcisMise(5)).toEqual([
        { libelle: '0,25 u', montant: 1.25 },
        { libelle: '0,5 u', montant: 2.5 },
        { libelle: '1 u', montant: 5 },
        { libelle: '2 u', montant: 10 },
        { libelle: '5 €', montant: 5 },
        { libelle: '10 €', montant: 10 },
      ]);
    });

    it('suit l’unité du mois (arrondie à 0,50 €) et arrondit au centime HALF_UP', () => {
      // 5,50 € : 0,25 u = 1,375 → 1,38 ; 0,5 u = 2,75
      expect(raccourcisMise(5.5).map((r) => r.montant)).toEqual([1.38, 2.75, 5.5, 11, 5, 10]);
      // 0,50 € : 0,25 u = 0,125 → 0,13
      expect(raccourcisMise(0.5).map((r) => r.montant)).toEqual([0.13, 0.25, 0.5, 1, 5, 10]);
      // 7,50 € : 0,25 u = 1,875 → 1,88
      expect(raccourcisMise(7.5)[0].montant).toBe(1.88);
    });

    it('la mise par défaut est 1 unité', () => {
      expect(miseUneUnite(5.5)).toBe(5.5);
      expect(raccourcisMise(5.5)[2].montant).toBe(miseUneUnite(5.5));
    });
  });

  describe('variante « + remplaçant »', () => {
    it('ajoute « (ou son remplaçant) » une seule fois et le retire', () => {
      expect(avecRemplacant('Nikola Krstovic')).toBe('Nikola Krstovic (ou son remplaçant)');
      expect(avecRemplacant('Nikola Krstovic (ou son remplaçant)')).toBe('Nikola Krstovic (ou son remplaçant)');
      expect(sansRemplacant('Nikola Krstovic (ou son remplaçant)')).toBe('Nikola Krstovic');
      expect(sansRemplacant('Nikola Krstovic')).toBe('Nikola Krstovic');
    });

    it('ne concerne que les familles Buteur et Décisif', () => {
      expect(familleAvecRemplacant('Buteur')).toBe(true);
      expect(familleAvecRemplacant('Décisif')).toBe(true);
      expect(familleAvecRemplacant(' decisif ')).toBe(true);
      expect(familleAvecRemplacant('Résultat')).toBe(false);
      expect(familleAvecRemplacant(null)).toBe(false);
    });
  });

  describe('matchs terminés et cochés', () => {
    const termine = groupe('Lecce - Atalanta', [
      proposition(1, { resultat: 'GAGNE' }),
      proposition(2, { resultat: 'PERDU' }),
      proposition(3, { resultat: 'REMBOURSE' }),
    ]);
    const enCours = groupe('Milan - Inter', [proposition(4, { resultat: 'GAGNE' }), proposition(5, { resultat: 'EN_ATTENTE' })]);

    it('un match est terminé quand toutes ses propositions ont un résultat G / P / R', () => {
      expect(matchTermine(termine)).toBe(true);
      expect(matchTermine(enCours)).toBe(false);
      expect(matchTermine(groupe('Vide', []))).toBe(false);
    });

    it('sépare les matchs à jouer des matchs terminés en gardant l’ordre', () => {
      const a = groupe('A - B', [proposition(6)]);
      const { aJouer, termines } = separerTermines([termine, a, enCours]);
      expect(aJouer.map((g) => g.match)).toEqual(['A - B', 'Milan - Inter']);
      expect(termines.map((g) => g.match)).toEqual(['Lecce - Atalanta']);
    });

    it('compte les propositions cochées d’un match', () => {
      expect(nombreCochees(termine, new Set([1, 3, 99]))).toBe(2);
      expect(nombreCochees(enCours, new Set())).toBe(0);
    });

    it('identifie un match par date, sport, compétition et nom', () => {
      expect(cleMatch(termine)).not.toBe(cleMatch({ ...termine, date: '2026-11-28' }));
      expect(cleMatch(termine)).toBe(cleMatch({ ...termine }));
    });
  });

  describe('libellés', () => {
    it('situe un match par rapport à la journée de jeu courante', () => {
      expect(libelleJour('2026-11-27', '2026-11-27')).toBe('');
      expect(libelleJour('2026-11-26', '2026-11-27')).toBe('Hier');
      expect(libelleJour('2026-11-28', '2026-11-27')).toBe('Demain');
      expect(libelleJour('2026-11-28', null)).toBe('');
    });

    it('dit depuis combien de temps le journal est synchronisé', () => {
      const maintenant = Date.parse('2026-11-27T20:00:00Z');
      const il = (minutes: number) => new Date(maintenant - minutes * 60_000).toISOString();
      expect(libelleSynchro(null, maintenant)).toBe('Journal jamais synchronisé');
      expect(libelleSynchro(rapportImport({ date: il(0) }), maintenant)).toBe("Journal synchronisé à l'instant");
      expect(libelleSynchro(rapportImport({ date: il(4) }), maintenant)).toBe('Journal synchronisé il y a 4 min');
      expect(libelleSynchro(rapportImport({ date: il(125) }), maintenant)).toBe('Journal synchronisé il y a 2 h');
      expect(libelleSynchro(rapportImport({ date: il(3000) }), maintenant)).toBe('Journal synchronisé il y a 2 j');
      expect(libelleSynchro(rapportImport({ date: il(10), succes: false }), maintenant)).toBe(
        'Dernière synchronisation en échec il y a 10 min',
      );
    });
  });

  describe('corps de la création', () => {
    const valeurs = {
      categorieId: 2,
      mise: 5,
      freebet: false,
      coteFinale: 4.62,
      boost: false,
      ressenti: null,
      note: '  ',
      depassementAccepte: false,
      motifDepassement: 'ignoré',
    };

    it('envoie l’id, la cote prise et le drapeau remplaçant pour une proposition, les champs complets pour une perso', () => {
      const requete = construireCreation(valeurs, [
        choisie({}),
        choisie({ cle: 'perso-1', propositionId: null, match: 'Brest - Lens', marche: 'Résultat', choix: 'Nul', cote: 3.2, sport: null, competition: null, famille: 'Décisif', remplacant: true }),
      ]);
      expect(requete.selections).toEqual([
        { propositionId: 1, cote: 1.54, remplacant: false },
        { sport: null, competition: null, match: 'Brest - Lens', marche: 'Résultat', choix: 'Nul', cote: 3.2, famille: 'Décisif', remplacant: true },
      ]);
    });

    it('n’envoie un motif que si le dépassement est accepté, et une note vide devient null', () => {
      expect(construireCreation(valeurs, [choisie({})])).toMatchObject({ note: null, motifDepassement: null });
      expect(
        construireCreation({ ...valeurs, depassementAccepte: true, motifDepassement: ' Match clé ' }, [choisie({})]),
      ).toMatchObject({ depassementAccepte: true, motifDepassement: 'Match clé' });
    });
  });

  describe('corps de la modification', () => {
    const valeurs = {
      datePose: '2026-11-27T17:30:00.000Z',
      categorieId: 2,
      mise: 8,
      freebet: false,
      coteFinale: 3.1,
      boost: true,
      ressenti: 'SANS_AVIS' as const,
      note: ' ',
      depassementAccepte: false,
      motifDepassement: 'ignoré',
    };

    it('envoie la liste complète : id pour l’existante, propositionId pour la nouvelle liée, champs pour la perso', () => {
      const requete = construireModification(valeurs, [
        choisie({ cle: 'p-1', id: 40, propositionId: 1, choix: 'PSG corrigé', cote: 1.6 }),
        choisie({ cle: 's-41', id: 41, propositionId: null, match: 'Brest - Lens', marche: 'Résultat', choix: 'Nul', cote: 3.2 }),
        choisie({ cle: 'p-9', propositionId: 9 }),
        choisie({ cle: 'perso-1', propositionId: null, match: 'Nice - Metz', marche: 'Buts', choix: 'Plus de 1,5', cote: 1.3, sport: 'Football', competition: null }),
      ]);
      expect(requete).toEqual({
        datePose: '2026-11-27T17:30:00.000Z',
        categorieId: 2,
        mise: 8,
        freebet: false,
        coteFinale: 3.1,
        boost: true,
        ressenti: 'SANS_AVIS',
        note: null,
        depassementAccepte: false,
        motifDepassement: null,
        selections: [
          { id: 40, match: 'PSG - OM', marche: 'Résultat', choix: 'PSG corrigé', cote: 1.6, remplacant: false },
          { id: 41, match: 'Brest - Lens', marche: 'Résultat', choix: 'Nul', cote: 3.2, remplacant: false },
          { propositionId: 9, cote: 1.54, remplacant: false },
          { sport: 'Football', competition: null, match: 'Nice - Metz', marche: 'Buts', choix: 'Plus de 1,5', cote: 1.3, famille: 'Résultat', remplacant: false },
        ],
      });
    });

    it('n’envoie le motif que si le dépassement est accepté', () => {
      expect(
        construireModification({ ...valeurs, depassementAccepte: true, motifDepassement: ' Gros match ' }, [choisie({ id: 40 })]),
      ).toMatchObject({ depassementAccepte: true, motifDepassement: 'Gros match' });
    });
  });

  describe('sélections existantes d’un ticket', () => {
    it('reprend la cote prise, la cote du journal, la famille et le drapeau remplaçant', () => {
      expect(
        depuisSelectionTicket(
          selectionTicket(40, { propositionId: 7, cote: 1.72, coteProposee: 1.83, famille: 'Buteur', remplacant: true }),
        ),
      ).toMatchObject({ cote: 1.72, coteProposee: 1.83, famille: 'Buteur', remplacant: true });
    });

    it('une sélection liée reprend la clé de sa proposition, une perso une clé propre', () => {
      expect(depuisSelectionTicket(selectionTicket(40, { propositionId: 7, choix: 'PSG' }))).toMatchObject({
        cle: 'p-7',
        id: 40,
        propositionId: 7,
        choix: 'PSG',
      });
      expect(depuisSelectionTicket(selectionTicket(41))).toMatchObject({ cle: 's-41', id: 41, propositionId: null });
    });
  });
});
