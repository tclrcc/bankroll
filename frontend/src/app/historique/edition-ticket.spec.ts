import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';

import { ResumeConfigure, Ticket } from '../core/api';
import { Toast } from '../core/toast';
import { CATEGORIES, norm, propositionsDuJour, rapportImport, resume, selectionTicket, ticket } from '../testing/fixtures';
import { EditionTicket } from './edition-ticket';

@Component({ template: 'detail' })
class DetailBidon {}

describe('Modification d’un ticket', () => {
  let http: HttpTestingController;
  let harness: RouterTestingHarness;

  beforeEach(async () => {
    localStorage.clear();
    TestBed.configureTestingModule({
      providers: [
        provideRouter([
          { path: 'historique/:id/modifier', component: EditionTicket },
          { path: 'historique/:id', component: DetailBidon },
        ]),
        provideHttpClient(),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    harness = await RouterTestingHarness.create();
  });

  afterEach(() => {
    http.verify();
    localStorage.clear();
  });

  const racine = () => harness.routeNativeElement as HTMLElement;
  const q = <T extends HTMLElement>(sel: string) => racine().querySelector<T>(sel);
  const qa = <T extends HTMLElement>(sel: string) => [...racine().querySelectorAll<T>(sel)];
  const bouton = (texte: string) => qa<HTMLButtonElement>('button').find((b) => norm(b.textContent).startsWith(texte));
  const champ = (nom: string) => q<HTMLInputElement | HTMLTextAreaElement>(`[formcontrolname=${nom}]`)!;
  const ligne = (texte: string) => qa<HTMLLabelElement>('label.prop').find((l) => l.textContent?.includes(texte));

  async function stabiliser() {
    await harness.fixture.whenStable();
    harness.detectChanges();
  }

  function saisir(element: HTMLInputElement | HTMLTextAreaElement, valeur: string) {
    element.value = valeur;
    element.dispatchEvent(new Event('input', { bubbles: true }));
    harness.detectChanges();
  }

  /** Combiné de 2 : PSG (proposition 1, liée) et un pari perso. */
  const existant = (surcharge: Partial<Ticket> = {}): Ticket =>
    ticket(
      5,
      [
        selectionTicket(50, { propositionId: 1, choix: 'PSG', marche: 'Résultat', match: 'PSG - OM', cote: 1.54, statutProposition: 'Principal' }),
        selectionTicket(51, { choix: 'Nul', marche: 'Résultat', match: 'Brest - Lens', cote: 3.2 }),
      ],
      {
        mise: 5,
        coteFinale: 4.93,
        categorie: CATEGORIES[1],
        note: 'ma note',
        ressenti: 'SUIVI_ANALYSE',
        boost: true,
        datePose: '2026-11-27T17:30:00Z', // 18:30 à Paris
        ...surcharge,
      },
    );

  async function ouvrir(options: { ticket?: Ticket; resume?: Partial<ResumeConfigure> } = {}) {
    const t = options.ticket ?? existant();
    await harness.navigateByUrl(`/historique/${t.id}/modifier`, EditionTicket);
    TestBed.tick();
    http.expectOne(`api/tickets/${t.id}`).flush(t);
    http.expectOne('api/bankroll/resume').flush(resume(options.resume));
    http.expectOne('api/categories').flush([...CATEGORIES, { id: 3, libelle: 'Ancienne', ordre: 3, active: false }]);
    http.expectOne('api/import/dernier').flush(rapportImport());
    await new Promise((resolve) => setTimeout(resolve, 0)); // la valeur des ressources arrive de façon asynchrone
    harness.detectChanges();
    TestBed.tick(); // le ticket arrivé déclenche la requête des propositions de sa journée
    // `sauf` : le ticket modifié n'est pas compté dans « Jouée ×n »
    http.expectOne(`api/propositions?journee=${t.journeeJeu}&sauf=${t.id}`).flush(propositionsDuJour());
    await stabiliser();
    return t;
  }

  describe('préremplissage (saisie)', () => {
    it('reprend le ticket : cote, mise, catégorie, freebet, boost, ressenti, note et date de pose à l’heure de Paris', async () => {
      await ouvrir();

      expect(champ('coteFinale').value).toBe('4,93');
      expect(champ('mise').value).toBe('5');
      expect(q<HTMLSelectElement>('select')!.selectedOptions[0].textContent).toBe('Fun');
      expect(champ('boost').getAttribute('type')).toBe('checkbox');
      expect((champ('boost') as HTMLInputElement).checked).toBe(true);
      expect((champ('freebet') as HTMLInputElement).checked).toBe(false);
      expect(qa('.puces')[1].querySelector('.actif')!.textContent!.trim()).toBe("Suivi l'analyse");
      expect(champ('note').value).toBe('ma note');
      expect(champ('datePose').value).toBe('2026-11-27T18:30');
      expect(norm(q('h1')!.textContent)).toContain('Modifier le ticket');
    });

    it('récapitule les sélections existantes et charge les propositions de la journée du ticket', async () => {
      await ouvrir();
      expect(qa('.recap-texte').map((l) => norm(l.textContent))).toEqual(['PSGPSG - OM · Résultat', 'NulBrest - Lens · Résultat']);
      expect(qa<HTMLInputElement>('input.recap-cote').map((c) => c.value)).toEqual(['1,54', '3,2']);
    });

    it('ne cherche pas la dernière mise de la catégorie (la mise du ticket est conservée)', async () => {
      await ouvrir();
      const select = q<HTMLSelectElement>('select')!;
      select.value = select.options[0].value;
      select.dispatchEvent(new Event('change', { bubbles: true }));
      harness.detectChanges();
      http.expectNone((r) => r.url === 'api/tickets' && r.method === 'GET');
      expect(champ('mise').value).toBe('5');
    });

    it('propose la catégorie du ticket même si elle est désactivée, mais pas les autres désactivées', async () => {
      await ouvrir({ ticket: existant({ categorie: { id: 3, libelle: 'Ancienne', ordre: 3, active: false } }) });
      const options = qa<HTMLOptionElement>('select option').map((o) => o.textContent);
      expect(options).toEqual(['Confiance', 'Fun', 'Ancienne']);
    });

    it('un ticket freebet réglé reste modifiable', async () => {
      await ouvrir({ ticket: existant({ freebet: true, statut: 'GAGNE', gainNet: 14.1 }) });
      expect((champ('freebet') as HTMLInputElement).checked).toBe(true);
      expect(bouton('Enregistrer')!.disabled).toBe(false);
    });
  });

  describe('enregistrement', () => {
    it('envoie PUT /api/tickets/{id} avec les sélections (id des existantes) et la date de pose en UTC', async () => {
      await ouvrir();
      saisir(champ('mise'), '8');
      saisir(champ('datePose'), '2026-11-27T20:00');
      bouton('Enregistrer')!.click();

      const requete = http.expectOne({ method: 'PUT', url: 'api/tickets/5' });
      expect(requete.request.body).toEqual({
        datePose: '2026-11-27T19:00:00.000Z',
        categorieId: 2,
        mise: 8,
        freebet: false,
        coteFinale: 4.93,
        boost: true,
        ressenti: 'SUIVI_ANALYSE',
        note: 'ma note',
        depassementAccepte: false,
        motifDepassement: null,
        selections: [
          { id: 50, match: 'PSG - OM', marche: 'Résultat', choix: 'PSG', cote: 1.54, remplacant: false },
          { id: 51, match: 'Brest - Lens', marche: 'Résultat', choix: 'Nul', cote: 3.2, remplacant: false },
        ],
      });
      requete.flush({ ticket: existant({ mise: 8 }), avertissements: [] });
      await stabiliser();

      expect(TestBed.inject(Router).url).toBe('/historique/5');
      expect(TestBed.inject(Toast).message()?.texte).toBe('Ticket modifié');
    });

    it('annonce l’avertissement « mise > 5 unités » renvoyé par le serveur', async () => {
      await ouvrir();
      saisir(champ('mise'), '30');
      expect(norm(q('.bandeau.avertissement')!.textContent)).toContain('Mise supérieure à 5 unités');
      bouton('Enregistrer')!.click();
      http.expectOne({ method: 'PUT', url: 'api/tickets/5' }).flush({
        ticket: existant({ mise: 30 }),
        avertissements: [{ type: 'MISE_SUPERIEURE_5_UNITES', bloquant: false, seuil: 25, valeur: 30 }],
      });
      await stabiliser();

      const toast = TestBed.inject(Toast).message()!;
      expect(toast.texte).toBe('Ticket modifié');
      expect(toast.avertissements.map(norm)).toEqual(['Mise supérieure à 5 unités (30,00 €).']);
    });

    it('refuse une date de pose illisible sans appeler l’API', async () => {
      await ouvrir();
      saisir(champ('datePose'), '');
      bouton('Enregistrer')!.click();
      harness.detectChanges();

      http.expectNone({ method: 'PUT', url: 'api/tickets/5' });
      expect(norm(q('.bandeau.danger')!.textContent)).toBe('Date et heure de pose invalides.');
    });

    it('affiche le motif d’un 409 autre que le dépassement de limite', async () => {
      await ouvrir();
      bouton('Enregistrer')!.click();
      http
        .expectOne('api/tickets/5')
        .flush({ type: 'categorie-inactive', detail: 'La catégorie est désactivée.' }, { status: 409, statusText: 'Conflict' });
      harness.detectChanges();

      expect(norm(q('.bandeau.danger')!.textContent)).toBe('La catégorie est désactivée.');
      expect(q('.bloc-depassement')).toBeNull();
      expect(TestBed.inject(Router).url).toBe('/historique/5/modifier');
    });

    it('gère le 409 de dépassement : bandeau rouge, case « Je dépasse volontairement » et motif obligatoire', async () => {
      await ouvrir();
      saisir(champ('mise'), '20');
      bouton('Enregistrer')!.click();
      http.expectOne('api/tickets/5').flush(
        { type: 'depassement-limite', depassements: [{ type: 'PLAFOND_SOIREE', bloquant: true, seuil: 30, valeur: 35 }] },
        { status: 409, statusText: 'Conflict' },
      );
      harness.detectChanges();

      expect(q('.bloc-depassement')!.classList).toContain('danger');
      expect(norm(q('.bloc-depassement')!.textContent)).toContain('Plafond de la soirée dépassé');
      expect(bouton('Enregistrer')!.disabled).toBe(true);

      champ('depassementAccepte').click();
      harness.detectChanges();
      expect(bouton('Enregistrer')!.disabled).toBe(true); // motif requis
      saisir(champ('motifDepassement'), ' Gros match ');
      expect(bouton('Enregistrer')!.disabled).toBe(false);

      bouton('Enregistrer')!.click();
      const requete = http.expectOne({ method: 'PUT', url: 'api/tickets/5' });
      expect(requete.request.body).toMatchObject({ mise: 20, depassementAccepte: true, motifDepassement: 'Gros match' });
      requete.flush({ ticket: existant({ mise: 20, depassementLimite: true }), avertissements: [] });
      await stabiliser();
      expect(TestBed.inject(Router).url).toBe('/historique/5');
    });
  });

  describe('reste ce soir et stop-loss', () => {
    it('rend au reste la mise du ticket quand il est de la journée courante (sinon elle serait comptée deux fois)', async () => {
      await ouvrir({ resume: { resteSoiree: 10, journeeCourante: '2026-11-27' } });
      expect(norm(q('.reste')!.textContent)).toBe('Reste ce soir : 15,00 €');
      saisir(champ('mise'), '15');
      expect(q('.reste')!.classList).not.toContain('depasse'); // 15 € tient dans le plafond
      saisir(champ('mise'), '16');
      expect(q('.reste')!.classList).toContain('depasse');
    });

    it('ne touche pas au reste pour un ticket d’une autre journée, freebet ou annulé', async () => {
      await ouvrir({ ticket: existant({ journeeJeu: '2026-11-20' }), resume: { resteSoiree: 10 } });
      expect(norm(q('.reste')!.textContent)).toBe('Reste ce soir : 10,00 €');
    });

    it('ne compte pas la mise d’un ticket freebet ou annulé', async () => {
      await ouvrir({ ticket: existant({ freebet: true }), resume: { resteSoiree: 10 } });
      expect(norm(q('.reste')!.textContent)).toBe('Reste ce soir : 10,00 €');
    });

    it('n’affiche rien sans plafond, et signale les stop-loss atteints dès l’ouverture', async () => {
      await ouvrir({
        resume: {
          resteSoiree: null,
          alertes: [{ depassement: { type: 'STOP_LOSS_MENSUEL', bloquant: true, seuil: 80, valeur: 85 }, jusquau: '2026-11-30' }],
        },
      });
      expect(q('.reste')).toBeNull();
      expect(norm(q('.bandeau.danger')!.textContent)).toContain('Stop-loss mensuel atteint : perte nette de 85,00 € (seuil 80,00 €)');
    });
  });

  describe('sélections', () => {
    it('corrige une sélection existante (match, marché, choix) dans le récapitulatif', async () => {
      await ouvrir();
      bouton('Corriger Nul')!.click();
      harness.detectChanges();
      const form = q('.correction')!;
      const saisirCorrection = (nom: string, valeur: string) => saisir(form.querySelector<HTMLInputElement>(`[formcontrolname=${nom}]`)!, valeur);
      expect(form.querySelector('[formcontrolname=cote]')).toBeNull(); // la cote s'édite directement sur la ligne
      saisirCorrection('choix', 'Match nul');
      bouton('Valider')!.click();
      harness.detectChanges();

      expect(q('.correction')).toBeNull();
      expect(qa('.recap-texte').map((l) => norm(l.textContent))[1]).toBe('Match nulBrest - Lens · Résultat');

      bouton('Enregistrer')!.click();
      const requete = http.expectOne({ method: 'PUT', url: 'api/tickets/5' });
      expect(requete.request.body.selections[1]).toEqual({ id: 51, match: 'Brest - Lens', marche: 'Résultat', choix: 'Match nul', cote: 3.2, remplacant: false });
      requete.flush({ ticket: existant(), avertissements: [] });
      await stabiliser();
    });

    it('n’envoie pas le formulaire du ticket quand on valide une correction avec Entrée', async () => {
      await ouvrir();
      bouton('Corriger Nul')!.click();
      harness.detectChanges();
      const choix = q<HTMLInputElement>('.correction [formcontrolname=choix]')!;
      saisir(choix, 'Match nul');
      choix.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', bubbles: true, cancelable: true }));
      harness.detectChanges();

      http.expectNone({ method: 'PUT', url: 'api/tickets/5' });
      expect(q('.correction')).toBeNull();
    });

    it('refuse une correction incomplète', async () => {
      await ouvrir();
      bouton('Corriger PSG')!.click();
      harness.detectChanges();
      saisir(q<HTMLInputElement>('.correction [formcontrolname=choix]')!, '');
      expect(bouton('Valider')!.disabled).toBe(true);
    });

    it('édite la cote prise d’une sélection existante et l’envoie avec le ticket', async () => {
      await ouvrir();
      const cotes = qa<HTMLInputElement>('input.recap-cote');
      saisir(cotes[1], '3,4');
      expect(champ('coteFinale').value).toBe('4,93'); // cote finale du ticket déjà saisie : jamais écrasée
      bouton('Enregistrer')!.click();

      const requete = http.expectOne({ method: 'PUT', url: 'api/tickets/5' });
      expect(requete.request.body.selections[1]).toMatchObject({ id: 51, cote: 3.4 });
      requete.flush({ ticket: existant(), avertissements: [] });
      await stabiliser();
    });

    it('bascule « + remplaçant » sur une sélection Buteur existante : suffixe au choix et drapeau envoyés', async () => {
      const t = existant();
      t.selections[0] = selectionTicket(50, { propositionId: 1, choix: 'Krstovic', marche: 'Buteur', match: 'PSG - OM', cote: 1.72, coteProposee: 1.83, famille: 'Buteur' });
      await ouvrir({ ticket: t });

      expect(norm(q('.recap-ligne')?.textContent)).toContain('Cote du journal : 1,83');
      bouton('+ remplaçant')!.click();
      harness.detectChanges();
      expect(norm(q('.recap-texte b')?.textContent)).toBe('Krstovic (ou son remplaçant)');
      expect(document.activeElement).toBe(qa<HTMLInputElement>('input.recap-cote')[0]);

      bouton('Enregistrer')!.click();
      const requete = http.expectOne({ method: 'PUT', url: 'api/tickets/5' });
      expect(requete.request.body.selections[0]).toEqual({
        id: 50,
        match: 'PSG - OM',
        marche: 'Buteur',
        choix: 'Krstovic (ou son remplaçant)',
        cote: 1.72,
        remplacant: true,
      });
      requete.flush({ ticket: existant(), avertissements: [] });
      await stabiliser();
    });

    it('retire une sélection, en ajoute une liée et une perso depuis l’étape des sélections', async () => {
      TestBed.inject(Router).setUpLocationChangeListener();
      await ouvrir();
      bouton('← Modifier')!.click();
      await stabiliser();

      // Étape sélections : la proposition 1 du ticket est cochée, la perso apparaît dans « Sélections perso ».
      expect(norm(q('h1')!.textContent)).toContain('sélections');
      expect(q('app-zone-capture')).toBeNull(); // lecture d'une capture : à la création seulement
      expect(ligne('PSG')!.querySelector<HTMLInputElement>('input')!.checked).toBe(true);
      expect(qa('.match-nom').map((e) => e.textContent)).toContain('Sélections perso');

      ligne('Nul')!.querySelector<HTMLInputElement>('input')!.click(); // retire la perso
      q<HTMLButtonElement>('.tout-basculer')!.click(); // les matchs sont pliés : seul PSG - OM (coché) est ouvert
      harness.detectChanges();
      ligne('Les deux marquent')!.querySelector<HTMLInputElement>('input')!.click(); // ajoute la proposition 3
      harness.detectChanges();
      bouton('+ Sélection perso')!.click();
      harness.detectChanges();
      saisir(q<HTMLInputElement>('input[formcontrolname=match]')!, 'Nice - Metz');
      saisir(q<HTMLInputElement>('input[formcontrolname=marche]')!, 'Buts');
      saisir(q<HTMLInputElement>('input[formcontrolname=choix]')!, 'Plus de 1,5');
      saisir(q<HTMLInputElement>('input[formcontrolname=cote]')!, '1,3');
      bouton('Ajouter')!.click();
      harness.detectChanges();

      bouton('Continuer')!.click();
      await new Promise((resolve) => setTimeout(resolve, 20));
      await stabiliser();
      expect(norm(q('h1')!.textContent)).toContain('saisie');
      expect(qa('.recap-ligne')).toHaveLength(3);

      bouton('Enregistrer')!.click();
      const requete = http.expectOne({ method: 'PUT', url: 'api/tickets/5' });
      expect(requete.request.body.selections).toEqual([
        { id: 50, match: 'PSG - OM', marche: 'Résultat', choix: 'PSG', cote: 1.54, remplacant: false },
        { propositionId: 3, cote: 2, remplacant: false },
        { sport: null, competition: null, match: 'Nice - Metz', marche: 'Buts', choix: 'Plus de 1,5', cote: 1.3, famille: null, remplacant: false },
      ]);
      requete.flush({ ticket: existant(), avertissements: [] });
      await stabiliser();
    });

    it('liste à part les sélections liées dont la proposition n’est pas dans la journée affichée', async () => {
      TestBed.inject(Router).setUpLocationChangeListener();
      const t = existant();
      t.selections[0] = selectionTicket(50, { propositionId: 77, choix: 'Vieux pari', match: 'Ancien - Match', cote: 1.9 });
      await ouvrir({ ticket: t });
      bouton('← Modifier')!.click();
      await stabiliser();

      expect(qa('.match-nom').map((e) => e.textContent)).toContain('Autres sélections du ticket');
      const vieux = ligne('Vieux pari')!;
      expect(vieux.querySelector<HTMLInputElement>('input')!.checked).toBe(true);
      vieux.querySelector<HTMLInputElement>('input')!.click();
      harness.detectChanges();
      expect(ligne('Vieux pari')).toBeUndefined();
    });

    it('désactive « Continuer » quand il ne reste aucune sélection', async () => {
      await ouvrir();
      bouton('← Modifier')!.click();
      await stabiliser();
      ligne('PSG')!.querySelector<HTMLInputElement>('input')!.click();
      ligne('Nul')!.querySelector<HTMLInputElement>('input')!.click();
      harness.detectChanges();
      expect(bouton('Continuer')!.disabled).toBe(true);
    });
  });

  it('signale un ticket introuvable', async () => {
    await harness.navigateByUrl('/historique/9/modifier', EditionTicket);
    TestBed.tick();
    http.expectOne('api/tickets/9').flush({}, { status: 404, statusText: 'Not Found' });
    http.expectOne('api/bankroll/resume').flush(resume());
    http.expectOne('api/categories').flush(CATEGORIES);
    http.expectOne('api/import/dernier').flush(rapportImport());
    await stabiliser();
    expect(norm(q('.bandeau.danger')!.textContent)).toContain('Impossible de charger le ticket');
  });
});
