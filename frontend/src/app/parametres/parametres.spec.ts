import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';

import { Configuration } from '../core/configuration';
import { CATEGORIES } from '../testing/fixtures';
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

  /** Une fois configuré, l'écran charge aussi les catégories et le dernier import (sections du bas). */
  async function ouvrir(reponse: object) {
    await harness.navigateByUrl('/parametres', Parametres);
    http.expectOne('api/parametres').flush(reponse);
    await harness.fixture.whenStable();
    harness.detectChanges();
    if ((reponse as { configure: boolean }).configure) {
      http.expectOne('api/categories').flush(CATEGORIES);
      http.expectOne('api/import/dernier').flush(null);
      await harness.fixture.whenStable();
      harness.detectChanges();
    }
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

  const CONFIGURE = {
    configure: true,
    capitalInitial: 200,
    dateDebut: '2026-11-01',
    modeUnite: 'FIXE',
    valeurUnite: 5,
    budgetDepotMensuel: 100,
    plafondSoiree: 30,
    stopLossMensuel: 80,
    stopLossHebdo: 40,
  };
  const submit = () => racine().querySelector<HTMLButtonElement>('button[type=submit]')!;

  it('affiche les limites enregistrées et les renvoie telles quelles quand on modifie l’unité', async () => {
    await ouvrir(CONFIGURE);
    expect(racine().textContent).not.toContain('Bienvenue');
    expect(champ('capitalInitial').value).toBe('200');
    expect(champ('budgetDepotMensuel').value).toBe('100');
    expect(champ('plafondSoiree').value).toBe('30');
    expect(champ('stopLossHebdo').value).toBe('40');
    expect(champ('stopLossMensuel').value).toBe('80');

    saisir(champ('valeurUnite'), '6');
    submit().click();
    expect(http.expectOne('api/parametres').request.body).toMatchObject({
      valeurUnite: 6,
      budgetDepotMensuel: 100,
      plafondSoiree: 30,
      stopLossMensuel: 80,
      stopLossHebdo: 40,
    });
  });

  it('enregistre budget dépôts, plafond soirée et stop-loss hebdo / mensuel saisis à la française', async () => {
    await ouvrir({ configure: false });
    saisir(champ('capitalInitial'), '200');
    saisir(champ('valeurUnite'), '5');
    saisir(champ('budgetDepotMensuel'), '150,50');
    saisir(champ('plafondSoiree'), '30');
    saisir(champ('stopLossHebdo'), '40');
    saisir(champ('stopLossMensuel'), '1 000');
    submit().click();

    expect(http.expectOne({ method: 'PUT', url: 'api/parametres' }).request.body).toMatchObject({
      budgetDepotMensuel: 150.5,
      plafondSoiree: 30,
      stopLossHebdo: 40,
      stopLossMensuel: 1000,
    });
  });

  it('retire une limite en vidant son champ (null envoyé au serveur)', async () => {
    await ouvrir(CONFIGURE);
    saisir(champ('plafondSoiree'), '');
    saisir(champ('stopLossMensuel'), '   ');
    submit().click();

    const corps = http.expectOne('api/parametres').request.body;
    expect(corps.plafondSoiree).toBeNull();
    expect(corps.stopLossMensuel).toBeNull();
    expect(corps.budgetDepotMensuel).toBe(100);
    expect(corps.stopLossHebdo).toBe(40);
  });

  it('refuse une limite nulle, négative ou non numérique sans bloquer les limites vides', async () => {
    await ouvrir({ configure: false });
    saisir(champ('capitalInitial'), '200');
    saisir(champ('valeurUnite'), '5');
    expect(submit().disabled).toBe(false); // toutes les limites sont facultatives

    for (const invalide of ['0', '-5', 'abc']) {
      saisir(champ('stopLossHebdo'), invalide);
      expect(submit().disabled, `stop-loss « ${invalide} »`).toBe(true);
      expect(racine().textContent).toContain('Montant positif, ou vide.');
    }
    saisir(champ('stopLossHebdo'), '');
    expect(submit().disabled).toBe(false);

    saisir(champ('plafondSoiree'), '0');
    expect(submit().disabled).toBe(true);
    saisir(champ('plafondSoiree'), '25');
    saisir(champ('budgetDepotMensuel'), '-1');
    expect(submit().disabled).toBe(true);
  });

  it('précise que les freebets ne comptent ni dans le plafond ni dans les stop-loss', async () => {
    await ouvrir({ configure: false });

    expect(racine().textContent).toContain('Les freebets ne comptent ni dans le plafond ni dans les stop-loss');
    for (const libelle of ['Budget dépôts par mois', 'Plafond de mises par soirée', 'Stop-loss hebdomadaire', 'Stop-loss mensuel']) {
      expect(racine().textContent, libelle).toContain(libelle);
    }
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

  it('n’affiche catégories et import qu’une fois configuré (aucun appel au premier lancement)', async () => {
    await ouvrir({ configure: false });
    expect(racine().querySelector('app-parametres-categories')).toBeNull();
    expect(racine().querySelector('app-parametres-import')).toBeNull();
  });

  it('affiche les catégories et l’état de l’import sous le formulaire une fois configuré', async () => {
    await ouvrir(CONFIGURE);
    expect(racine().querySelector('form.formulaire')).not.toBeNull();
    expect(racine().querySelector('app-parametres-categories')).not.toBeNull();
    expect(racine().querySelector('app-parametres-import')).not.toBeNull();
    expect(racine().textContent).toContain('Jamais synchronisé');
  });
});
