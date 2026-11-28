import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';

import { Mouvement } from '../core/api';
import { norm } from '../testing/fixtures';
import { Mouvements } from './mouvements';

function mouvement(id: number, surcharge: Partial<Mouvement> = {}): Mouvement {
  return {
    id,
    date: '2026-11-20',
    type: 'DEPOT',
    montant: 50,
    commentaire: null,
    depassementLimite: false,
    motifDepassement: null,
    ...surcharge,
  };
}

const CONFLIT_BUDGET = {
  type: 'depassement-limite',
  title: 'Limite dépassée',
  depassements: [{ type: 'BUDGET_DEPOT', bloquant: true, seuil: 100, valeur: 110 }],
};

describe('Mouvements', () => {
  let http: HttpTestingController;
  let harness: RouterTestingHarness;

  beforeEach(async () => {
    TestBed.configureTestingModule({
      providers: [provideRouter([{ path: 'mouvements', component: Mouvements }]), provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    harness = await RouterTestingHarness.create();
  });

  afterEach(() => http.verify());

  const racine = () => harness.routeNativeElement as HTMLElement;
  const champ = (nom: string) => racine().querySelector<HTMLInputElement>(`[formcontrolname=${nom}]`)!;
  const boutons = () => [...racine().querySelectorAll<HTMLButtonElement>('button')];
  const bouton = (texte: string) => boutons().find((b) => norm(b.textContent).startsWith(texte))!;

  function saisir(el: HTMLInputElement | HTMLTextAreaElement, valeur: string) {
    el.value = valeur;
    el.dispatchEvent(new Event('input', { bubbles: true }));
    harness.detectChanges();
  }

  function choisirType(libelle: string) {
    const puce = [...racine().querySelectorAll<HTMLLabelElement>('label.puce')].find((l) => norm(l.textContent) === libelle)!;
    puce.querySelector<HTMLInputElement>('input')!.click();
    harness.detectChanges();
  }

  async function attendre() {
    await harness.fixture.whenStable();
    harness.detectChanges();
  }

  async function ouvrir(liste: Mouvement[] = []) {
    await harness.navigateByUrl('/mouvements', Mouvements);
    http.expectOne({ method: 'GET', url: 'api/mouvements' }).flush(liste);
    await attendre();
  }

  /** Remplit et valide un dépôt de 30 € (sans réponse : le test décide du résultat). */
  function deposer(montant = '30') {
    saisir(champ('montant'), montant);
    bouton('Enregistrer').click();
    return http.expectOne({ method: 'POST', url: 'api/mouvements' });
  }

  describe('liste', () => {
    it('affiche type, date, commentaire et montant signé selon l’effet sur la bankroll', async () => {
      await ouvrir([
        mouvement(1, { type: 'DEPOT', montant: 50, commentaire: 'Virement' }),
        mouvement(2, { type: 'RETRAIT', montant: 20, date: '2026-11-18' }),
        mouvement(3, { type: 'FREEBET_RECU', montant: 10 }),
        mouvement(4, { type: 'AJUSTEMENT', montant: -5.5 }),
      ]);

      const lignes = [...racine().querySelectorAll('li.mouvement')];
      const texte = (i: number) => norm(lignes[i].textContent);
      expect(texte(0)).toContain('Dépôt');
      expect(texte(0)).toContain('20 nov.');
      expect(texte(0)).toContain('Virement');
      expect(norm(lignes[0].querySelector('.montant')?.textContent)).toBe('+50,00 €');
      expect(lignes[0].querySelector('.montant')!.classList).toContain('positif');
      expect(norm(lignes[1].querySelector('.montant')?.textContent)).toMatch(/^[-−]20,00 €$/);
      expect(lignes[1].querySelector('.montant')!.classList).toContain('negatif');
      expect(texte(2)).toContain('freebet');
      expect(lignes[2].querySelector('.montant')!.classList).not.toContain('positif');
      expect(norm(lignes[3].querySelector('.montant')?.textContent)).toMatch(/^[-−]5,50 €$/);
    });

    it('signale les mouvements enregistrés au-delà du budget, avec leur motif', async () => {
      await ouvrir([mouvement(1, { depassementLimite: true, motifDepassement: 'Recalage du compte' })]);

      const ligne = norm(racine().querySelector('li.mouvement')?.textContent);
      expect(ligne).toContain('dépassement');
      expect(ligne).toContain('Motif : Recalage du compte');
    });

    it('propose de réessayer quand le chargement échoue', async () => {
      await harness.navigateByUrl('/mouvements', Mouvements);
      http.expectOne('api/mouvements').flush('boom', { status: 500, statusText: 'Server Error' });
      await attendre();
      expect(norm(racine().querySelector('.bandeau.danger')?.textContent)).toContain('Impossible de charger les mouvements.');

      bouton('Réessayer').click();
      http.expectOne('api/mouvements').flush([]);
      await attendre();
      expect(racine().querySelector('.bandeau.danger')).toBeNull();
      expect(norm(racine().textContent)).toContain('Aucun mouvement pour le moment.');
    });
  });

  describe('saisie', () => {
    it('enregistre un dépôt (virgule française, date du jour par défaut) puis recharge la liste', async () => {
      await ouvrir();
      expect(bouton('Enregistrer').disabled).toBe(true);
      saisir(champ('commentaire'), '  Virement ');
      const requete = deposer('30,50');

      expect(requete.request.body).toEqual({
        date: champ('date').value,
        type: 'DEPOT',
        montant: 30.5,
        commentaire: 'Virement',
        depassementAccepte: false,
        motifDepassement: null,
      });
      requete.flush(mouvement(9, { montant: 30.5 }), { status: 201, statusText: 'Created' });
      http.expectOne('api/mouvements').flush([mouvement(9, { montant: 30.5 })]);
      await attendre();

      expect(norm(racine().querySelector('.bandeau.succes')?.textContent)).toBe('Mouvement enregistré.');
      expect(champ('montant').value).toBe('');
      expect(racine().querySelectorAll('li.mouvement')).toHaveLength(1);
    });

    it('exige un montant strictement positif, sauf pour un ajustement (signé, non nul)', async () => {
      await ouvrir();
      const enregistrer = () => bouton('Enregistrer');

      for (const invalide of ['0', '-5', 'abc', '']) {
        saisir(champ('montant'), invalide);
        expect(enregistrer().disabled, `dépôt « ${invalide} »`).toBe(true);
      }
      saisir(champ('montant'), '5');
      expect(enregistrer().disabled).toBe(false);

      choisirType('Ajustement');
      saisir(champ('montant'), '-5,50');
      expect(enregistrer().disabled).toBe(false);
      saisir(champ('montant'), '0');
      expect(enregistrer().disabled).toBe(true);

      choisirType('Retrait');
      saisir(champ('montant'), '-5');
      expect(enregistrer().disabled).toBe(true);
    });

    it('envoie un ajustement négatif tel quel', async () => {
      await ouvrir();
      choisirType('Ajustement');
      saisir(champ('montant'), '−12,5');
      bouton('Enregistrer').click();

      expect(http.expectOne('api/mouvements').request.body).toMatchObject({ type: 'AJUSTEMENT', montant: -12.5 });
    });

    it('affiche le détail d’une erreur de validation du serveur', async () => {
      await ouvrir();
      deposer().flush({ detail: 'Le montant doit être strictement positif.' }, { status: 400, statusText: 'Bad Request' });
      await attendre();

      expect(norm(racine().querySelector('.bandeau.danger')?.textContent)).toBe('Le montant doit être strictement positif.');
      expect(racine().querySelector('.bloc-depassement')).toBeNull();
    });
  });

  describe('409 : budget dépôts dépassé', () => {
    async function jusquAuConflit() {
      await ouvrir();
      deposer('30').flush(CONFLIT_BUDGET, { status: 409, statusText: 'Conflict' });
      await attendre();
    }

    it('affiche le bandeau rouge avec le total du mois et le budget, sans rien enregistrer', async () => {
      await jusquAuConflit();

      const bandeau = racine().querySelector('.bloc-depassement')!;
      expect(bandeau.classList).toContain('danger');
      expect(norm(bandeau.textContent)).toContain('Budget dépôts du mois dépassé : 110,00 € déposés ce mois avec ce dépôt pour un budget de 100,00 €.');
      expect(norm(bandeau.textContent)).toContain('Je dépasse volontairement ma limite');
      expect(bouton('Enregistrer').disabled).toBe(true);
      expect(racine().querySelector('textarea')).toBeNull(); // le motif n'apparaît qu'avec la case cochée
      expect(norm(racine().querySelector('.bandeau.succes')?.textContent)).toBe('');
    });

    it('exige la case cochée et un motif, puis renvoie le dépôt avec depassementAccepte', async () => {
      await jusquAuConflit();

      champ('depassementAccepte').click();
      harness.detectChanges();
      expect(bouton('Enregistrer').disabled).toBe(true); // motif obligatoire
      saisir(champ('motifDepassement'), '   ');
      expect(bouton('Enregistrer').disabled).toBe(true);
      saisir(champ('motifDepassement'), '  Recalage du compte ');
      expect(bouton('Enregistrer').disabled).toBe(false);

      bouton('Enregistrer').click();
      const requete = http.expectOne({ method: 'POST', url: 'api/mouvements' });
      expect(requete.request.body).toMatchObject({
        type: 'DEPOT',
        montant: 30,
        depassementAccepte: true,
        motifDepassement: 'Recalage du compte',
      });
      requete.flush(mouvement(9, { depassementLimite: true, motifDepassement: 'Recalage du compte' }), {
        status: 201,
        statusText: 'Created',
      });
      http.expectOne('api/mouvements').flush([mouvement(9, { depassementLimite: true, motifDepassement: 'Recalage du compte' })]);
      await attendre();

      expect(norm(racine().querySelector('.bandeau.succes')?.textContent)).toBe(
        'Mouvement enregistré (dépassement du budget noté).',
      );
      expect(racine().querySelector('.bloc-depassement')).toBeNull();
      expect(champ('depassementAccepte')).toBeNull();
    });

    it('retire le bandeau devenu périmé quand le montant, la date ou le type change', async () => {
      await jusquAuConflit();
      champ('depassementAccepte').click();
      harness.detectChanges();

      saisir(champ('montant'), '10');

      expect(racine().querySelector('.bloc-depassement')).toBeNull();
      expect(bouton('Enregistrer').disabled).toBe(false); // plus de case ni de motif à fournir
      bouton('Enregistrer').click();
      expect(http.expectOne('api/mouvements').request.body).toMatchObject({ depassementAccepte: false, motifDepassement: null });
    });

    it('ne demande jamais de motif pour un autre type de mouvement', async () => {
      await ouvrir();
      choisirType('Retrait');
      saisir(champ('montant'), '20');
      bouton('Enregistrer').click();

      expect(http.expectOne('api/mouvements').request.body).toMatchObject({ type: 'RETRAIT', depassementAccepte: false });
      expect(racine().querySelector('.bloc-depassement')).toBeNull();
    });
  });

  describe('modification et suppression', () => {
    it('recharge le mouvement dans le formulaire et le met à jour (budget revérifié par le serveur)', async () => {
      await ouvrir([mouvement(4, { montant: 40, commentaire: 'Recharge' })]);
      [...racine().querySelectorAll<HTMLButtonElement>('li button')].find((b) => norm(b.textContent) === 'Modifier')!.click();
      harness.detectChanges();

      expect(champ('montant').value).toBe('40');
      expect(champ('commentaire').value).toBe('Recharge');
      expect(norm(racine().querySelector('h2')?.textContent)).toBe('Modifier le mouvement');
      saisir(champ('montant'), '60');
      bouton('Mettre à jour').click();
      const requete = http.expectOne({ method: 'PUT', url: 'api/mouvements/4' });
      expect(requete.request.body).toMatchObject({ type: 'DEPOT', montant: 60, depassementAccepte: false });
      requete.flush(CONFLIT_BUDGET, { status: 409, statusText: 'Conflict' });
      await attendre();

      expect(norm(racine().querySelector('.bloc-depassement')?.textContent)).toContain('Budget dépôts du mois dépassé');
      champ('depassementAccepte').click();
      harness.detectChanges();
      saisir(champ('motifDepassement'), 'Gros match');
      bouton('Mettre à jour').click();
      const accepte = http.expectOne({ method: 'PUT', url: 'api/mouvements/4' });
      expect(accepte.request.body).toMatchObject({ depassementAccepte: true, motifDepassement: 'Gros match' });
      accepte.flush(mouvement(4, { montant: 60, depassementLimite: true, motifDepassement: 'Gros match' }));
      http.expectOne('api/mouvements').flush([]);
      await attendre();
      expect(norm(racine().querySelector('h2')?.textContent)).toBe('Nouveau mouvement');
    });

    it('annule la modification sans rien envoyer', async () => {
      await ouvrir([mouvement(4)]);
      [...racine().querySelectorAll<HTMLButtonElement>('li button')].find((b) => norm(b.textContent) === 'Modifier')!.click();
      harness.detectChanges();
      bouton('Annuler').click();
      harness.detectChanges();

      expect(norm(racine().querySelector('h2')?.textContent)).toBe('Nouveau mouvement');
      expect(champ('montant').value).toBe('');
    });

    it('demande confirmation avant de supprimer', async () => {
      await ouvrir([mouvement(4)]);
      const supprimer = () => [...racine().querySelectorAll<HTMLButtonElement>('li button')].find((b) => norm(b.textContent) === 'Supprimer')!;
      supprimer().click();
      harness.detectChanges();
      expect(norm(racine().querySelector('li.mouvement')?.textContent)).toContain('Supprimer ce mouvement ?');

      bouton('Non').click();
      harness.detectChanges();
      expect(norm(racine().querySelector('li.mouvement')?.textContent)).not.toContain('Supprimer ce mouvement ?');

      supprimer().click();
      harness.detectChanges();
      bouton('Confirmer').click();
      http.expectOne({ method: 'DELETE', url: 'api/mouvements/4' }).flush(null, { status: 204, statusText: 'No Content' });
      http.expectOne('api/mouvements').flush([]);
      await attendre();

      expect(norm(racine().querySelector('.bandeau.succes')?.textContent)).toBe('Mouvement supprimé.');
      expect(racine().querySelectorAll('li.mouvement')).toHaveLength(0);
    });
  });
});
