import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';

import { Ticket } from '../core/api';
import { Toast } from '../core/toast';
import { norm, selectionTicket, ticket } from '../testing/fixtures';
import { DetailTicket } from './detail-ticket';

@Component({ template: 'liste' })
class ListeBidon {}

describe('Détail d’un ticket', () => {
  let http: HttpTestingController;
  let harness: RouterTestingHarness;

  beforeEach(async () => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([
          { path: 'historique', component: ListeBidon },
          { path: 'historique/:id', component: DetailTicket },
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

  /** Combiné perdu : la 2e sélection est la seule perdue (« fatale »), la 3e est annulée. */
  const perdu = (): Ticket =>
    ticket(
      7,
      [
        selectionTicket(70, { choix: 'PSG', resultat: 'GAGNE', propositionId: 1, famille: 'Résultat', statutProposition: 'Principal', niveauPari: '✅', versionSkill: 'Skill v3', resultatImporte: true }),
        selectionTicket(71, { choix: 'Plus de 2,5 buts', resultat: 'PERDU', fataleSeule: true, propositionId: 2 }),
        selectionTicket(72, { choix: 'Nul', resultat: 'ANNULE' }),
      ],
      {
        statut: 'PERDU',
        gainNet: -10,
        mise: 10,
        coteFinale: 4.62,
        origine: 'MIXTE',
        ressenti: 'CONTRE_ANALYSE',
        note: 'Pari à chaud',
        depassementLimite: true,
        motifDepassement: 'Match de gala',
        coteEstimee: 3.08,
        boost: true,
      },
    );

  async function ouvrir(t: Ticket = perdu()) {
    await harness.navigateByUrl(`/historique/${t.id}`, DetailTicket);
    http.expectOne(`api/tickets/${t.id}`).flush(t);
    await harness.fixture.whenStable();
    harness.detectChanges();
  }

  it('affiche le résumé : catégorie, mise, cote, origine, ressenti, note et motif de dépassement', async () => {
    await ouvrir();
    const resume = norm(q('.resume')!.textContent);
    expect(resume).toContain('Confiance');
    expect(resume).toContain('10,00 €');
    expect(resume).toContain('boost');
    expect(resume).toContain('@ 4,62');
    expect(resume).toContain('Origine : Mixte');
    expect(resume).toContain("Contre l'analyse");
    expect(resume).toContain('Pari à chaud');
    expect(resume).toContain('Limite dépassée volontairement : Match de gala');
    expect(norm(q('h1')!.textContent)).toBe('Combiné ×3');
  });

  it('détaille les sélections : résultat, métadonnées, origine, résultat du journal et sélection fatale', async () => {
    await ouvrir();
    const selections = qa('.selection');
    expect(selections).toHaveLength(3);
    expect(norm(selections[0].querySelector('.meta')!.textContent)).toBe('Football · Ligue 1 · Résultat · Principal · ✅ · Skill v3');
    const badges = (el: Element) => [...el.querySelectorAll('.badges .badge')].map((b) => norm(b.textContent));
    expect(badges(selections[0])).toEqual(['Skill', 'journal']);
    expect(selections[0].querySelector('.res-GAGNE')!.classList).toContain('actif');
    expect(selections[1].querySelector('.fatale')).toBeTruthy();
    expect(norm(selections[1].querySelector('.fatale')!.textContent)).toBe('Sélection fatale');
    expect(selections[0].querySelector('.fatale')).toBeNull();
    expect(badges(selections[2])).toEqual(['Perso']);
    expect(selections[2].querySelector('.res-ANNULE')!.classList).toContain('actif');
  });

  it('affiche la cote estimée comme « estimée » et le gain net signé en rouge', async () => {
    await ouvrir();
    const bandeau = norm(q('app-reglement-ticket .bandeau.avertissement')!.textContent);
    expect(bandeau).toContain('Cote estimée : 3,08');
    expect(bandeau).toContain('(estimée');
    const statut = q('.statut')!;
    expect(norm(statut.textContent)).toMatch(/^Perdu · [-−]10,00 €$/);
    expect(statut.querySelector('strong')!.classList).toContain('negatif');
  });

  it('permet de corriger un résultat depuis le détail et met le ticket à jour', async () => {
    await ouvrir();
    qa<HTMLButtonElement>('.selection')[1].querySelector<HTMLButtonElement>('.res-GAGNE')!.click();
    const requete = http.expectOne({ method: 'PUT', url: 'api/tickets/7/selections/71/resultat' });
    expect(requete.request.body).toEqual({ resultat: 'GAGNE' });
    const corrige = perdu();
    corrige.selections[1].resultat = 'GAGNE';
    corrige.selections[1].fataleSeule = false;
    requete.flush({ ...corrige, statut: 'GAGNE', gainNet: 36.2, coteEstimee: null });
    await harness.fixture.whenStable();
    harness.detectChanges();

    expect(norm(q('.statut')!.textContent)).toBe('Gagné · +36,20 €');
    expect(q('.fatale')).toBeNull();
  });

  it('propose « Modifier » vers l’écran d’édition', async () => {
    await ouvrir();
    const lien = qa<HTMLAnchorElement>('a.bouton').find((a) => norm(a.textContent) === 'Modifier')!;
    expect(lien.getAttribute('href')).toBe('/historique/7/modifier');
  });

  describe('suppression', () => {
    it('demande une confirmation explicite avant de supprimer, sans rien appeler', async () => {
      await ouvrir();
      bouton('Supprimer')!.click();
      harness.detectChanges();

      expect(norm(q('.confirmation')!.textContent)).toContain('Supprimer ce ticket ?');
      expect(q('.confirmation')!.getAttribute('role')).toBe('alertdialog');
      http.expectNone({ method: 'DELETE', url: 'api/tickets/7' });
      expect(bouton('Modifier')).toBeUndefined();
    });

    it('annule la confirmation sans supprimer', async () => {
      await ouvrir();
      bouton('Supprimer')!.click();
      harness.detectChanges();
      bouton('Annuler')!.click();
      harness.detectChanges();

      expect(q('.confirmation')).toBeNull();
      expect(bouton('Supprimer')).toBeTruthy();
      http.expectNone({ method: 'DELETE', url: 'api/tickets/7' });
    });

    it('supprime après confirmation, annonce « Ticket supprimé » et revient à l’historique', async () => {
      await ouvrir();
      bouton('Supprimer')!.click();
      harness.detectChanges();
      bouton('Oui, supprimer')!.click();
      http.expectOne({ method: 'DELETE', url: 'api/tickets/7' }).flush(null, { status: 204, statusText: 'No Content' });
      await harness.fixture.whenStable();

      expect(TestBed.inject(Router).url).toBe('/historique');
      expect(TestBed.inject(Toast).message()?.texte).toBe('Ticket supprimé');
    });

    it('affiche l’erreur et reste sur le détail quand la suppression échoue', async () => {
      await ouvrir();
      bouton('Supprimer')!.click();
      harness.detectChanges();
      bouton('Oui, supprimer')!.click();
      http.expectOne('api/tickets/7').flush({ detail: 'Ticket introuvable' }, { status: 404, statusText: 'Not Found' });
      harness.detectChanges();

      expect(norm(q('.confirmation .erreur')!.textContent)).toBe('Ticket introuvable');
      expect(TestBed.inject(Router).url).toBe('/historique/7');
      expect(bouton('Oui, supprimer')!.disabled).toBe(false);
    });
  });

  it('signale un ticket introuvable', async () => {
    await harness.navigateByUrl('/historique/99', DetailTicket);
    http.expectOne('api/tickets/99').flush({}, { status: 404, statusText: 'Not Found' });
    await harness.fixture.whenStable();
    harness.detectChanges();
    expect(norm(q('.bandeau.danger')!.textContent)).toBe('Ticket introuvable ou illisible.');
  });
});
