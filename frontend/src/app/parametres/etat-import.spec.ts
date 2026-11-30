import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { RapportImport } from '../core/api';
import { norm, rapportImport } from '../testing/fixtures';
import { ParametresImport } from './etat-import';

describe('Paramètres · état de l’import', () => {
  let fixture: ComponentFixture<ParametresImport>;
  let http: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [ParametresImport],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(ParametresImport);
    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  const racine = () => fixture.nativeElement as HTMLElement;
  const synchroniser = () =>
    [...racine().querySelectorAll<HTMLButtonElement>('button')].find((b) => norm(b.textContent).startsWith('Synchronis'))!;

  async function charger(rapport: RapportImport | null) {
    http.expectOne({ method: 'GET', url: 'api/import/dernier' }).flush(rapport);
    await fixture.whenStable();
    fixture.detectChanges();
  }

  it('indique « Jamais synchronisé » quand aucun import n’a eu lieu (204)', async () => {
    await charger(null);
    expect(norm(racine().textContent)).toContain('Jamais synchronisé');
    expect(synchroniser().disabled).toBe(false);
  });

  it('affiche la date, le déclencheur et tous les compteurs du dernier import', async () => {
    await charger(
      rapportImport({
        date: '2026-11-27T17:30:00Z',
        declencheur: 'PLANIFIE',
        lues: 120,
        creees: 3,
        misesAJour: 4,
        inchangees: 108,
        ignorees: 5,
        devenuesAbsentes: 1,
        resultatsReportes: 2,
      }),
    );
    const texte = norm(racine().textContent);
    expect(texte).toContain('Dernier import réussi');
    expect(texte).toContain('27 nov.');
    expect(texte).toContain('18:30');
    expect(texte).toContain('planifié');
    const compteurs = Object.fromEntries(
      [...racine().querySelectorAll('.compteurs > div')].map((d) => [norm(d.querySelector('dt')?.textContent), norm(d.querySelector('dd')?.textContent)]),
    );
    expect(compteurs).toEqual({
      Lues: '120',
      Créées: '3',
      'Mises à jour': '4',
      Inchangées: '108',
      Ignorées: '5',
      'Devenues absentes': '1',
      'Résultats reportés': '2',
    });
  });

  it('regroupe les lignes ignorées par raison avec leurs numéros, et abrège les longues listes', async () => {
    await charger(
      rapportImport({
        ignorees: 20,
        raisons: [
          { raison: 'Date manquante', nombre: 2, lignes: [4, 9] },
          { raison: 'Match manquant', nombre: 18, lignes: Array.from({ length: 18 }, (_, i) => i + 10) },
        ],
      }),
    );
    const items = [...racine().querySelectorAll('.raisons li')].map((li) => norm(li.textContent));
    expect(items[0]).toBe('Date manquante — 2 lignes (n° 4, 9)');
    expect(items[1]).toContain('Match manquant — 18 lignes');
    expect(items[1]).toContain('n° 10, 11, 12');
    expect(items[1]).toContain('… et 3 autres');
  });

  it('signale un import en échec avec son message', async () => {
    await charger(rapportImport({ succes: false, erreur: 'Feuille introuvable : Journal', lues: 0 }));
    expect(norm(racine().textContent)).toContain('Dernier import en échec');
    expect(norm(racine().querySelector('.bandeau.danger')?.textContent)).toBe('Feuille introuvable : Journal');
    expect(racine().querySelector('.compteurs')).toBeNull();
  });

  it('synchronise : bouton désactivé pendant l’appel, puis affichage du rapport reçu', async () => {
    await charger(null);
    synchroniser().click();
    fixture.detectChanges();
    expect(synchroniser().disabled).toBe(true);
    expect(norm(synchroniser().textContent)).toBe('Synchronisation…');

    http.expectOne({ method: 'POST', url: 'api/import/journal' }).flush(rapportImport({ lues: 42, creees: 42, declencheur: 'MANUEL' }));
    await fixture.whenStable();
    fixture.detectChanges();
    expect(synchroniser().disabled).toBe(false);
    expect(norm(racine().textContent)).toContain('Dernier import réussi');
    expect(norm(racine().querySelector('.compteurs dd')?.textContent)).toBe('42');
    expect(norm(racine().textContent)).toContain('manuel');
  });

  it('explique que Google est indisponible (503) sans perdre le dernier rapport', async () => {
    await charger(rapportImport({ lues: 10 }));
    synchroniser().click();
    http
      .expectOne('api/import/journal')
      .flush({ detail: 'Google Sheets est indisponible.' }, { status: 503, statusText: 'Service Unavailable' });
    await fixture.whenStable();
    fixture.detectChanges();
    expect(norm(racine().querySelector('.bandeau.danger')?.textContent)).toBe('Google Sheets est indisponible.');
    expect(norm(racine().textContent)).toContain('Dernier import réussi');
    expect(synchroniser().disabled).toBe(false);
  });

  it('affiche un message générique quand la synchronisation échoue sans détail', async () => {
    await charger(null);
    synchroniser().click();
    http.expectOne('api/import/journal').flush(null, { status: 500, statusText: 'Server Error' });
    await fixture.whenStable();
    fixture.detectChanges();
    expect(norm(racine().querySelector('.bandeau.danger')?.textContent)).toBe('Synchronisation impossible. Réessayez.');
  });
});
