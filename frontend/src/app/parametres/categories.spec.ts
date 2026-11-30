import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { Categorie } from '../core/api';
import { norm } from '../testing/fixtures';
import { ParametresCategories } from './categories';

const TOUTES: Categorie[] = [
  { id: 1, libelle: 'Confiance', ordre: 1, active: true },
  { id: 2, libelle: 'Fun', ordre: 2, active: true },
  { id: 3, libelle: 'Phare', ordre: 3, active: false },
];

describe('Paramètres · catégories', () => {
  let fixture: ComponentFixture<ParametresCategories>;
  let http: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [ParametresCategories],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(ParametresCategories);
    fixture.detectChanges();
    http.expectOne('api/categories').flush(TOUTES);
    await fixture.whenStable();
    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  const racine = () => fixture.nativeElement as HTMLElement;
  const lignes = () => [...racine().querySelectorAll<HTMLElement>('li.categorie')];
  const noms = () => lignes().map((l) => norm(l.querySelector('.nom')?.textContent));
  const bouton = (li: HTMLElement, libelle: string) =>
    [...li.querySelectorAll<HTMLButtonElement>('button')].find((b) => norm(b.textContent) === libelle || b.getAttribute('aria-label') === libelle)!;

  async function apres() {
    await fixture.whenStable();
    fixture.detectChanges();
  }

  it('liste toutes les catégories, désactivées comprises', () => {
    expect(noms()).toEqual(['Confiance', 'Fun', 'Phare désactivée']);
    expect(bouton(lignes()[2], 'Réactiver')).toBeTruthy();
    expect(bouton(lignes()[0], 'Désactiver')).toBeTruthy();
  });

  it('désactive une catégorie (libellé conservé)', async () => {
    bouton(lignes()[1], 'Désactiver').click();
    const requete = http.expectOne({ method: 'PUT', url: 'api/categories/2' });
    expect(requete.request.body).toEqual({ libelle: 'Fun', active: false });
    requete.flush({ id: 2, libelle: 'Fun', ordre: 2, active: false });
    await apres();
    expect(noms()[1]).toBe('Fun désactivée');
    expect(bouton(lignes()[1], 'Réactiver')).toBeTruthy();
  });

  it('renomme en ligne et garde l’état actif', async () => {
    bouton(lignes()[0], 'Renommer').click();
    fixture.detectChanges();
    const champ = racine().querySelector<HTMLInputElement>('input.libelle-edite')!;
    expect(champ.value).toBe('Confiance');
    champ.value = '  Très confiance ';
    champ.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    bouton(lignes()[0], 'OK').click();

    const requete = http.expectOne({ method: 'PUT', url: 'api/categories/1' });
    expect(requete.request.body).toEqual({ libelle: 'Très confiance', active: true });
    requete.flush({ id: 1, libelle: 'Très confiance', ordre: 1, active: true });
    await apres();
    expect(noms()[0]).toBe('Très confiance');
    expect(racine().querySelector('input.libelle-edite')).toBeNull();
  });

  it('réordonne en envoyant la liste complète des identifiants dans le nouvel ordre', async () => {
    bouton(lignes()[2], 'Monter Phare').click();
    const requete = http.expectOne({ method: 'PUT', url: 'api/categories/ordre' });
    expect(requete.request.body).toEqual({ ids: [1, 3, 2] });
    requete.flush([
      { id: 1, libelle: 'Confiance', ordre: 1, active: true },
      { id: 3, libelle: 'Phare', ordre: 2, active: false },
      { id: 2, libelle: 'Fun', ordre: 3, active: true },
    ]);
    await apres();
    expect(noms()).toEqual(['Confiance', 'Phare désactivée', 'Fun']);
  });

  it('désactive monter en tête de liste et descendre en fin de liste', () => {
    expect(bouton(lignes()[0], 'Monter Confiance').disabled).toBe(true);
    expect(bouton(lignes()[0], 'Descendre Confiance').disabled).toBe(false);
    expect(bouton(lignes()[2], 'Descendre Phare').disabled).toBe(true);
  });

  it('ajoute une catégorie en fin de liste', async () => {
    const champ = racine().querySelector<HTMLInputElement>('form.ajout input')!;
    const ajouter = racine().querySelector<HTMLButtonElement>('form.ajout button')!;
    fixture.detectChanges();
    expect(ajouter.disabled).toBe(true);
    champ.value = 'Live';
    champ.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    ajouter.click();

    const requete = http.expectOne({ method: 'POST', url: 'api/categories' });
    expect(requete.request.body).toEqual({ libelle: 'Live' });
    requete.flush({ id: 4, libelle: 'Live', ordre: 4, active: true });
    await apres();
    expect(noms()).toEqual(['Confiance', 'Fun', 'Phare désactivée', 'Live']);
    expect(champ.value).toBe('');
  });

  it('affiche l’erreur du serveur sans modifier la liste', async () => {
    bouton(lignes()[0], 'Désactiver').click();
    http
      .expectOne({ method: 'PUT', url: 'api/categories/1' })
      .flush({ detail: 'Il faut garder au moins une catégorie active.' }, { status: 409, statusText: 'Conflict' });
    await apres();
    expect(norm(racine().querySelector('.bandeau.danger')?.textContent)).toBe('Il faut garder au moins une catégorie active.');
    expect(noms()[0]).toBe('Confiance');
  });
});
