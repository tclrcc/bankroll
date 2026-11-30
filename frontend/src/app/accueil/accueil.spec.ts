import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { norm, resume } from '../testing/fixtures';
import { Accueil } from './accueil';

describe('Accueil', () => {
  let fixture: ComponentFixture<Accueil>;
  let http: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Accueil],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(Accueil);
    fixture.detectChanges();
    TestBed.tick();
  });

  afterEach(() => http.verify());

  const racine = () => fixture.nativeElement as HTMLElement;

  async function charger(surcharge: Parameters<typeof resume>[0] = {}) {
    http.expectOne('api/bankroll/resume').flush(resume(surcharge));
    await fixture.whenStable();
    fixture.detectChanges();
  }

  it('affiche bankroll, disponible, engagé, freebet et unité en euros à la française', async () => {
    await charger({ bankrollCourante: 1263, disponible: 1253, misesEngagees: 10, soldeFreebet: 15, uniteDuMois: 5.5 });

    const cartes = [...racine().querySelectorAll('.carte')].map((c) => [
      norm(c.querySelector('.etiquette')?.textContent),
      norm(c.querySelector('.valeur')?.textContent),
    ]);
    expect(cartes.slice(1, 6)).toEqual([
      ['Bankroll', '1 263,00 €'],
      ['Disponible', '1 253,00 €'],
      ['Engagé', '10,00 €'],
      ['Freebet', '15,00 €'],
      ['Unité du mois', '5,50 €'],
    ]);
  });

  it('affiche le bilan jour / semaine / mois avec signe et couleur, et précise « freebets inclus »', async () => {
    await charger();

    const bilans = [...racine().querySelectorAll('.bilan')];
    expect(bilans.map((b) => norm(b.querySelector('.etiquette')?.textContent))).toEqual(["Aujourd'hui", 'Semaine', 'Mois']);
    const valeurs = bilans.map((b) => b.querySelector('.valeur')!);
    expect(norm(valeurs[0].textContent)).toBe('+8,50 €');
    expect(valeurs[0].classList).toContain('positif');
    expect(norm(valeurs[1].textContent)).toMatch(/^[-−]12,00 €$/);
    expect(valeurs[1].classList).toContain('negatif');
    expect(norm(valeurs[2].textContent)).toBe('0,00 €');
    expect(valeurs[2].classList).not.toContain('positif');
    expect(norm(racine().querySelector('.note-bilan')?.textContent)).toBe('freebets inclus');
  });

  it('propose « À régler (n) » et le bouton flottant « + Ticket »', async () => {
    await charger({ aRegler: 3 });

    const raccourci = racine().querySelector<HTMLAnchorElement>('a.raccourci')!;
    expect(norm(raccourci.textContent)).toContain('À régler (3)');
    expect(raccourci.getAttribute('href')).toBe('/a-regler');
    const fab = racine().querySelector<HTMLAnchorElement>('a.fab')!;
    expect(norm(fab.textContent)).toBe('+ Ticket');
    expect(fab.getAttribute('href')).toBe('/nouveau-ticket');
  });

  it('affiche les bandeaux d’alerte stop-loss et le nombre de dépassements du mois', async () => {
    await charger({
      alertes: [
        { depassement: { type: 'STOP_LOSS_HEBDO', bloquant: true, seuil: 50, valeur: 62.5 }, jusquau: '2026-11-29' },
      ],
      depassementsDuMois: 2,
    });

    const alerte = racine().querySelector('.bandeau.danger')!;
    expect(norm(alerte.textContent)).toContain('Stop-loss hebdomadaire atteint : perte nette de 62,50 € (seuil 50,00 €)');
    expect(norm(alerte.textContent)).toContain("Jusqu'au 29 nov.");
    expect(norm(alerte.textContent)).not.toContain('..');
    expect(norm(racine().querySelector('.bandeau.avertissement')?.textContent)).toContain('2 dépassements de limite ce mois-ci');
  });

  it('affiche un bandeau permanent par stop-loss atteint, avec la fin de la période', async () => {
    await charger({
      alertes: [
        { depassement: { type: 'STOP_LOSS_HEBDO', bloquant: true, seuil: 40, valeur: 40 }, jusquau: '2026-11-29' },
        { depassement: { type: 'STOP_LOSS_MENSUEL', bloquant: true, seuil: 80, valeur: 95.5 }, jusquau: '2026-11-30' },
      ],
    });

    const bandeaux = [...racine().querySelectorAll('.bandeau.danger')].map((b) => norm(b.textContent));
    expect(bandeaux).toHaveLength(2);
    expect(bandeaux[0]).toContain('Stop-loss hebdomadaire atteint : perte nette de 40,00 € (seuil 40,00 €)');
    expect(bandeaux[0]).toContain("Jusqu'au 29 nov.");
    expect(bandeaux[1]).toContain('Stop-loss mensuel atteint : perte nette de 95,50 € (seuil 80,00 €)');
    expect(bandeaux[1]).toContain("Jusqu'au 30 nov.");
    expect(racine().querySelectorAll('.bandeau.danger[role=alert]')).toHaveLength(2);
  });

  it('place les bandeaux de stop-loss avant les cartes, et les garde tant que le résumé les renvoie', async () => {
    await charger({
      alertes: [{ depassement: { type: 'STOP_LOSS_MENSUEL', bloquant: true, seuil: 80, valeur: 80 }, jusquau: '2026-11-30' }],
    });
    const main = racine().querySelector('main')!;
    expect(main.querySelector('.bandeau.danger')).toBe(main.firstElementChild);

    // Rechargement du résumé (retour sur l'écran) : la période est finie, le bandeau disparaît.
    (fixture.componentInstance as unknown as { resume: { reload(): void } }).resume.reload();
    TestBed.tick();
    http.expectOne('api/bankroll/resume').flush(resume({ alertes: [] }));
    await fixture.whenStable();
    fixture.detectChanges();
    expect(racine().querySelector('.bandeau.danger')).toBeNull();
  });

  it('accorde le compteur de dépassements au singulier et le masque à zéro', async () => {
    await charger({ depassementsDuMois: 1 });
    expect(norm(racine().querySelector('.bandeau.avertissement')?.textContent)).toBe('1 dépassement de limite ce mois-ci.');
  });

  it('donne accès à l’écran Mouvements', async () => {
    await charger();
    const lien = [...racine().querySelectorAll<HTMLAnchorElement>('a')].find((a) => norm(a.textContent) === 'Mouvements');
    expect(lien?.getAttribute('href')).toBe('/mouvements');
  });

  it('donne accès à l’Historique et aux Stats, en plus de Mouvements et Paramètres', async () => {
    await charger();
    const liens = new Map(
      [...racine().querySelectorAll<HTMLAnchorElement>('a')].map((a) => [norm(a.textContent).replace(/\s*›$/, ''), a.getAttribute('href')]),
    );
    expect(liens.get('Historique')).toBe('/historique');
    expect(liens.get('Stats')).toBe('/stats');
    expect(liens.get('Mouvements')).toBe('/mouvements');
    expect(racine().querySelector('a[aria-label=Paramètres]')?.getAttribute('href')).toBe('/parametres');
    expect(racine().querySelector('.nav-rapide')).not.toBeNull();
  });

  it('n’affiche aucun bandeau sans alerte', async () => {
    await charger();
    expect(racine().querySelector('.bandeau')).toBeNull();
  });
});
