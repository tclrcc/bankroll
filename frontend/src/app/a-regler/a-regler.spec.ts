import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { Ticket } from '../core/api';
import { norm, selectionTicket, ticket } from '../testing/fixtures';
import { ARegler } from './a-regler';

describe('À régler', () => {
  let fixture: ComponentFixture<ARegler>;
  let http: HttpTestingController;

  const combine = () =>
    ticket(10, [
      selectionTicket(100, { choix: 'PSG', cote: 1.54 }),
      selectionTicket(101, { choix: 'Plus de 2,5 buts', cote: 1.5 }),
      selectionTicket(102, { choix: 'Les deux marquent', cote: 2 }),
    ]);

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [ARegler],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(ARegler);
    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  const racine = () => fixture.nativeElement as HTMLElement;
  const boutons = (selection: number) => [...racine().querySelectorAll('.selection')[selection].querySelectorAll<HTMLButtonElement>('.res')];
  const bouton = (texte: string) => [...racine().querySelectorAll<HTMLButtonElement>('button')].find((b) => norm(b.textContent) === texte);

  async function charger(tickets: Ticket[]) {
    const requete = http.expectOne((r) => r.url === 'api/tickets');
    expect(requete.request.params.get('statut')).toBe('EN_COURS');
    requete.flush({ contenu: tickets, page: 0, taille: 100, total: tickets.length, totalPages: 1 });
    await fixture.whenStable();
    fixture.detectChanges();
  }

  async function modifier(maj: Ticket) {
    await fixture.whenStable();
    fixture.detectChanges();
    return maj;
  }

  it('liste les tickets en cours avec leurs sélections et un bouton G / P / A par sélection', async () => {
    await charger([combine()]);

    expect(norm(racine().querySelector('h1')?.textContent)).toBe('À régler (1)');
    expect(norm(racine().querySelector('.ticket-tete')?.textContent)).toContain('Combiné ×3');
    expect(norm(racine().querySelector('.ticket-tete')?.textContent)).toContain('5,00 €');
    expect(norm(racine().querySelector('.ticket-tete')?.textContent)).toContain('4,62');
    expect(racine().querySelectorAll('.selection')).toHaveLength(3);
    expect(boutons(0).map((b) => b.textContent)).toEqual(['G', 'P', 'A']);
  });

  it('règle une sélection en un tap (G) et met le ticket à jour', async () => {
    await charger([combine()]);

    boutons(0)[0].click();
    const requete = http.expectOne({ method: 'PUT', url: 'api/tickets/10/selections/100/resultat' });
    expect(requete.request.body).toEqual({ resultat: 'GAGNE' });
    const base = combine();
    base.selections[0].resultat = 'GAGNE';
    requete.flush(base);
    await modifier(base);

    expect(boutons(0)[0].classList).toContain('actif');
    expect(boutons(0)[0].getAttribute('aria-pressed')).toBe('true');
  });

  it('envoie P et A sur les autres boutons, et remet « en attente » sur un second tap', async () => {
    const base = combine();
    base.selections[1].resultat = 'PERDU';
    await charger([base]);

    boutons(2)[2].click();
    http.expectOne('api/tickets/10/selections/102/resultat').flush(base);
    await fixture.whenStable();
    fixture.detectChanges();
    boutons(1)[1].click(); // P déjà posé → retour à EN_ATTENTE
    const requete = http.expectOne('api/tickets/10/selections/101/resultat');
    expect(requete.request.body).toEqual({ resultat: 'EN_ATTENTE' });
    requete.flush(combine());
  });

  it('garde le ticket réglé affiché, avec son gain net en vert, et propose le gain crédité', async () => {
    await charger([combine()]);

    boutons(0)[0].click();
    const gagne = ticket(10, combine().selections.map((s) => ({ ...s, resultat: 'GAGNE' as const })), {
      statut: 'GAGNE',
      gainNet: 18.1,
    });
    http.expectOne('api/tickets/10/selections/100/resultat').flush(gagne);
    await fixture.whenStable();
    fixture.detectChanges();

    expect(norm(racine().querySelector('.statut')?.textContent)).toBe('Gagné · +18,10 €');
    expect(racine().querySelector('.statut strong')?.classList).toContain('positif');
    expect(racine().querySelectorAll('.ticket')).toHaveLength(1);
    expect(norm(racine().querySelector('h1')?.textContent)).toBe('À régler (0)');

    // Le gain crédité est replié derrière « Corriger le gain » tant qu'aucun montant n'est enregistré.
    expect(racine().querySelector('#gain-10')).toBeNull();
    bouton('Corriger le gain')!.click();
    fixture.detectChanges();
    const saisie = racine().querySelector<HTMLInputElement>('#gain-10')!;
    saisie.value = '27,50';
    bouton('OK')!.click();
    const requete = http.expectOne({ method: 'PUT', url: 'api/tickets/10/gain-credite' });
    expect(requete.request.body).toEqual({ gainCredite: 27.5 });
    requete.flush({ ...gagne, gainCredite: 27.5, gainNet: 22.5 });
    await fixture.whenStable();
    fixture.detectChanges();
    expect(norm(racine().querySelector('.statut')?.textContent)).toBe('Gagné · +22,50 €');
  });

  it('affiche la cote estimée comme « estimée » quand une sélection est annulée (SPEC §5.3)', async () => {
    const annule = combine();
    annule.selections[2].resultat = 'ANNULE';
    annule.selections[0].resultat = 'GAGNE';
    annule.selections[1].resultat = 'GAGNE';
    await charger([{ ...annule, statut: 'GAGNE', gainNet: 8.5, coteEstimee: 2.31 }]);

    const bandeau = racine().querySelector('.bandeau.avertissement')!;
    expect(norm(bandeau.textContent)).toContain('Cote estimée : 2,31');
    expect(norm(bandeau.textContent)).toContain('(estimée');
    expect(norm(bandeau.textContent)).toContain('corrigez le gain si le montant versé diffère');
  });

  describe('gain crédité : « Montant versé par Betclic (si différent) »', () => {
    const gagne = (surcharge: Partial<Ticket> = {}) =>
      ticket(10, combine().selections.map((s) => ({ ...s, resultat: 'GAGNE' as const })), {
        statut: 'GAGNE',
        gainNet: 18.1,
        ...surcharge,
      });

    it('est replié par défaut derrière le lien « Corriger le gain »', async () => {
      await charger([gagne()]);

      expect(bouton('Corriger le gain')).toBeTruthy();
      expect(racine().querySelector('input[inputmode=decimal]')).toBeNull();
      expect(norm(racine().textContent)).not.toContain('Montant versé par Betclic');
    });

    it('se déplie avec le libellé renommé et une aide d’une ligne', async () => {
      await charger([gagne()]);
      bouton('Corriger le gain')!.click();
      fixture.detectChanges();

      expect(norm(racine().querySelector('label[for=gain-10]')?.textContent)).toBe('Montant versé par Betclic (si différent)');
      expect(norm(racine().querySelector('.ligne-saisie .aide')?.textContent)).toBe(
        'Seulement si Betclic a versé un autre montant que le calcul (boost, sélection annulée). Montant total versé, mise comprise.',
      );
      expect(norm(racine().textContent)).not.toContain('Gain crédité (€)');
      expect(bouton('Corriger le gain')).toBeUndefined();
    });

    it('s’affiche d’emblée quand un montant versé est déjà enregistré', async () => {
      await charger([gagne({ gainCredite: 27.5, gainNet: 22.5 })]);

      const saisie = racine().querySelector<HTMLInputElement>('#gain-10')!;
      expect(saisie.value).toBe('27,5');
      expect(bouton('Corriger le gain')).toBeUndefined();
    });

    it('n’existe pas pour un ticket encore en cours', async () => {
      await charger([combine()]);

      expect(bouton('Corriger le gain')).toBeUndefined();
    });
  });

  it('pose un cash out : saisie du montant, puis annulation possible', async () => {
    await charger([combine()]);

    bouton('Cash out')!.click();
    fixture.detectChanges();
    const saisie = racine().querySelector<HTMLInputElement>('#co-10')!;
    saisie.value = '12,40';
    bouton('OK')!.click();
    const requete = http.expectOne({ method: 'POST', url: 'api/tickets/10/cash-out' });
    expect(requete.request.body).toEqual({ montant: 12.4 });
    const cashOut = { ...combine(), statut: 'CASH_OUT' as const, montantCashOut: 12.4, gainNet: 7.4 };
    requete.flush(cashOut);
    await fixture.whenStable();
    fixture.detectChanges();

    expect(norm(racine().querySelector('.ticket')?.textContent)).toContain('Cash out de 12,40 €');
    bouton('Annuler le cash out')!.click();
    http.expectOne({ method: 'POST', url: 'api/tickets/10/statut-derive' }).flush(combine());
  });

  it('refuse un cash out illisible sans appeler l’API', async () => {
    await charger([combine()]);
    bouton('Cash out')!.click();
    fixture.detectChanges();
    racine().querySelector<HTMLInputElement>('#co-10')!.value = 'abc';
    bouton('OK')!.click();
    fixture.detectChanges();

    expect(norm(racine().querySelector('.bandeau.danger')?.textContent)).toBe('Montant de cash out invalide.');
  });

  it('affiche l’erreur du serveur quand le règlement échoue', async () => {
    await charger([combine()]);
    boutons(0)[1].click();
    http.expectOne('api/tickets/10/selections/100/resultat').flush({ detail: 'Ticket introuvable' }, { status: 404, statusText: 'Not Found' });
    fixture.detectChanges();

    expect(norm(racine().querySelector('.bandeau.danger')?.textContent)).toBe('Ticket introuvable');
  });

  it('indique quand il n’y a rien à régler', async () => {
    await charger([]);
    expect(norm(racine().querySelector('.vide')?.textContent)).toBe('Rien à régler pour le moment.');
  });
});
