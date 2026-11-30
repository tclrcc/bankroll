import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, TestRequest, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { LigneStatsSelections, LigneStatsTickets, StatsReponse } from '../core/api';
import { norm } from '../testing/fixtures';
import { Stats } from './stats';

function ligne(cle: string, surcharge: Partial<LigneStatsTickets> = {}): LigneStatsTickets {
  return {
    cle,
    nbTickets: 4,
    nbGagnes: 2,
    nbPerdus: 1,
    nbCashOut: 1,
    nbRembourses: 0,
    mises: 40,
    gainNet: 8.5,
    roi: 0.2125,
    tauxReussite: 0.5,
    ...surcharge,
  };
}

function ligneSelection(cle: string, surcharge: Partial<LigneStatsSelections> = {}): LigneStatsSelections {
  return {
    cle,
    nbGagnees: 3,
    nbPerdues: 1,
    nbAnnulees: 1,
    tauxReussite: 0.75,
    simples: ligne(cle, { nbTickets: 2, gainNet: -5, roi: -0.25 }),
    ...surcharge,
  };
}

function reponse(surcharge: Partial<StatsReponse> = {}): StatsReponse {
  return {
    du: '2026-11-01',
    au: '2026-11-30',
    global: ligne('Total', { nbTickets: 10, mises: 100, gainNet: 12.5, roi: 0.125, tauxReussite: 0.4 }),
    freebets: { nbTickets: 2, gainNet: 7.5 },
    courbe: {
      depart: 200,
      points: [
        { date: '2026-11-02', bankroll: 190 },
        { date: '2026-11-05', bankroll: 212.5 },
      ],
    },
    parCategorie: [ligne('Confiance'), ligne('Fun', { gainNet: -12, roi: -0.3, tauxReussite: null })],
    parNombreSelections: [ligne('1'), ligne('5+')],
    parOrigine: [ligne('SKILL'), ligne('PERSO'), ligne('MIXTE')],
    parRessenti: [ligne('SUIVI_ANALYSE'), ligne('CONTRE_ANALYSE'), ligne('SANS_AVIS'), ligne('AUCUN')],
    parFamille: [ligneSelection('Buts du match'), ligneSelection('Mi-temps', { tauxReussite: null })],
    parSport: [ligneSelection('Football')],
    parVersionSkill: [ligneSelection('Skill v3'), ligneSelection('Perso')],
    parNiveauPari: [ligneSelection('✅')],
    fatales: {
      nbCombinesPerdus: 3,
      parFamille: [{ cle: 'Buteur', nbFatales: 2, nbEnCombine: 5, taux: 0.4 }],
      parMarche: [{ cle: 'Buteur du match', nbFatales: 2, nbEnCombine: 5, taux: 0.4 }],
      parStatutProposition: [{ cle: 'Grosse cote', nbFatales: 1, nbEnCombine: 0, taux: null }],
    },
    theorique: {
      nbPropositions: 8,
      nbGagnees: 5,
      nbPerdues: 2,
      nbRemboursees: 1,
      mises: 40,
      gainTheorique: 11.2,
      roiTheorique: 0.28,
      gainReel: 12.5,
      roiReel: 0.125,
      ecart: -3.5,
    },
    ...surcharge,
  };
}

describe('Stats', () => {
  let fixture: ComponentFixture<Stats>;
  let http: HttpTestingController;

  beforeEach(async () => {
    vi.useFakeTimers({ toFake: ['Date'] });
    vi.setSystemTime(new Date('2026-11-30T12:00:00Z'));
    await TestBed.configureTestingModule({
      imports: [Stats],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(Stats);
    fixture.detectChanges();
    TestBed.tick();
  });

  afterEach(() => {
    http.verify();
    vi.useRealTimers();
  });

  const racine = () => fixture.nativeElement as HTMLElement;

  function requeteStats(): TestRequest {
    return http.expectOne((r) => r.method === 'GET' && r.url === 'api/stats');
  }

  async function repondre(corps: StatsReponse, requete = requeteStats()) {
    requete.flush(corps);
    await fixture.whenStable();
    fixture.detectChanges();
  }

  const bouton = (libelle: string) =>
    [...racine().querySelectorAll<HTMLButtonElement>('button.puce')].find((b) => norm(b.textContent) === libelle)!;

  const tableau = (titre: string) =>
    [...racine().querySelectorAll('app-tableau-stats')].find((t) => norm(t.querySelector('h3')?.textContent) === titre)!;
  const lignes = (titre: string) =>
    [...tableau(titre).querySelectorAll('tbody tr')].map((tr) => [...tr.children].map((c) => norm(c.textContent)));

  it('charge d’abord « Ce mois » (du 1er à aujourd’hui, journées de jeu)', async () => {
    const requete = requeteStats();
    expect(requete.request.params.get('du')).toBe('2026-11-01');
    expect(requete.request.params.get('au')).toBe('2026-11-30');
    await repondre(reponse(), requete);
    expect(bouton('Ce mois').classList).toContain('actif');
  });

  it('envoie les bornes du raccourci choisi, et aucune pour « Tout »', async () => {
    await repondre(reponse());

    bouton('7 jours').click();
    let requete = requeteStats();
    expect(requete.request.params.get('du')).toBe('2026-11-24');
    expect(requete.request.params.get('au')).toBe('2026-11-30');
    await repondre(reponse(), requete);

    bouton('Mois dernier').click();
    requete = requeteStats();
    expect(requete.request.params.get('du')).toBe('2026-10-01');
    expect(requete.request.params.get('au')).toBe('2026-10-31');
    await repondre(reponse(), requete);

    bouton('Tout').click();
    requete = requeteStats();
    expect(requete.request.params.has('du')).toBe(false);
    expect(requete.request.params.has('au')).toBe(false);
    await repondre(reponse(), requete);
    expect(bouton('Tout').classList).toContain('actif');
  });

  it('recharge avec des dates libres, et ne demande rien si le début suit la fin', async () => {
    await repondre(reponse());
    const du = racine().querySelector<HTMLInputElement>('input[name=du]')!;
    const au = racine().querySelector<HTMLInputElement>('input[name=au]')!;

    du.value = '2026-10-10';
    du.dispatchEvent(new Event('change'));
    const requete = requeteStats();
    expect(requete.request.params.get('du')).toBe('2026-10-10');
    expect(requete.request.params.get('au')).toBe('2026-11-30');
    await repondre(reponse(), requete);
    for (const b of racine().querySelectorAll('button.puce')) {
      expect(b.classList).not.toContain('actif');
    }

    au.value = '2026-10-01';
    au.dispatchEvent(new Event('change'));
    fixture.detectChanges();
    expect(racine().querySelector('p.erreur')?.textContent).toContain('précéder');
    http.expectNone((r) => r.url === 'api/stats');
  });

  it('affiche la synthèse : bilan signé, ROI, réussite, freebets à part', async () => {
    await repondre(reponse());
    const synthese = racine().querySelector('.synthese')!;
    const texte = norm(synthese.textContent);
    expect(norm(synthese.querySelector('.valeur.grand')?.textContent)).toBe('+12,50 €');
    expect(synthese.querySelector('.valeur.grand')?.classList).toContain('positif');
    expect(texte).toContain('+12,5 %');
    expect(texte).toContain('40,0 %');
    expect(texte).toContain('100,00 €');
    expect(texte).toContain('Freebets à part : 2 tickets, +7,50 €');
  });

  it('dessine la courbe avec un résumé accessible', async () => {
    await repondre(reponse());
    const svg = racine().querySelector('svg')!;
    expect(svg.getAttribute('role')).toBe('img');
    expect(norm(svg.getAttribute('aria-label'))).toBe('Courbe de bankroll : de 200,00 € à 212,50 € sur 2 journées.');
    // départ + 2 points
    expect(svg.querySelector('polyline')!.getAttribute('points')!.split(' ')).toHaveLength(3);
    expect(norm(racine().querySelector('figcaption')?.textContent)).toContain('Départ 200,00 €');
    expect(norm(racine().querySelector('figcaption')?.textContent)).toContain('Min 190,00 € · Max 212,50 €');
  });

  it('affiche les tableaux par ticket avec montants signés, pourcentages et « — » pour une valeur absente', async () => {
    await repondre(reponse());

    const fun = lignes('Par catégorie')[1];
    expect(fun[0]).toBe('Fun');
    expect(fun[6]).toBe('40,00 €');
    expect(fun[7]).toMatch(/^[-−]12,00 €$/);
    expect(fun[8]).toMatch(/^[-−]30,0 %$/);
    expect(fun[9]).toBe('—');

    const confiance = lignes('Par catégorie')[0];
    expect(confiance.slice(1)).toEqual(['4', '2', '1', '1', '0', '40,00 €', '+8,50 €', '+21,3 %', '50,0 %']);
    const cellules = [...tableau('Par catégorie').querySelectorAll('tbody tr:first-child td')];
    expect(cellules[6].classList).toContain('positif'); // bilan
    expect(cellules[7].classList).toContain('positif'); // ROI
    const negatives = [...tableau('Par catégorie').querySelectorAll('tbody tr:nth-child(2) td')];
    expect(negatives[6].classList).toContain('negatif');

    expect(lignes('Par nombre de sélections').map((l) => l[0])).toEqual(['1', '5+']);
  });

  it('traduit les noms d’enum en libellés français', async () => {
    await repondre(reponse());
    expect(lignes('Par origine').map((l) => l[0])).toEqual(['Skill', 'Perso', 'Mixte']);
    expect(lignes('Par ressenti').map((l) => l[0])).toEqual([
      "Suivi l'analyse",
      "Contre l'analyse",
      'Sans avis',
      'Sans ressenti',
    ]);
  });

  it('affiche les tableaux par sélection avec les colonnes « simples »', async () => {
    await repondre(reponse());
    expect([...tableau('Par famille').querySelectorAll('thead th')].map((t) => norm(t.textContent))).toEqual([
      'Famille', 'G', 'P', 'A', 'Réussite', 'Simples', 'Bilan simples', 'ROI simples',
    ]);
    const butsDuMatch = lignes('Par famille')[0];
    expect(butsDuMatch[1]).toBe('3');
    expect(butsDuMatch[4]).toBe('75,0 %');
    expect(butsDuMatch[5]).toBe('2');
    expect(butsDuMatch[6]).toMatch(/^[-−]5,00 €$/);
    expect(butsDuMatch[7]).toMatch(/^[-−]25,0 %$/);
    expect(lignes('Par famille')[1][4]).toBe('—');
    expect(lignes('Par sport')[0][0]).toBe('Football');
    expect(lignes('Par version de skill').map((l) => l[0])).toEqual(['Skill v3', 'Perso']);
    expect(lignes('Par niveau de pari')[0][0]).toBe('✅');
  });

  it('affiche les sélections fatales par famille, marché et statut de proposition', async () => {
    await repondre(reponse());
    expect(norm(racine().textContent)).toContain('3 combinés perdus sur la période');
    expect(lignes('Fatales par famille')[0]).toEqual(['Buteur', '2', '5', '40,0 %']);
    expect(lignes('Fatales par marché')[0]).toEqual(['Buteur du match', '2', '5', '40,0 %']);
    expect(lignes('Fatales par statut de proposition')[0]).toEqual(['Grosse cote', '1', '0', '—']);
  });

  it('affiche la comparaison théorique contre le réel', async () => {
    await repondre(reponse());
    const valeurs = new Map(
      [...racine().querySelectorAll('.theorique dl > div')].map((d) => [
        norm(d.querySelector('dt')?.textContent),
        d.querySelector('dd')!,
      ]),
    );
    expect(norm(valeurs.get('Propositions Principal')?.textContent)).toBe('8 (5 G · 2 P · 1 R)');
    expect(norm(valeurs.get('Mises théoriques')?.textContent)).toBe('40,00 €');
    expect(norm(valeurs.get('Gain théorique')?.textContent)).toBe('+11,20 €');
    expect(norm(valeurs.get('ROI théorique')?.textContent)).toBe('+28,0 %');
    expect(norm(valeurs.get('Gain réel')?.textContent)).toBe('+12,50 €');
    const ecart = valeurs.get('Écart (réel − théorique)')!;
    expect(norm(ecart.textContent)).toMatch(/^[-−]3,50 €$/);
    expect(ecart.classList).toContain('negatif');
  });

  it('signale une période sans ticket réglé sans afficher les tableaux', async () => {
    await repondre(
      reponse({
        global: ligne('Total', { nbTickets: 0, nbGagnes: 0, nbPerdus: 0, nbCashOut: 0, mises: 0, gainNet: 0, roi: null, tauxReussite: null }),
        courbe: { depart: 200, points: [] },
      }),
    );
    expect(norm(racine().querySelector('.bandeau.info')?.textContent)).toBe('Aucun ticket réglé sur cette période.');
    expect(racine().querySelectorAll('app-tableau-stats')).toHaveLength(0);
    expect(norm(racine().querySelector('.synthese')?.textContent)).toContain('—');
    expect(norm(racine().querySelector('figcaption')?.textContent)).toContain('Aucun mouvement');
    expect(racine().querySelector('.theorique')).not.toBeNull();
  });

  it('renvoie vers les paramètres sur un 409 « non configurés »', async () => {
    requeteStats().flush({ type: 'parametres-non-configures', detail: 'x' }, { status: 409, statusText: 'Conflict' });
    await fixture.whenStable();
    fixture.detectChanges();
    const bandeau = racine().querySelector('.bandeau.danger')!;
    expect(norm(bandeau.textContent)).toContain('Paramètres non configurés');
    expect(bandeau.querySelector('a')?.getAttribute('href')).toBe('/parametres');
  });

  it('propose de réessayer après une erreur serveur', async () => {
    requeteStats().flush(null, { status: 500, statusText: 'Server Error' });
    await fixture.whenStable();
    fixture.detectChanges();
    expect(norm(racine().querySelector('.bandeau.danger')?.textContent)).toContain('Impossible de charger les statistiques');
    racine().querySelector<HTMLButtonElement>('.bandeau .lien')!.click();
    await repondre(reponse());
    expect(racine().querySelector('.bandeau.danger')).toBeNull();
  });
});
