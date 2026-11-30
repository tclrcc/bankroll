import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';

import { PropositionsParMatch, ResumeConfigure } from '../core/api';
import { Toast } from '../core/toast';
import { CATEGORIES, groupe, norm, proposition, propositionsDuJour, rapportImport, resume, selectionTicket, ticket } from '../testing/fixtures';
import { NouveauTicket } from './nouveau-ticket';

@Component({ template: 'accueil' })
class AccueilBidon {}

describe('Nouveau ticket', () => {
  let http: HttpTestingController;
  let harness: RouterTestingHarness;
  /** Taps effectués sur cet écran (hors tap sur « + Ticket » de l'accueil). */
  let taps: number;

  beforeEach(async () => {
    taps = 0;
    localStorage.clear();
    TestBed.configureTestingModule({
      providers: [
        provideRouter([
          { path: 'nouveau-ticket', component: NouveauTicket },
          { path: '', component: AccueilBidon },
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

  async function ouvrir(
    options: {
      uniteDuMois?: number;
      dernier?: ReturnType<typeof rapportImport> | null;
      resume?: Partial<ResumeConfigure>;
      propositions?: PropositionsParMatch[];
    } = {},
  ) {
    await harness.navigateByUrl('/nouveau-ticket', NouveauTicket);
    TestBed.tick();
    http.expectOne('api/propositions').flush(options.propositions ?? propositionsDuJour());
    http.expectOne('api/bankroll/resume').flush(resume({ uniteDuMois: options.uniteDuMois ?? 5, ...options.resume }));
    http.expectOne('api/categories?actives=true').flush(CATEGORIES);
    http.expectOne('api/import/dernier').flush(options.dernier === undefined ? rapportImport() : options.dernier);
    await harness.fixture.whenStable();
    harness.detectChanges();
  }

  /** Liste dépliée sans compter de tap : les tests qui ne portent pas sur les plis partent de cet état. */
  async function ouvrirDeplie(options: Parameters<typeof ouvrir>[0] = {}) {
    await ouvrir(options);
    q<HTMLButtonElement>('.tout-basculer')!.click();
    harness.detectChanges();
  }

  /** Un tap = un clic sur un élément interactif. */
  async function taper(element: HTMLElement | null | undefined): Promise<void> {
    expect(element, 'élément à toucher introuvable').toBeTruthy();
    taps += 1;
    element!.click();
    await harness.fixture.whenStable(); // navigation entre étapes
    harness.detectChanges();
  }

  function saisir(element: HTMLInputElement | HTMLTextAreaElement, valeur: string): void {
    element.value = valeur;
    element.dispatchEvent(new Event('input', { bubbles: true }));
    harness.detectChanges();
  }


  /** Réponse à la recherche du dernier ticket de la catégorie (émise à l'arrivée sur l'étape 2 ou au changement). */
  async function repondreDernierTicket(categorieId: number, mise: number | null) {
    const requete = http.expectOne(
      (r) => r.method === 'GET' && r.url === 'api/tickets' && r.params.get('categorieId') === String(categorieId),
    );
    expect(requete.request.params.get('taille')).toBe('1');
    expect(requete.request.params.get('freebet')).toBe('false'); // les tickets freebet n'orientent pas la mise par défaut
    requete.flush({
      contenu: mise === null ? [] : [ticket(7, [selectionTicket(1)], { mise })],
      page: 0,
      taille: 1,
      total: mise === null ? 0 : 1,
      totalPages: mise === null ? 0 : 1,
    });
    await harness.fixture.whenStable();
    harness.detectChanges();
  }

  /** « Continuer » vers l'étape 2, puis réponse à la recherche de la dernière mise de la catégorie. */
  async function continuer(categorieId = 1, derniereMise: number | null = null) {
    await taper(bouton('Continuer'));
    await repondreDernierTicket(categorieId, derniereMise);
  }

  /** Retour à l'étape 1 par la flèche (historique du navigateur : asynchrone). */
  async function retourEtape1() {
    await taper(bouton('← Modifier'));
    await new Promise((resolve) => setTimeout(resolve, 20));
    await harness.fixture.whenStable();
    harness.detectChanges();
  }

  const champMise = () => q<HTMLInputElement>('input[formcontrolname=mise]')!;
  const champCote = () => q<HTMLInputElement>('input[formcontrolname=coteFinale]')!;
  function choisirCategorie(indice: number) {
    const select = q<HTMLSelectElement>('select')!;
    select.value = select.options[indice].value;
    select.dispatchEvent(new Event('change', { bubbles: true }));
    harness.detectChanges();
  }

  const ligne = (texte: string) => qa<HTMLLabelElement>('label.prop').find((l) => l.textContent?.includes(texte));
  const case$ = (texte: string) => ligne(texte)?.querySelector<HTMLInputElement>('input[type=checkbox]');
  const bouton = (texte: string) => qa<HTMLButtonElement>('button').find((b) => norm(b.textContent).startsWith(texte));

  describe('étape 1 : propositions', () => {
    it('groupe les propositions par match avec statut, niveau, marché, choix et cote', async () => {
      await ouvrirDeplie();

      expect(qa('.match-nom').map((e) => e.textContent)).toEqual(['PSG - OM', 'Lyon - Nice', 'Gojo - Humbert']);
      const psg = ligne('PSG')!;
      expect(norm(psg.textContent)).toContain('Résultat');
      expect(norm(psg.textContent)).toContain('Principal');
      expect(norm(psg.textContent)).toContain('✅');
      expect(psg.querySelector('.prop-cote')?.textContent).toBe('1,54');
    });

    it('masque les propositions retirées, avec une bascule pour les afficher', async () => {
      await ouvrirDeplie();
      expect(ligne('Score 2-1')).toBeUndefined();

      await taper(q<HTMLInputElement>('.bascule input'));
      expect(ligne('Score 2-1')).toBeTruthy();
      expect(ligne('Score 2-1')!.classList).toContain('retiree');

      await taper(q<HTMLInputElement>('.bascule input'));
      expect(ligne('Score 2-1')).toBeUndefined();
    });

    it('filtre par sport', async () => {
      await ouvrirDeplie();
      await taper(bouton('Tennis'));
      expect(qa('.match-nom').map((e) => e.textContent)).toEqual(['Gojo - Humbert']);
      await taper(bouton('Tous'));
      expect(qa('.match-nom')).toHaveLength(3);
    });

    it('désactive « Continuer » sans sélection, puis affiche le compte et la cote du combiné', async () => {
      await ouvrirDeplie();
      expect(bouton('Continuer')!.disabled).toBe(true);

      await taper(case$('PSG'));
      await taper(case$('Plus de 2,5 buts'));
      expect(norm(q('.barre-bas')?.textContent)).toContain('2 sélections');
      expect(norm(q('.barre-bas')?.textContent)).toContain('Cote 2,31'); // 1,54 × 1,50 = 2,31
      expect(bouton('Continuer')!.disabled).toBe(false);

      await taper(case$('PSG'));
      expect(norm(q('.barre-bas')?.textContent)).toContain('1 sélection');
    });

    it('ajoute une sélection perso avec autocomplétion des matchs du jour', async () => {
      await ouvrirDeplie();
      await taper(bouton('+ Sélection perso'));

      const options = qa<HTMLOptionElement>('datalist option').map((o) => o.value);
      expect(options).toEqual(['PSG - OM', 'Lyon - Nice', 'Gojo - Humbert']);

      saisir(q<HTMLInputElement>('input[formcontrolname=match]')!, 'psg - om');
      saisir(q<HTMLInputElement>('input[formcontrolname=marche]')!, 'Les deux marquent');
      saisir(q<HTMLInputElement>('input[formcontrolname=choix]')!, 'Oui');
      saisir(q<HTMLInputElement>('input[formcontrolname=cote]')!, '1,85');
      await taper(bouton('Ajouter'));

      expect(norm(q('.barre-bas')?.textContent)).toContain('1 sélection');
      expect(norm(q('.barre-bas')?.textContent)).toContain('Cote 1,85');
      expect(qa('.match-nom').map((e) => e.textContent)).toContain('Sélections perso');
    });

    it('refuse une sélection perso incomplète ou à cote < 1,01', async () => {
      await ouvrirDeplie();
      await taper(bouton('+ Sélection perso'));
      saisir(q<HTMLInputElement>('input[formcontrolname=match]')!, 'Brest - Lens');
      saisir(q<HTMLInputElement>('input[formcontrolname=marche]')!, 'Résultat');
      saisir(q<HTMLInputElement>('input[formcontrolname=choix]')!, 'Nul');
      saisir(q<HTMLInputElement>('input[formcontrolname=cote]')!, '1');
      expect(bouton('Ajouter')!.disabled).toBe(true);
      saisir(q<HTMLInputElement>('input[formcontrolname=cote]')!, '3,2');
      expect(bouton('Ajouter')!.disabled).toBe(false);
    });
  });

  describe('étape 1 : matchs pliés, terminés et déjà joués', () => {
    const enteteMatch = (nom: string) => qa<HTMLButtonElement>('.match-entete').find((b) => norm(b.textContent).includes(nom));
    const coches = () => qa<HTMLInputElement>('label.prop input:checked');

    it('plie tous les matchs par défaut avec match, compétition, nombre de propositions et de cochées', async () => {
      await ouvrir();

      expect(qa('label.prop')).toHaveLength(0);
      const psg = norm(enteteMatch('PSG - OM')!.textContent);
      expect(psg).toContain('Football · Ligue 1');
      expect(psg).toContain('2 propositions'); // la retirée est masquée
      expect(psg).not.toContain('cochée');
      expect(norm(enteteMatch('Lyon - Nice')!.textContent)).toContain('1 proposition');
      expect(enteteMatch('PSG - OM')!.getAttribute('aria-expanded')).toBe('false');
    });

    it('une flèche déplie un match, et le replie', async () => {
      await ouvrir();

      await taper(enteteMatch('Lyon - Nice'));
      expect(qa('label.prop')).toHaveLength(1);
      expect(enteteMatch('Lyon - Nice')!.getAttribute('aria-expanded')).toBe('true');

      await taper(enteteMatch('Lyon - Nice'));
      expect(qa('label.prop')).toHaveLength(0);
    });

    it('« Tout déplier / Tout replier » agit sur tous les matchs', async () => {
      await ouvrir();

      await taper(bouton('Tout déplier'));
      expect(qa('label.prop')).toHaveLength(4); // la retirée reste masquée
      expect(bouton('Tout replier')).toBeTruthy();

      await taper(bouton('Tout replier'));
      expect(qa('label.prop')).toHaveLength(0);
      expect(bouton('Tout déplier')).toBeTruthy();
    });

    it('un match reste déplié tant qu’une de ses propositions est cochée, et le compte', async () => {
      await ouvrir();
      await taper(enteteMatch('PSG - OM'));
      await taper(case$('PSG'));
      expect(norm(enteteMatch('PSG - OM')!.textContent)).toContain('1 cochée');

      await taper(bouton('Tout déplier'));
      await taper(bouton('Tout replier'));
      expect(qa('label.prop')).toHaveLength(2); // PSG - OM reste ouvert (2 propositions visibles), les autres sont repliés
      expect(coches()).toHaveLength(1);

      await taper(enteteMatch('PSG - OM')); // sans effet : une proposition est cochée
      expect(qa('label.prop').length).toBeGreaterThan(0);

      await taper(case$('PSG')); // décochée : le match reste ouvert tel que Tony l'a laissé
      expect(norm(enteteMatch('PSG - OM')!.textContent)).not.toContain('cochée');
    });

    it('range les matchs dont toutes les propositions ont un résultat dans « Matchs terminés (n) », replié', async () => {
      const termine = groupe('Lecce - Atalanta', [
        proposition(10, { choix: 'Krstovic', resultat: 'GAGNE', famille: 'Buteur' }),
        proposition(11, { choix: 'Moins de 3,5 buts', resultat: 'PERDU' }),
      ]);
      const partiel = groupe('Milan - Inter', [proposition(12, { resultat: 'REMBOURSE' }), proposition(13)]);
      await ouvrir({ propositions: [termine, partiel] });

      expect(qa('.match-entete').map((b) => norm(b.textContent))).toEqual([expect.stringContaining('Milan - Inter')]);
      expect(q('.termines-entete')!.textContent).toContain('Matchs terminés (1)');
      expect(q('.termines-entete')!.getAttribute('aria-expanded')).toBe('false');
      expect(enteteMatch('Lecce - Atalanta')).toBeUndefined(); // replié : le match n'est pas encore dans le DOM

      await taper(q('.termines-entete'));
      expect(enteteMatch('Lecce - Atalanta')).toBeTruthy();
      // La section est après les matchs à jouer.
      const ordre = qa('.match-entete').map((b) => norm(b.textContent));
      expect(ordre[0]).toContain('Milan - Inter');
      expect(ordre[1]).toContain('Lecce - Atalanta');
    });

    it('« Tout déplier » ouvre aussi la section des matchs terminés', async () => {
      const termine = groupe('Lecce - Atalanta', [proposition(10, { resultat: 'GAGNE' })]);
      await ouvrir({ propositions: [termine, groupe('Milan - Inter', [proposition(13)])] });

      await taper(bouton('Tout déplier'));
      expect(qa('label.prop')).toHaveLength(2);
      await taper(bouton('Tout replier'));
      expect(qa('label.prop')).toHaveLength(0);
      expect(q('.termines-entete')!.getAttribute('aria-expanded')).toBe('false');
    });

    it('la section des matchs terminés reste ouverte tant qu’une de ses propositions est cochée', async () => {
      const termine = groupe('Lecce - Atalanta', [proposition(10, { resultat: 'GAGNE', choix: 'Krstovic' })]);
      await ouvrir({ propositions: [termine] });
      await taper(q('.termines-entete'));
      await taper(enteteMatch('Lecce - Atalanta'));
      await taper(case$('Krstovic'));
      await taper(bouton('Tout replier'));

      expect(q('.termines-entete')!.getAttribute('aria-expanded')).toBe('true');
      expect(case$('Krstovic')?.checked).toBe(true);
    });

    it('marque « Jouée ×n » une proposition déjà dans des tickets, grisée mais toujours cochable', async () => {
      const g = groupe('PSG - OM', [
        proposition(1, { choix: 'PSG', nbTicketsJoues: 2 }),
        proposition(2, { choix: 'Les deux marquent', marche: 'Buts', nbTicketsJoues: 0 }),
      ]);
      await ouvrir({ propositions: [g] });
      await taper(bouton('Tout déplier'));

      expect(norm(ligne('PSG')!.textContent)).toContain('Jouée ×2');
      expect(ligne('PSG')!.classList).toContain('jouee');
      expect(norm(ligne('Les deux marquent')!.textContent)).not.toContain('Jouée');
      expect(ligne('Les deux marquent')!.classList).not.toContain('jouee');

      await taper(case$('PSG'));
      expect(case$('PSG')!.checked).toBe(true);
      expect(norm(q('.barre-bas')?.textContent)).toContain('1 sélection');
    });
  });

  describe('synchronisation du journal', () => {
    it('affiche « Journal synchronisé il y a X min »', async () => {
      await ouvrirDeplie({ dernier: rapportImport({ date: new Date(Date.now() - 4 * 60_000).toISOString() }) });
      expect(norm(q('.synchro-texte')?.textContent)).toBe('Journal synchronisé il y a 4 min');
    });

    it('indique qu’aucune synchronisation n’a eu lieu (204)', async () => {
      await ouvrirDeplie({ dernier: null });
      expect(norm(q('.synchro-texte')?.textContent)).toBe('Journal jamais synchronisé');
    });

    it('synchronise puis recharge les propositions et le dernier import', async () => {
      await ouvrirDeplie();
      await taper(bouton('Synchroniser'));
      http.expectOne({ method: 'POST', url: 'api/import/journal' }).flush(rapportImport({ creees: 3, misesAJour: 1 }));
      TestBed.tick();
      http.expectOne('api/propositions').flush(propositionsDuJour());
      http.expectOne('api/import/dernier').flush(rapportImport());
      await harness.fixture.whenStable();
      harness.detectChanges();

      expect(norm(q('.bandeau')?.textContent)).toBe('Synchronisé : 3 nouvelle(s), 1 mise(s) à jour.');
    });

    it('garde la sélection en cours pendant le rechargement', async () => {
      await ouvrirDeplie();
      await taper(case$('PSG'));
      await taper(bouton('Synchroniser'));
      http.expectOne('api/import/journal').flush(rapportImport());
      TestBed.tick();
      http.expectOne('api/propositions').flush(propositionsDuJour());
      http.expectOne('api/import/dernier').flush(rapportImport());
      await harness.fixture.whenStable();
      harness.detectChanges();

      expect(case$('PSG')?.checked).toBe(true);
    });

    it('explique le 409 « déjà en cours »', async () => {
      await ouvrirDeplie();
      await taper(bouton('Synchroniser'));
      http
        .expectOne('api/import/journal')
        .flush({ type: 'import-en-cours', detail: 'Un import du journal est déjà en cours' }, { status: 409, statusText: 'Conflict' });
      TestBed.tick();
      http.expectOne('api/propositions').flush(propositionsDuJour());
      http.expectOne('api/import/dernier').flush(rapportImport());
      await harness.fixture.whenStable();
      harness.detectChanges();

      expect(norm(q('.bandeau')?.textContent)).toContain('déjà en cours');
      expect(bouton('Synchroniser')!.disabled).toBe(false);
    });

    it('explique le 502 (Google Sheets injoignable)', async () => {
      await ouvrirDeplie();
      await taper(bouton('Synchroniser'));
      http
        .expectOne('api/import/journal')
        .flush({ type: 'service-externe', detail: 'Lecture du journal impossible' }, { status: 502, statusText: 'Bad Gateway' });
      TestBed.tick();
      http.expectOne('api/propositions').flush(propositionsDuJour());
      http.expectOne('api/import/dernier').flush(rapportImport({ succes: false, erreur: 'boom' }));
      await harness.fixture.whenStable();
      harness.detectChanges();

      expect(norm(q('.bandeau')?.textContent)).toContain('Google Sheets est injoignable');
      expect(q('.bandeau')?.classList).toContain('danger');
      expect(norm(q('.synchro-texte')?.textContent)).toContain('en échec');
    });
  });

  describe('scénario : combiné de 3 propositions', () => {
    it('s’enregistre en 6 taps sur l’écran (7 avec « + Ticket » de l’accueil), sans rien saisir', async () => {
      await ouvrir();

      // Étape 1 : « Tout déplier » (matchs pliés par défaut), puis 3 cases.
      await taper(bouton('Tout déplier'));
      await taper(case$('PSG'));
      await taper(case$('Plus de 2,5 buts'));
      await taper(case$('Les deux marquent'));
      expect(norm(q('.barre-bas')?.textContent)).toContain('Cote 4,62'); // 1,54 × 1,50 × 2,00

      // Étape 2 : tout est pré-rempli.
      await continuer();
      expect(q<HTMLInputElement>('input[formcontrolname=coteFinale]')!.value).toBe('4,62');
      expect(q<HTMLInputElement>('input[formcontrolname=mise]')!.value).toBe('5'); // 1 unité
      expect(q<HTMLSelectElement>('select')!.selectedOptions[0].textContent).toBe('Confiance');

      await taper(bouton('Enregistrer'));
      const requete = http.expectOne({ method: 'POST', url: 'api/tickets' });
      expect(requete.request.body).toEqual({
        categorieId: 1,
        mise: 5,
        freebet: false,
        coteFinale: 4.62,
        boost: false,
        ressenti: null,
        note: null,
        depassementAccepte: false,
        motifDepassement: null,
        selections: [
          { propositionId: 1, cote: 1.54, remplacant: false },
          { propositionId: 2, cote: 1.5, remplacant: false },
          { propositionId: 3, cote: 2, remplacant: false },
        ],
      });
      requete.flush({ ticket: { mise: 5 }, avertissements: [] });
      await harness.fixture.whenStable();

      expect(taps).toBe(6);
      expect(TestBed.inject(Router).url).toBe('/');
      expect(TestBed.inject(Toast).message()?.texte).toBe('Ticket enregistré');
    });

    it('utilise le raccourci de mise choisi, la cote éditée et la catégorie / le ressenti / la note', async () => {
      await ouvrirDeplie();
      await taper(case$('PSG'));
      await taper(case$('Les deux marquent'));
      await continuer();

      await taper(bouton('2 u'));
      expect(q<HTMLInputElement>('input[formcontrolname=mise]')!.value).toBe('10');
      saisir(q<HTMLInputElement>('input[formcontrolname=coteFinale]')!, '3,00');
      expect(norm(q('.aide')?.textContent)).toContain('Produit des cotes : 3,08');
      await taper(bouton('Recalculer'));
      expect(q<HTMLInputElement>('input[formcontrolname=coteFinale]')!.value).toBe('3,08');
      saisir(q<HTMLInputElement>('input[formcontrolname=coteFinale]')!, '3,10');

      const categorie = q<HTMLSelectElement>('select')!;
      categorie.value = categorie.options[1].value;
      categorie.dispatchEvent(new Event('change', { bubbles: true }));
      http.expectNone((r) => r.url === 'api/tickets' && r.method === 'GET'); // mise choisie à la main : pas de recherche
      await taper(bouton('Suivi'));
      await taper(q<HTMLInputElement>('input[formcontrolname=freebet]'));
      saisir(q<HTMLTextAreaElement>('textarea[formcontrolname=note]')!, 'Match clé');
      await taper(bouton('Enregistrer'));

      const requete = http.expectOne('api/tickets');
      expect(requete.request.body).toMatchObject({
        categorieId: 2,
        mise: 10,
        freebet: true,
        coteFinale: 3.1,
        ressenti: 'SUIVI_ANALYSE',
        note: 'Match clé',
      });
      requete.flush({ ticket: { mise: 10 }, avertissements: [] });
    });

    it('reprend la dernière catégorie utilisée', async () => {
      localStorage.setItem('bankroll.derniereCategorie', '2');
      await ouvrirDeplie();
      await taper(case$('PSG'));
      await continuer(2);
      expect(q<HTMLSelectElement>('select')!.selectedOptions[0].textContent).toBe('Fun');

      await taper(bouton('Enregistrer'));
      http.expectOne('api/tickets').flush({ ticket: { mise: 5 }, avertissements: [] });
      expect(localStorage.getItem('bankroll.derniereCategorie')).toBe('2');
    });

    it('le bouton retour ramène à l’étape 1 en gardant les sélections', async () => {
      TestBed.inject(Router).setUpLocationChangeListener(); // le harnais ne l'installe pas : sans lui, l'historique est muet
      await ouvrirDeplie();
      await taper(case$('PSG'));
      await continuer();
      expect(q('app-etape-mise')).toBeTruthy();

      await taper(bouton('← Modifier'));
      await new Promise((resolve) => setTimeout(resolve, 20)); // retour d'historique asynchrone
      await harness.fixture.whenStable();
      harness.detectChanges();
      expect(q('app-etape-propositions')).toBeTruthy();
      expect(case$('PSG')?.checked).toBe(true);
    });
  });

  describe('étape 2 : raccourcis de mise', () => {
    it('propose 0,25 u · 0,5 u · 1 u · 2 u · 5 € · 10 €', async () => {
      await ouvrirDeplie();
      await taper(case$('PSG'));
      await continuer();

      expect(qa('.puces[aria-label="Raccourcis de mise"] .puce').map((b) => norm(b.textContent).split(' ').slice(0, 2).join(' '))).toEqual([
        '0,25 u',
        '0,5 u',
        '1 u',
        '2 u',
        '5 €',
        '10 €',
      ]);
    });

    it('arrondit au centime HALF_UP (unité 5,50 € : 0,25 u = 1,375 → 1,38 €)', async () => {
      await ouvrirDeplie({ uniteDuMois: 5.5 });
      await taper(case$('PSG'));
      await continuer();

      await taper(bouton('0,25 u'));
      expect(champMise().value).toBe('1,38');
      await taper(bouton('0,5 u'));
      expect(champMise().value).toBe('2,75');
      await taper(bouton('1 u'));
      expect(champMise().value).toBe('5,5');
    });

    it('la mise par défaut reste 1 unité', async () => {
      await ouvrirDeplie({ uniteDuMois: 5.5 });
      await taper(case$('PSG'));
      await continuer();
      expect(champMise().value).toBe('5,5');
    });
  });

  describe('étape 2 : cote prise par sélection', () => {
    const champsCote = () => qa<HTMLInputElement>('input.recap-cote');

    const krstovic = () =>
      groupe('Lecce - Atalanta', [
        proposition(10, { choix: 'Nikola Krstovic', marche: 'Buteur', cote: 1.83, famille: 'Buteur' }),
        proposition(11, { choix: 'Plus de 2,5 buts', marche: 'Buts du match', cote: 1.9, famille: 'Buts du match' }),
      ]);

    it('affiche chaque sélection avec sa cote éditable, pré-remplie avec la cote du journal', async () => {
      await ouvrirDeplie();
      await taper(case$('PSG'));
      await taper(case$('Les deux marquent'));
      await continuer();

      expect(champsCote().map((c) => c.value)).toEqual(['1,54', '2']);
      expect(champsCote()[0].getAttribute('aria-label')).toBe('Cote prise pour PSG');
    });

    it('combiné : la cote finale pré-remplie se recalcule depuis les cotes prises', async () => {
      await ouvrirDeplie();
      await taper(case$('PSG'));
      await taper(case$('Les deux marquent'));
      await continuer();
      expect(champCote().value).toBe('3,08'); // 1,54 × 2,00

      saisir(champsCote()[0], '1,40');
      expect(champCote().value).toBe('2,8'); // 1,40 × 2,00
      expect(norm(q('.aide')?.textContent)).toContain('Produit des cotes : 2,80');
      expect(norm(q('.recap-ligne')?.textContent)).toContain('Cote du journal : 1,54');
    });

    it('combiné : n’écrase jamais une cote finale saisie à la main', async () => {
      await ouvrirDeplie();
      await taper(case$('PSG'));
      await taper(case$('Les deux marquent'));
      await continuer();

      saisir(champCote(), '3,10');
      saisir(champsCote()[0], '1,40');

      expect(champCote().value).toBe('3,10');
      expect(norm(q('.aide')?.textContent)).toContain('Produit des cotes : 2,80');
      await taper(bouton('Recalculer'));
      expect(champCote().value).toBe('2,8');
    });

    it('simple : cote de la sélection et cote finale sont synchronisées dans les deux sens', async () => {
      await ouvrirDeplie();
      await taper(case$('PSG'));
      await continuer();
      expect(champsCote()[0].value).toBe('1,54');
      expect(champCote().value).toBe('1,54');

      saisir(champsCote()[0], '1,60');
      expect(champCote().value).toBe('1,6');

      saisir(champCote(), '1,72');
      expect(champsCote()[0].value).toBe('1,72');
    });

    it('simple édité depuis la cote finale : la cote de la sélection suit même après une cote finale manuelle', async () => {
      await ouvrirDeplie();
      await taper(case$('PSG'));
      await continuer();

      saisir(champCote(), '1,72');
      saisir(champsCote()[0], '1,65');

      expect(champCote().value).toBe('1,65');
    });

    it('bloque l’enregistrement avec une cote de sélection invalide, sans toucher à la cote finale', async () => {
      await ouvrirDeplie();
      await taper(case$('PSG'));
      await taper(case$('Les deux marquent'));
      await continuer();

      saisir(champsCote()[0], '1');
      expect(norm(q('.erreur')?.textContent)).toBe('Cote d’au moins 1,01.'.replace('’', "'"));
      expect(bouton('Enregistrer')!.disabled).toBe(true);
      expect(champCote().value).toBe('3,08');

      saisir(champsCote()[0], '1,50');
      expect(bouton('Enregistrer')!.disabled).toBe(false);
    });

    it('cas Krstovic : cote proposée 1,83, prise 1,72, simple « ou son remplaçant » envoyé avec la cote réelle', async () => {
      await ouvrirDeplie({ propositions: [krstovic()] });
      await taper(case$('Krstovic'));
      await continuer();
      expect(champsCote()[0].value).toBe('1,83');

      await taper(bouton('+ remplaçant'));
      saisir(champsCote()[0], '1,72');
      expect(champCote().value).toBe('1,72');
      saisir(champMise(), '0,50');
      await taper(bouton('Enregistrer'));

      const requete = http.expectOne({ method: 'POST', url: 'api/tickets' });
      expect(requete.request.body).toMatchObject({
        mise: 0.5,
        coteFinale: 1.72,
        selections: [{ propositionId: 10, cote: 1.72, remplacant: true }],
      });
      requete.flush({ ticket: { mise: 0.5 }, avertissements: [] });
    });
  });

  describe('étape 2 : variante « + remplaçant »', () => {
    const champsCote = () => qa<HTMLInputElement>('input.recap-cote');
    const joueurs = () =>
      groupe('Lecce - Atalanta', [
        proposition(10, { choix: 'Nikola Krstovic', marche: 'Buteur', cote: 1.83, famille: 'Buteur' }),
        proposition(11, { choix: 'Lookman', marche: 'Décisif', cote: 3.2, famille: 'Décisif' }),
        proposition(12, { choix: 'Plus de 2,5 buts', marche: 'Buts du match', cote: 1.9, famille: 'Buts du match' }),
      ]);

    it('n’est proposée que pour les familles Buteur et Décisif', async () => {
      await ouvrirDeplie({ propositions: [joueurs()] });
      await taper(case$('Krstovic'));
      await taper(case$('Lookman'));
      await taper(case$('Plus de 2,5 buts'));
      await continuer();

      expect(qa('.remplacant')).toHaveLength(2);
    });

    it('ajoute « (ou son remplaçant) » au choix et met le focus sur la cote', async () => {
      await ouvrirDeplie({ propositions: [joueurs()] });
      await taper(case$('Krstovic'));
      await continuer();

      const puce = bouton('+ remplaçant')!;
      expect(puce.getAttribute('aria-pressed')).toBe('false');
      await taper(puce);

      expect(norm(q('.recap-texte b')?.textContent)).toBe('Nikola Krstovic (ou son remplaçant)');
      expect(bouton('+ remplaçant')!.getAttribute('aria-pressed')).toBe('true');
      expect(document.activeElement).toBe(champsCote()[0]);
    });

    it('se désactive : le choix retrouve son libellé et le drapeau est retiré de la requête', async () => {
      await ouvrirDeplie({ propositions: [joueurs()] });
      await taper(case$('Lookman'));
      await continuer();

      await taper(bouton('+ remplaçant'));
      await taper(bouton('+ remplaçant'));
      expect(norm(q('.recap-texte b')?.textContent)).toBe('Lookman');

      await taper(bouton('Enregistrer'));
      const requete = http.expectOne({ method: 'POST', url: 'api/tickets' });
      expect(requete.request.body.selections).toEqual([{ propositionId: 11, cote: 3.2, remplacant: false }]);
      requete.flush({ ticket: { mise: 5 }, avertissements: [] });
    });

    it('n’est pas proposée pour une sélection perso', async () => {
      await ouvrirDeplie();
      await taper(bouton('+ Sélection perso'));
      saisir(q<HTMLInputElement>('input[formcontrolname=match]')!, 'Brest - Lens');
      saisir(q<HTMLInputElement>('input[formcontrolname=marche]')!, 'Buteur');
      saisir(q<HTMLInputElement>('input[formcontrolname=choix]')!, 'Un joueur');
      saisir(q<HTMLInputElement>('input[formcontrolname=cote]')!, '3,2');
      await taper(bouton('Ajouter'));
      await continuer();

      expect(qa('.remplacant')).toHaveLength(0);
    });
  });

  describe('étape 2 : mise par défaut selon la catégorie', () => {
    it('propose la dernière mise utilisée dans la catégorie sélectionnée', async () => {
      await ouvrirDeplie({ uniteDuMois: 5 });
      await taper(case$('PSG'));
      await continuer(1, 12);

      expect(champMise().value).toBe('12');
      await taper(bouton('Enregistrer'));
      expect(http.expectOne('api/tickets').request.body).toMatchObject({ categorieId: 1, mise: 12 });
    });

    it('retombe sur 1 unité quand la catégorie n’a encore aucun ticket', async () => {
      await ouvrirDeplie({ uniteDuMois: 5.5 });
      await taper(case$('PSG'));
      await continuer(1, null);

      expect(champMise().value).toBe('5,5');
    });

    it('retombe sur 1 unité si la recherche du dernier ticket échoue', async () => {
      await ouvrirDeplie();
      await taper(case$('PSG'));
      await taper(bouton('Continuer'));
      http.expectOne((r) => r.url === 'api/tickets').flush('boom', { status: 500, statusText: 'Server Error' });
      await harness.fixture.whenStable();
      harness.detectChanges();

      expect(champMise().value).toBe('5');
    });

    it('suit la catégorie choisie tant que la mise n’a pas été modifiée à la main', async () => {
      await ouvrirDeplie();
      await taper(case$('PSG'));
      await continuer(1, 12);
      expect(champMise().value).toBe('12');

      choisirCategorie(1);
      await repondreDernierTicket(2, 8);
      expect(champMise().value).toBe('8');

      choisirCategorie(0);
      await repondreDernierTicket(1, null);
      expect(champMise().value).toBe('5');
    });

    it('ne touche plus à la mise une fois saisie à la main', async () => {
      await ouvrirDeplie();
      await taper(case$('PSG'));
      await continuer(1, 12);

      saisir(champMise(), '7');
      choisirCategorie(1);
      http.expectNone((r) => r.url === 'api/tickets' && r.method === 'GET');
      expect(champMise().value).toBe('7');
    });

    it('considère un raccourci de mise comme une mise choisie à la main', async () => {
      await ouvrirDeplie();
      await taper(case$('PSG'));
      await continuer(1, 12);

      await taper(bouton('2 u'));
      choisirCategorie(1);
      http.expectNone((r) => r.url === 'api/tickets' && r.method === 'GET');
      expect(champMise().value).toBe('10');
    });

    it('ignore la réponse tardive si la mise est saisie avant son arrivée', async () => {
      await ouvrirDeplie();
      await taper(case$('PSG'));
      await taper(bouton('Continuer'));
      const requete = http.expectOne((r) => r.url === 'api/tickets' && r.method === 'GET');
      saisir(champMise(), '7');
      requete.flush({ contenu: [ticket(7, [selectionTicket(1)], { mise: 12 })], page: 0, taille: 1, total: 1, totalPages: 1 });
      await harness.fixture.whenStable();
      harness.detectChanges();

      expect(champMise().value).toBe('7');
    });
  });

  describe('retour de l’étape 2 à l’étape 1', () => {
    beforeEach(() => TestBed.inject(Router).setUpLocationChangeListener()); // sans lui, l'historique est muet

    it('conserve mise, catégorie, freebet, boost, ressenti et note', async () => {
      await ouvrirDeplie();
      await taper(case$('PSG'));
      await continuer(1, 12);
      choisirCategorie(1);
      await repondreDernierTicket(2, 8); // mise suivant la catégorie : 8
      saisir(champMise(), '7,5');
      await taper(bouton('Suivi'));
      await taper(q<HTMLInputElement>('input[formcontrolname=freebet]'));
      await taper(q<HTMLInputElement>('input[formcontrolname=boost]'));
      saisir(q<HTMLTextAreaElement>('textarea[formcontrolname=note]')!, 'Match clé');

      await retourEtape1();
      expect(q('app-etape-propositions')).toBeTruthy();
      await taper(bouton('Continuer')); // aucune nouvelle recherche : la catégorie n'a pas changé

      expect(champMise().value).toBe('7,5');
      expect(q<HTMLSelectElement>('select')!.selectedOptions[0].textContent).toBe('Fun');
      expect(q<HTMLInputElement>('input[formcontrolname=freebet]')!.checked).toBe(true);
      expect(q<HTMLInputElement>('input[formcontrolname=boost]')!.checked).toBe(true);
      expect(bouton('Suivi')!.classList).toContain('actif');
      expect(q<HTMLTextAreaElement>('textarea[formcontrolname=note]')!.value).toBe('Match clé');
    });

    it('recalcule la cote pré-remplie quand les sélections changent et qu’elle n’a pas été saisie', async () => {
      await ouvrirDeplie();
      await taper(case$('PSG'));
      await continuer();
      expect(champCote().value).toBe('1,54');

      await retourEtape1();
      await taper(case$('Plus de 2,5 buts')); // 1,54 × 1,50
      await taper(bouton('Continuer'));

      expect(champCote().value).toBe('2,31');
    });

    it('garde la cote saisie à la main, même si les sélections changent', async () => {
      await ouvrirDeplie();
      await taper(case$('PSG'));
      await continuer();
      saisir(champCote(), '1,80');

      await retourEtape1();
      await taper(case$('Plus de 2,5 buts'));
      await taper(bouton('Continuer'));

      expect(champCote().value).toBe('1,80');
      // La cote finale d'un simple est aussi la cote de la sélection : 1,80 × 1,50.
      expect(norm(q('.aide')?.textContent)).toContain('Produit des cotes : 2,70');
      await taper(bouton('Recalculer'));
      expect(champCote().value).toBe('2,7');

      // Après « Recalculer », la cote suit de nouveau les sélections.
      await retourEtape1();
      await taper(case$('Les deux marquent')); // × 2,00 = 5,40
      await taper(bouton('Continuer'));
      expect(champCote().value).toBe('5,4');
    });

    it('garde la cote inchangée si les sélections n’ont pas changé', async () => {
      await ouvrirDeplie();
      await taper(case$('PSG'));
      await taper(case$('Plus de 2,5 buts'));
      await continuer();
      saisir(champCote(), '2,40');
      await taper(bouton('Recalculer'));
      saisir(champCote(), '2,50');

      await retourEtape1();
      await taper(bouton('Continuer'));

      expect(champCote().value).toBe('2,50');
    });

    it('garde la case « Je dépasse… » et son motif', async () => {
      await ouvrirDeplie();
      await taper(case$('PSG'));
      await continuer();
      await taper(bouton('Enregistrer'));
      http.expectOne('api/tickets').flush(
        { type: 'depassement-limite', depassements: [{ type: 'PLAFOND_SOIREE', bloquant: true, seuil: 30, valeur: 35 }] },
        { status: 409, statusText: 'Conflict' },
      );
      harness.detectChanges();
      await taper(q<HTMLInputElement>('input[formcontrolname=depassementAccepte]'));
      saisir(q<HTMLTextAreaElement>('textarea[formcontrolname=motifDepassement]')!, 'Derby');

      await retourEtape1();
      await taper(bouton('Continuer'));

      expect(q<HTMLInputElement>('input[formcontrolname=depassementAccepte]')!.checked).toBe(true);
      expect(q<HTMLTextAreaElement>('textarea[formcontrolname=motifDepassement]')!.value).toBe('Derby');
      expect(bouton('Enregistrer')!.disabled).toBe(false);
    });
  });

  describe('étape 2 : mise', () => {
    it('avertit en orange, sans bloquer, quand la mise dépasse 5 unités', async () => {
      await ouvrirDeplie({ uniteDuMois: 5 });
      await taper(case$('PSG'));
      await continuer();
      expect(q('.bandeau.avertissement')).toBeNull();

      saisir(q<HTMLInputElement>('input[formcontrolname=mise]')!, '30');
      expect(norm(q('.bandeau.avertissement')?.textContent)).toContain('supérieure à 5 unités');
      expect(bouton('Enregistrer')!.disabled).toBe(false);
    });

    it('bloque l’enregistrement avec une mise ou une cote invalide', async () => {
      await ouvrirDeplie();
      await taper(case$('PSG'));
      await continuer();

      saisir(q<HTMLInputElement>('input[formcontrolname=mise]')!, '');
      expect(bouton('Enregistrer')!.disabled).toBe(true);
      saisir(q<HTMLInputElement>('input[formcontrolname=mise]')!, '5');
      saisir(q<HTMLInputElement>('input[formcontrolname=coteFinale]')!, '1');
      expect(bouton('Enregistrer')!.disabled).toBe(true);
    });

    it('signale en orange sur l’accueil une mise > 5 unités renvoyée par le serveur', async () => {
      await ouvrirDeplie();
      await taper(case$('PSG'));
      await continuer();
      await taper(bouton('Enregistrer'));
      http.expectOne('api/tickets').flush({
        ticket: { mise: 30 },
        avertissements: [{ type: 'MISE_SUPERIEURE_5_UNITES', bloquant: false, seuil: 25, valeur: 30 }],
      });

      expect(TestBed.inject(Toast).message()?.avertissements).toHaveLength(1);
    });
  });

  describe('409 : dépassement de limite', () => {
    const depassement = {
      type: 'depassement-limite',
      title: 'Limite dépassée',
      depassements: [{ type: 'PLAFOND_SOIREE', bloquant: true, seuil: 30, valeur: 35 }],
    };

    async function jusquAuConflit() {
      await ouvrirDeplie();
      await taper(case$('PSG'));
      await continuer();
      await taper(bouton('Enregistrer'));
      http.expectOne('api/tickets').flush(depassement, { status: 409, statusText: 'Conflict' });
      harness.detectChanges();
    }

    it('affiche le bandeau rouge et exige la case + le motif avant de réessayer', async () => {
      await jusquAuConflit();

      const bandeau = q('.bloc-depassement')!;
      expect(bandeau.classList).toContain('danger');
      expect(norm(bandeau.textContent)).toContain('Plafond de la soirée dépassé');
      expect(norm(bandeau.textContent)).toContain('35,00 €');
      expect(norm(bandeau.textContent)).toContain('30,00 €');
      expect(norm(bandeau.textContent)).toContain('Je dépasse volontairement ma limite');
      expect(TestBed.inject(Toast).message()).toBeNull();
      expect(bouton('Enregistrer')!.disabled).toBe(true);

      await taper(q<HTMLInputElement>('input[formcontrolname=depassementAccepte]'));
      expect(bouton('Enregistrer')!.disabled).toBe(true); // motif obligatoire
      saisir(q<HTMLTextAreaElement>('textarea[formcontrolname=motifDepassement]')!, '  Match de gala ');
      expect(bouton('Enregistrer')!.disabled).toBe(false);
      saisir(q<HTMLTextAreaElement>('textarea[formcontrolname=motifDepassement]')!, '   ');
      expect(bouton('Enregistrer')!.disabled).toBe(true);
      saisir(q<HTMLTextAreaElement>('textarea[formcontrolname=motifDepassement]')!, '  Match de gala ');

      await taper(bouton('Enregistrer'));
      const requete = http.expectOne('api/tickets');
      expect(requete.request.body).toMatchObject({ depassementAccepte: true, motifDepassement: 'Match de gala' });
      requete.flush({ ticket: { mise: 5 }, avertissements: [] });
      await harness.fixture.whenStable();
      expect(TestBed.inject(Router).url).toBe('/');
    });

    it('nomme les stop-loss atteints avec perte nette et seuil', async () => {
      await ouvrirDeplie();
      await taper(case$('PSG'));
      await continuer();
      await taper(bouton('Enregistrer'));
      http.expectOne('api/tickets').flush(
        {
          type: 'depassement-limite',
          depassements: [
            { type: 'STOP_LOSS_HEBDO', bloquant: true, seuil: 40, valeur: 45 },
            { type: 'STOP_LOSS_MENSUEL', bloquant: true, seuil: 80, valeur: 85.5 },
          ],
        },
        { status: 409, statusText: 'Conflict' },
      );
      harness.detectChanges();

      const texte = norm(q('.bloc-depassement')?.textContent);
      expect(texte).toContain('Stop-loss hebdomadaire atteint : perte nette de 45,00 € (seuil 40,00 €)');
      expect(texte).toContain('Stop-loss mensuel atteint : perte nette de 85,50 € (seuil 80,00 €)');
      expect(q('.bloc-depassement')!.classList).toContain('danger');
    });

    it('n’affiche pas le bandeau de dépassement sans 409', async () => {
      await ouvrirDeplie();
      await taper(case$('PSG'));
      await continuer();
      expect(q('.bloc-depassement')).toBeNull();
    });

    it('affiche une erreur simple pour un autre échec', async () => {
      await ouvrirDeplie();
      await taper(case$('PSG'));
      await continuer();
      await taper(bouton('Enregistrer'));
      http.expectOne('api/tickets').flush({ detail: 'boom' }, { status: 500, statusText: 'Server Error' });
      harness.detectChanges();

      expect(norm(q('.bandeau.danger')?.textContent)).toBe('Enregistrement impossible. Réessayez.');
      expect(q('.bloc-depassement')).toBeNull();
    });
  });

  describe('étape 2 : reste ce soir et stop-loss déjà atteints', () => {
    const texte = () => norm(q('.reste')?.textContent);

    async function ouvrirEtape2(surcharge: Partial<ResumeConfigure>) {
      await ouvrirDeplie({ resume: surcharge });
      await taper(case$('PSG'));
      await continuer(1, 5);
    }

    it('affiche « Reste ce soir » sous la mise, sans rouge tant que la mise tient dedans', async () => {
      await ouvrirEtape2({ resteSoiree: 12 });
      expect(texte()).toBe('Reste ce soir : 12,00 €');
      expect(q('.reste')!.classList).not.toContain('depasse');

      saisir(champMise(), '12');
      expect(q('.reste')!.classList).not.toContain('depasse'); // mise = reste : pas un dépassement
    });

    it('passe en rouge quand la mise dépasse le reste, et revient à la normale en la baissant', async () => {
      await ouvrirEtape2({ resteSoiree: 12 });
      saisir(champMise(), '12,50');
      expect(q('.reste')!.classList).toContain('depasse');
      expect(q('.reste')!.classList).toContain('negatif');

      saisir(champMise(), '10');
      expect(q('.reste')!.classList).not.toContain('depasse');
    });

    it('ne met pas en rouge un ticket freebet (hors plafond), même au-delà du reste', async () => {
      await ouvrirEtape2({ resteSoiree: 2 });
      saisir(champMise(), '10');
      expect(q('.reste')!.classList).toContain('depasse');

      await taper(q<HTMLInputElement>('input[formcontrolname=freebet]'));
      expect(q('.reste')!.classList).not.toContain('depasse');
    });

    it('affiche un reste négatif tel quel (plafond déjà dépassé) et rien sans plafond', async () => {
      await ouvrirEtape2({ resteSoiree: -5 });
      expect(texte()).toMatch(/^Reste ce soir : [-−]5,00 €$/);
      expect(q('.reste')!.classList).toContain('depasse');
    });

    it('n’affiche rien quand il n’y a pas de plafond (resteSoiree null)', async () => {
      await ouvrirEtape2({ resteSoiree: null });
      expect(q('.reste')).toBeNull();
    });

    it('affiche les stop-loss atteints dès l’ouverture de l’étape 2', async () => {
      await ouvrirEtape2({
        alertes: [{ depassement: { type: 'STOP_LOSS_HEBDO', bloquant: true, seuil: 40, valeur: 45 }, jusquau: '2026-11-29' }],
      });
      const bandeau = qa('.bandeau.danger');
      expect(bandeau).toHaveLength(1);
      expect(norm(bandeau[0].textContent)).toBe('Stop-loss hebdomadaire atteint : perte nette de 45,00 € (seuil 40,00 €).');
      expect(bouton('Enregistrer')!.disabled).toBe(false); // le 409 reste le contrôle final
    });

    it('ne répète pas un stop-loss déjà détaillé par le 409, et n’en affiche pas pour un freebet', async () => {
      await ouvrirEtape2({
        alertes: [{ depassement: { type: 'STOP_LOSS_MENSUEL', bloquant: true, seuil: 80, valeur: 85 }, jusquau: '2026-11-30' }],
      });
      await taper(q<HTMLInputElement>('input[formcontrolname=freebet]'));
      expect(qa('.bandeau.danger')).toHaveLength(0);
      await taper(q<HTMLInputElement>('input[formcontrolname=freebet]'));
      expect(qa('.bandeau.danger')).toHaveLength(1);

      await taper(bouton('Enregistrer'));
      http.expectOne('api/tickets').flush(
        { type: 'depassement-limite', depassements: [{ type: 'STOP_LOSS_MENSUEL', bloquant: true, seuil: 80, valeur: 85 }] },
        { status: 409, statusText: 'Conflict' },
      );
      harness.detectChanges();
      expect(qa('.bandeau.danger')).toHaveLength(1);
      expect(q('.bloc-depassement')).toBeTruthy();
    });
  });
});
