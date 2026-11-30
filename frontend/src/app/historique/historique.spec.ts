import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, TestRequest, provideHttpClientTesting } from '@angular/common/http/testing';
import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';

import { Ticket } from '../core/api';
import { aujourdhuiParis } from '../core/format';
import { CATEGORIES, norm, selectionTicket, ticket } from '../testing/fixtures';
import { Historique } from './historique';
import { jourMoinsJours, premierDuMois, titreTicket } from './libelles';

@Component({ template: 'detail' })
class DetailBidon {}

describe('Historique', () => {
  let http: HttpTestingController;
  let harness: RouterTestingHarness;

  beforeEach(async () => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([
          { path: 'historique', component: Historique },
          { path: 'historique/:id', component: DetailBidon },
        ]),
        provideHttpClient(),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    harness = await RouterTestingHarness.create();
  });

  afterEach(() => http.verify());

  const racine = () => harness.routeNativeElement as HTMLElement;
  const q = <T extends HTMLElement>(sel: string) => racine().querySelector<T>(sel);
  const qa = <T extends HTMLElement>(sel: string) => [...racine().querySelectorAll<T>(sel)];
  const bouton = (texte: string) => qa<HTMLButtonElement>('button').find((b) => norm(b.textContent) === texte);

  async function taper(element: HTMLElement | undefined) {
    expect(element, 'élément à toucher introuvable').toBeTruthy();
    element!.click();
    await harness.fixture.whenStable();
    harness.detectChanges();
  }

  const page = (contenu: Ticket[], numero = 0, totalPages = 1, total = contenu.length) => ({
    contenu,
    page: numero,
    taille: 20,
    total,
    totalPages,
  });

  const gagne = (id: number, surcharge: Partial<Ticket> = {}) =>
    ticket(id, [selectionTicket(id * 10, { choix: 'PSG', resultat: 'GAGNE' })], {
      statut: 'GAGNE',
      gainNet: 8.5,
      mise: 10,
      coteFinale: 1.85,
      ...surcharge,
    });

  const listeTickets = (): TestRequest => http.expectOne((r) => r.method === 'GET' && r.url === 'api/tickets');

  async function ouvrir(premierePage = page([])) {
    await harness.navigateByUrl('/historique', Historique);
    TestBed.tick();
    http.expectOne('api/categories').flush([...CATEGORIES, { id: 3, libelle: 'Ancienne', ordre: 3, active: false }]);
    const requete = listeTickets();
    requete.flush(premierePage);
    await harness.fixture.whenStable();
    harness.detectChanges();
    return requete;
  }

  async function filtrer(selecteur: string, valeur: string) {
    const champ = q<HTMLInputElement | HTMLSelectElement>(selecteur)!;
    champ.value = valeur;
    champ.dispatchEvent(new Event('change', { bubbles: true }));
    harness.detectChanges();
  }

  async function apres(requete: TestRequest, contenu: Ticket[], numero = 0, totalPages = 1) {
    requete.flush(page(contenu, numero, totalPages));
    await harness.fixture.whenStable();
    harness.detectChanges();
  }

  it('charge la première page sans filtre, plus récents d’abord, 20 par page', async () => {
    const requete = await ouvrir(page([gagne(1)]));
    expect(requete.request.params.keys().sort()).toEqual(['page', 'taille']);
    expect(requete.request.params.get('page')).toBe('0');
    expect(requete.request.params.get('taille')).toBe('20');
  });

  it('affiche une carte par ticket avec date, type, catégorie, mise, cote, statut et gain net signé', async () => {
    await ouvrir(
      page([
        gagne(1),
        ticket(2, [selectionTicket(21, { choix: 'A' }), selectionTicket(22, { choix: 'B' })], {
          statut: 'PERDU',
          gainNet: -5,
          mise: 5,
          coteFinale: 3.1,
          categorie: CATEGORIES[1],
        }),
        ticket(3, [selectionTicket(31)], { statut: 'EN_COURS', freebet: true }),
      ]),
    );

    const cartes = qa('.ticket-carte');
    expect(cartes).toHaveLength(3);
    const premiere = norm(cartes[0].textContent);
    expect(premiere).toContain('PSG - OM · PSG');
    expect(premiere).toContain('10,00 €');
    expect(premiere).toContain('@ 1,85');
    expect(premiere).toContain('Confiance');
    expect(premiere).toContain('Gagné');
    expect(premiere).toContain('+8,50 €');
    expect(cartes[0].querySelector('.gain')!.classList).toContain('positif');
    expect(cartes[0].querySelector('a')!.getAttribute('href')).toBe('/historique/1');

    expect(norm(cartes[1].textContent)).toContain('Combiné (2) · PSG - OM');
    expect(norm(cartes[1].textContent)).toContain('Fun');
    expect(cartes[1].querySelector('.gain')!.classList).toContain('negatif');
    expect(norm(cartes[1].querySelector('.gain')!.textContent)).toMatch(/^[-−]5,00 €$/);

    expect(norm(cartes[2].textContent)).toContain('freebet');
    expect(cartes[2].querySelector('.gain')).toBeNull(); // pas de gain tant que le ticket est en cours
    expect(norm(q('h1')!.textContent)).toBe('Historique (3)');
  });

  describe('titre de ligne lisible', () => {
    it('simple : « Match · choix »', async () => {
      await ouvrir(
        page([
          ticket(1, [selectionTicket(10, { match: 'Lecce - Atalanta', choix: 'Nikola Krstovic' })], { statut: 'GAGNE', gainNet: 1 }),
        ]),
      );
      expect(norm(q('.ticket-carte .titre')!.textContent)).toBe('Lecce - Atalanta · Nikola Krstovic');
    });

    it('combiné : « Combiné (n) · deux premiers matchs +reste »', async () => {
      await ouvrir(
        page([
          ticket(
            1,
            [
              selectionTicket(10, { match: 'Cagliari - Milan AC' }),
              selectionTicket(11, { match: 'Espanyol - Getafe' }),
              selectionTicket(12, { match: 'Lecce - Atalanta' }),
              selectionTicket(13, { match: 'Brest - Lens' }),
            ],
            { statut: 'PERDU', gainNet: -5 },
          ),
        ]),
      );
      expect(norm(q('.ticket-carte .titre')!.textContent)).toBe('Combiné (4) · Cagliari - Milan AC, Espanyol - Getafe +2');
    });

    it('garde catégorie, heure, mise, cote et statut', async () => {
      await ouvrir(page([gagne(1)]));
      const carte = norm(q('.ticket-carte')!.textContent);
      expect(carte).toContain('Confiance');
      expect(carte).toContain('10,00 €');
      expect(carte).toContain('@ 1,85');
      expect(carte).toContain('Gagné');
      expect(carte).toMatch(/\d{2}:\d{2}/);
    });
  });

  describe('réglage rapide depuis la liste', () => {
    const simpleEnCours = (id = 1) => ticket(id, [selectionTicket(id * 10, { choix: 'PSG' })], { statut: 'EN_COURS', mise: 5, coteFinale: 2 });
    const combineEnCours = () =>
      ticket(2, [selectionTicket(20, { choix: 'A', match: 'A - B' }), selectionTicket(21, { choix: 'C', match: 'C - D' })], {
        statut: 'EN_COURS',
      });
    const boutonsRapides = (carte: Element) => [...carte.querySelectorAll<HTMLButtonElement>('.reglage-rapide .res')];

    it('un simple EN_COURS affiche G / P / A directement sur la ligne', async () => {
      await ouvrir(page([simpleEnCours()]));

      expect(boutonsRapides(q('.ticket-carte')!).map((b) => b.textContent)).toEqual(['G', 'P', 'A']);
      expect(bouton('Régler les sélections')).toBeUndefined();
    });

    it('ne propose rien sur un ticket déjà réglé', async () => {
      await ouvrir(page([gagne(1)]));

      expect(q('.reglage-rapide')).toBeNull();
      expect(bouton('Régler les sélections')).toBeUndefined();
    });

    it('règle le simple en un tap puis met la ligne à jour', async () => {
      await ouvrir(page([simpleEnCours()]));

      boutonsRapides(q('.ticket-carte')!)[0].click();
      const requete = http.expectOne({ method: 'PUT', url: 'api/tickets/1/selections/10/resultat' });
      expect(requete.request.body).toEqual({ resultat: 'GAGNE' });
      requete.flush(ticket(1, [selectionTicket(10, { choix: 'PSG', resultat: 'GAGNE' })], { statut: 'GAGNE', gainNet: 5, mise: 5, coteFinale: 2 }));
      await harness.fixture.whenStable();
      harness.detectChanges();

      const carte = norm(q('.ticket-carte')!.textContent);
      expect(carte).toContain('Gagné');
      expect(carte).toContain('+5,00 €');
      expect(q('.reglage-rapide')).toBeNull();
    });

    it('envoie P et A avec les autres boutons', async () => {
      await ouvrir(page([simpleEnCours()]));

      boutonsRapides(q('.ticket-carte')!)[1].click();
      http.expectOne({ method: 'PUT', url: 'api/tickets/1/selections/10/resultat' }).flush(simpleEnCours());
      await harness.fixture.whenStable();
      harness.detectChanges();
      boutonsRapides(q('.ticket-carte')!)[2].click();
      const requete = http.expectOne({ method: 'PUT', url: 'api/tickets/1/selections/10/resultat' });
      expect(requete.request.body).toEqual({ resultat: 'ANNULE' });
      requete.flush(simpleEnCours());
    });

    it('affiche l’erreur du serveur sur la ligne et garde les boutons', async () => {
      await ouvrir(page([simpleEnCours()]));

      boutonsRapides(q('.ticket-carte')!)[0].click();
      http.expectOne('api/tickets/1/selections/10/resultat').flush({ detail: 'Ticket introuvable' }, { status: 404, statusText: 'Not Found' });
      harness.detectChanges();

      expect(norm(q('.ticket-carte .bandeau.danger')!.textContent)).toBe('Ticket introuvable');
      expect(boutonsRapides(q('.ticket-carte')!)).toHaveLength(3);
      expect(boutonsRapides(q('.ticket-carte')!)[0].disabled).toBe(false);
    });

    it('un combiné EN_COURS se déplie avec ses sélections et leurs boutons G / P / A', async () => {
      await ouvrir(page([combineEnCours()]));
      expect(q('.reglage-rapide')).toBeNull();
      expect(qa('app-reglement-ticket')).toHaveLength(0);

      await taper(bouton('Régler les sélections'));
      expect(qa('app-reglement-ticket')).toHaveLength(1);
      expect(qa('app-reglement-ticket .selection')).toHaveLength(2);

      qa<HTMLButtonElement>('app-reglement-ticket .selection')[0].querySelectorAll<HTMLButtonElement>('.res')[1].click();
      const requete = http.expectOne({ method: 'PUT', url: 'api/tickets/2/selections/20/resultat' });
      expect(requete.request.body).toEqual({ resultat: 'PERDU' });
      requete.flush(
        ticket(2, [selectionTicket(20, { choix: 'A', match: 'A - B', resultat: 'PERDU' }), selectionTicket(21, { choix: 'C', match: 'C - D' })], {
          statut: 'PERDU',
          gainNet: -5,
        }),
      );
      await harness.fixture.whenStable();
      harness.detectChanges();

      expect(norm(q('.ticket-carte')!.textContent)).toContain('Perdu');
      expect(qa('app-reglement-ticket')).toHaveLength(1); // le panneau reste ouvert après le règlement
      await taper(bouton('Replier'));
      expect(qa('app-reglement-ticket')).toHaveLength(0);
    });
  });

  it('indique quand aucun ticket ne correspond', async () => {
    await ouvrir();
    expect(norm(q('.vide')!.textContent)).toBe('Aucun ticket pour ces filtres.');
    expect(bouton('Charger plus')).toBeUndefined();
  });

  it('propose les catégories, désactivées comprises', async () => {
    await ouvrir();
    const options = qa<HTMLOptionElement>('select[aria-label=Catégorie] option').map((o) => norm(o.textContent));
    expect(options).toEqual(['Toutes', 'Confiance', 'Fun', 'Ancienne (désactivée)']);
  });

  describe('filtres', () => {
    it('envoie le statut, la catégorie, l’origine et le sport, et repart de la page 0', async () => {
      await ouvrir();

      await filtrer('select[aria-label=Statut]', 'GAGNE');
      let requete = listeTickets();
      expect(requete.request.params.get('statut')).toBe('GAGNE');
      expect(requete.request.params.get('page')).toBe('0');
      await apres(requete, []);

      await filtrer('select[aria-label=Catégorie]', '2');
      requete = listeTickets();
      expect(requete.request.params.get('categorieId')).toBe('2');
      expect(requete.request.params.get('statut')).toBe('GAGNE'); // les filtres se cumulent
      await apres(requete, []);

      await filtrer('select[aria-label=Origine]', 'MIXTE');
      requete = listeTickets();
      expect(requete.request.params.get('origine')).toBe('MIXTE');
      await apres(requete, []);

      await filtrer('input[aria-label=Sport]', ' Tennis ');
      requete = listeTickets();
      expect(requete.request.params.get('sport')).toBe('Tennis');
      await apres(requete, []);

      expect(norm(q('summary .badge')!.textContent)).toBe('4');
    });

    it('filtre sur une période libre (du / au, journées de jeu)', async () => {
      await ouvrir();
      await filtrer('input[aria-label=Du]', '2026-11-01');
      let requete = listeTickets();
      expect(requete.request.params.get('du')).toBe('2026-11-01');
      expect(requete.request.params.has('au')).toBe(false);
      await apres(requete, []);

      await filtrer('input[aria-label=Au]', '2026-11-15');
      requete = listeTickets();
      expect(requete.request.params.get('du')).toBe('2026-11-01');
      expect(requete.request.params.get('au')).toBe('2026-11-15');
      await apres(requete, []);
    });

    it('propose les raccourcis 7 jours, Ce mois et Tout', async () => {
      await ouvrir();
      const auj = aujourdhuiParis();

      bouton('7 jours')!.click();
      let requete = listeTickets();
      expect(requete.request.params.get('du')).toBe(jourMoinsJours(auj, 6));
      expect(requete.request.params.has('au')).toBe(false);
      await apres(requete, []);
      expect(bouton('7 jours')!.classList).toContain('actif');

      bouton('Ce mois')!.click();
      requete = listeTickets();
      expect(requete.request.params.get('du')).toBe(premierDuMois(auj));
      await apres(requete, []);
      expect(bouton('Ce mois')!.classList).toContain('actif');

      bouton('Tout')!.click();
      requete = listeTickets();
      expect(requete.request.params.has('du')).toBe(false);
      await apres(requete, []);
      expect(bouton('Tout')!.classList).toContain('actif');
    });

    it('réinitialise tous les filtres', async () => {
      await ouvrir();
      await filtrer('select[aria-label=Statut]', 'PERDU');
      await apres(listeTickets(), []);

      bouton('Réinitialiser les filtres')!.click();
      const requete = listeTickets();
      expect(requete.request.params.keys().sort()).toEqual(['page', 'taille']);
      await apres(requete, []);
      expect(bouton('Réinitialiser les filtres')).toBeUndefined();
    });

    it('ignore la réponse d’une requête périmée', async () => {
      await ouvrir();
      await filtrer('select[aria-label=Statut]', 'GAGNE');
      const lente = listeTickets();
      await filtrer('select[aria-label=Statut]', 'PERDU');
      const rapide = listeTickets();

      await apres(rapide, [ticket(2, [selectionTicket(21)], { statut: 'PERDU', gainNet: -5 })]);
      await apres(lente, [gagne(1)]);

      expect(qa('.ticket-carte')).toHaveLength(1);
      expect(q('.ticket-carte a')!.getAttribute('href')).toBe('/historique/2');
    });
  });

  describe('pagination', () => {
    it('charge la page suivante à la demande et l’ajoute à la liste', async () => {
      await ouvrir(page([gagne(1), gagne(2)], 0, 2, 3));
      expect(norm(q('h1')!.textContent)).toBe('Historique (3)');

      bouton('Charger plus')!.click();
      const requete = listeTickets();
      expect(requete.request.params.get('page')).toBe('1');
      await apres(requete, [gagne(3)], 1, 2);

      expect(qa('.ticket-carte a').map((c) => c.getAttribute('href'))).toEqual(['/historique/1', '/historique/2', '/historique/3']);
      expect(bouton('Charger plus')).toBeUndefined(); // dernière page
    });

    it('conserve les filtres en chargeant la page suivante', async () => {
      await ouvrir();
      await filtrer('select[aria-label=Statut]', 'GAGNE');
      await apres(listeTickets(), [gagne(1)], 0, 2);

      bouton('Charger plus')!.click();
      const requete = listeTickets();
      expect(requete.request.params.get('statut')).toBe('GAGNE');
      expect(requete.request.params.get('page')).toBe('1');
      await apres(requete, [], 1, 2);
    });
  });

  it('affiche une erreur quand le chargement échoue', async () => {
    await harness.navigateByUrl('/historique', Historique);
    TestBed.tick();
    http.expectOne('api/categories').flush([]);
    listeTickets().flush({}, { status: 500, statusText: 'Server Error' });
    await harness.fixture.whenStable();
    harness.detectChanges();

    expect(norm(q('.bandeau.danger')!.textContent)).toContain("Impossible de charger l'historique.");
  });
});

describe('titreTicket', () => {
  const sel = (match: string, choix = 'X') => selectionTicket(1, { match, choix });

  it('simple : « Match · choix »', () => {
    expect(titreTicket(ticket(1, [sel('Lecce - Atalanta', 'Nikola Krstovic')]))).toBe('Lecce - Atalanta · Nikola Krstovic');
  });

  it('combiné de 2 : les deux matchs, sans « + »', () => {
    expect(titreTicket(ticket(1, [sel('A - B'), sel('C - D')]))).toBe('Combiné (2) · A - B, C - D');
  });

  it('combiné de 4 : deux matchs puis « +2 »', () => {
    expect(titreTicket(ticket(1, [sel('A - B'), sel('C - D'), sel('E - F'), sel('G - H')]))).toBe('Combiné (4) · A - B, C - D +2');
  });

  it('plusieurs sélections du même match : le match n’est listé qu’une fois', () => {
    expect(titreTicket(ticket(1, [sel('A - B'), sel('A - B'), sel('C - D')]))).toBe('Combiné (3) · A - B, C - D');
  });
});

