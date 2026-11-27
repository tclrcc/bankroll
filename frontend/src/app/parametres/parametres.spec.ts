import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';

import { Configuration } from '../core/configuration';
import { Parametres } from './parametres';

@Component({ template: 'accueil' })
class AccueilBidon {}

describe('Paramètres (premier lancement)', () => {
  let http: HttpTestingController;
  let harness: RouterTestingHarness;

  beforeEach(async () => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([
          { path: 'parametres', component: Parametres },
          { path: '', component: AccueilBidon },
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
  const champ = (nom: string) => racine().querySelector<HTMLInputElement>(`[formcontrolname=${nom}]`)!;
  function saisir(el: HTMLInputElement, valeur: string) {
    el.value = valeur;
    el.dispatchEvent(new Event('input', { bubbles: true }));
    harness.detectChanges();
  }

  async function ouvrir(reponse: object) {
    await harness.navigateByUrl('/parametres', Parametres);
    http.expectOne('api/parametres').flush(reponse);
    await harness.fixture.whenStable();
    harness.detectChanges();
  }

  it('accueille le premier lancement et enregistre capital, date, mode et valeur d’unité', async () => {
    await ouvrir({ configure: false });
    expect(racine().textContent).toContain('Bienvenue');
    expect(racine().querySelector('.retour')).toBeNull();

    const bouton = racine().querySelector<HTMLButtonElement>('button[type=submit]')!;
    expect(bouton.disabled).toBe(true);

    saisir(champ('capitalInitial'), '263,50');
    saisir(champ('valeurUnite'), '5');
    expect(bouton.disabled).toBe(false);
    saisir(champ('dateDebut'), '2026-11-01');
    bouton.click();

    const requete = http.expectOne({ method: 'PUT', url: 'api/parametres' });
    expect(requete.request.body).toEqual({
      capitalInitial: 263.5,
      dateDebut: '2026-11-01',
      modeUnite: 'FIXE',
      valeurUnite: 5,
      budgetDepotMensuel: null,
      plafondSoiree: null,
      stopLossMensuel: null,
      stopLossHebdo: null,
    });
    requete.flush({ configure: true });
    await harness.fixture.whenStable();

    expect(TestBed.inject(Configuration).configure()).toBe(true);
    expect(TestBed.inject(Router).url).toBe('/');
  });

  it('propose l’unité en pourcentage de la bankroll', async () => {
    await ouvrir({ configure: false });
    const pourcentage = racine().querySelector<HTMLInputElement>('input[type=radio][value=POURCENTAGE]')!;
    pourcentage.click();
    harness.detectChanges();

    expect(racine().textContent).toContain('% de la bankroll au 1er du mois');
    saisir(champ('capitalInitial'), '200');
    saisir(champ('valeurUnite'), '2');
    racine().querySelector<HTMLButtonElement>('button[type=submit]')!.click();
    expect(http.expectOne('api/parametres').request.body).toMatchObject({ modeUnite: 'POURCENTAGE', valeurUnite: 2 });
  });

  it('conserve les limites déjà enregistrées quand on modifie les paramètres', async () => {
    await ouvrir({
      configure: true,
      capitalInitial: 200,
      dateDebut: '2026-11-01',
      modeUnite: 'FIXE',
      valeurUnite: 5,
      budgetDepotMensuel: 100,
      plafondSoiree: 30,
      stopLossMensuel: 80,
      stopLossHebdo: 40,
    });
    expect(racine().textContent).not.toContain('Bienvenue');
    expect(champ('capitalInitial').value).toBe('200');

    saisir(champ('valeurUnite'), '6');
    racine().querySelector<HTMLButtonElement>('button[type=submit]')!.click();
    expect(http.expectOne('api/parametres').request.body).toMatchObject({
      valeurUnite: 6,
      budgetDepotMensuel: 100,
      plafondSoiree: 30,
      stopLossMensuel: 80,
      stopLossHebdo: 40,
    });
  });

  it('affiche l’erreur de validation du serveur', async () => {
    await ouvrir({ configure: false });
    saisir(champ('capitalInitial'), '200');
    saisir(champ('valeurUnite'), '5');
    racine().querySelector<HTMLButtonElement>('button[type=submit]')!.click();
    http.expectOne('api/parametres').flush({ detail: 'Date de début invalide.' }, { status: 400, statusText: 'Bad Request' });
    harness.detectChanges();

    expect(racine().querySelector('.bandeau.danger')?.textContent).toContain('Date de début invalide.');
  });
});
