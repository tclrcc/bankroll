import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';

import { LectureCapture, PropositionsParMatch, SelectionLue } from '../core/api';
import { CATEGORIES, groupe, norm, proposition, rapportImport, resume } from '../testing/fixtures';
import { ecartCoteTotale, ecartGains } from './etat-capture';
import { NouveauTicket } from './nouveau-ticket';

@Component({ template: 'accueil' })
class AccueilBidon {}

const MARCHE_BRAGA = '2ème mi-temps (seule) - Nombre total de buts - Sporting Braga';

/** Journal du 30/11, réduit aux matchs utiles. */
function journal(): PropositionsParMatch[] {
  const jour = { date: '2026-11-30', competition: 'Liga Portugal' };
  return [
    groupe('Cagliari - Milan AC', [proposition(20, { choix: 'Moins de 3,5', marche: 'Nombre total de buts' })], {
      ...jour,
      competition: 'Serie A',
    }),
    groupe(
      'Casa Pia - Braga',
      [
        proposition(30, { choix: 'Plus de 0,5 (Braga marque en 2e MT)', marche: MARCHE_BRAGA, cote: 1.41 }),
        proposition(31, { choix: 'Score 0-1, 0-2 ou 0-3', marche: 'Score Exact - Multichoix', cote: 2.37, famille: 'Score exact' }),
      ],
      jour,
    ),
  ];
}

function lue(surcharge: Partial<SelectionLue> = {}): SelectionLue {
  return {
    match: 'Casa Pia Atletico - Sporting Braga',
    marche: 'Score Exact - Multichoix',
    choix: '0 - 1, 0 - 2 ou 0 - 3',
    cote: 2.33,
    remplacant: false,
    famille: null,
    aVerifier: [],
    propositionId: 31,
    matchJournal: { date: '2026-11-30', sport: 'Football', competition: 'Liga Portugal', match: 'Casa Pia - Braga' },
    ...surcharge,
  };
}

const PAVLIDIS = lue({
  match: 'Benfica - Famalicao',
  marche: 'Joueur + son remplaçant décisif 2 fois ou + (t. rég)',
  choix: 'Vangelis Pavlidis',
  cote: 2.25,
  remplacant: true,
  famille: 'Décisif',
  propositionId: null,
  matchJournal: null,
});

const CAGLIARI = lue({
  match: 'Cagliari - AC Milan',
  marche: 'Résultat du match (t. rég)',
  choix: 'Nul',
  cote: 3.65,
  propositionId: null,
  matchJournal: { date: '2026-11-30', sport: 'Football', competition: 'Serie A', match: 'Cagliari - Milan AC' },
});

/** Combiné cohérent : 3,65 × 2,25 × 2,33 = 19,14. */
function combine(surcharge: Partial<LectureCapture> = {}): LectureCapture {
  return {
    type: 'COMBINE',
    nbAnnonce: 3,
    coteTotale: 19.2,
    mise: 0.25,
    gainsPossibles: 4.8,
    aVerifier: [],
    avertissements: [],
    selections: [CAGLIARI, PAVLIDIS, lue()],
    ...surcharge,
  };
}

function simple(surcharge: Partial<LectureCapture> = {}): LectureCapture {
  return combine({
    type: 'SIMPLE',
    nbAnnonce: 1,
    coteTotale: 1.4,
    mise: 1,
    gainsPossibles: 1.4,
    selections: [lue({ marche: MARCHE_BRAGA, choix: '+ de 0,5', cote: 1.4, propositionId: 30 })],
    ...surcharge,
  });
}

describe('Contrôles de la capture', () => {
  it('cote totale : écart de plus de 2 % de la valeur lue', () => {
    expect(ecartCoteTotale(59.35, 59.32)).toBe(false);
    expect(ecartCoteTotale(100, 98)).toBe(false);
    expect(ecartCoteTotale(100, 97.99)).toBe(true);
    expect(ecartCoteTotale(100, 102.01)).toBe(true);
  });

  it('gains : plus de 2 % et plus d’un centime d’écart', () => {
    expect(ecartGains(14.84, 0.25, 59.35)).toBe(false);
    expect(ecartGains(0.11, 0.1, 1.05)).toBe(false);
    expect(ecartGains(0.12, 0.1, 1.05)).toBe(true);
    expect(ecartGains(61.23, 10, 6)).toBe(true);
    expect(ecartGains(61.22, 10, 6)).toBe(false);
  });
});

describe('Nouveau ticket depuis une capture', () => {
  let http: HttpTestingController;
  let harness: RouterTestingHarness;

  beforeEach(async () => {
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
    TestBed.inject(Router).setUpLocationChangeListener(); // bouton retour du navigateur
    http = TestBed.inject(HttpTestingController);
    harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/nouveau-ticket', NouveauTicket);
    TestBed.tick();
    http.expectOne('api/propositions').flush(journal());
    http.expectOne('api/bankroll/resume').flush(resume({ uniteDuMois: 5, journeeCourante: '2026-11-30' }));
    http.expectOne('api/categories?actives=true').flush(CATEGORIES);
    http.expectOne('api/import/dernier').flush(rapportImport());
    await stable();
  });

  afterEach(() => {
    http.verify();
    localStorage.clear();
    Reflect.deleteProperty(navigator, 'clipboard');
  });

  const racine = () => harness.routeNativeElement as HTMLElement;
  const q = <T extends HTMLElement>(sel: string) => racine().querySelector<T>(sel)!;
  const qa = <T extends HTMLElement>(sel: string) => [...racine().querySelectorAll<T>(sel)];
  const bouton = (texte: string) => qa<HTMLButtonElement>('button').find((b) => norm(b.textContent).startsWith(texte))!;
  const carte = (i: number) => qa('.selection')[i];
  const valeur = (i: number, champ: string) => carte(i).querySelector<HTMLInputElement>(`.saisie-${champ}`)!.value;
  const mise = () => q<HTMLInputElement>('input[formcontrolname=mise]');
  const coteFinale = () => q<HTMLInputElement>('input[formcontrolname=coteFinale]');
  const alerte = () => norm(q('app-zone-capture [role=alert]')?.textContent);

  async function stable() {
    await harness.fixture.whenStable();
    harness.detectChanges();
  }

  async function cliquer(element: HTMLElement) {
    element.click();
    await stable();
  }

  async function saisir(element: HTMLInputElement, texte: string) {
    element.value = texte;
    element.dispatchEvent(new Event('input', { bubbles: true }));
    await stable();
  }

  async function choisirLien(i: number, id: string) {
    const select = carte(i).querySelector<HTMLSelectElement>('.saisie-lien')!;
    select.value = id;
    select.dispatchEvent(new Event('change', { bubbles: true }));
    await stable();
  }

  function image(type = 'image/png', taille = 10): File {
    return new File([new Uint8Array(taille)], 'capture', { type });
  }

  /** Ctrl+V ; renvoie vrai si la page a pris le collage à son compte. */
  function coller(fichiers: File[], options: { texte?: string; cible?: EventTarget } = {}): boolean {
    const evenement = new Event('paste', { bubbles: true, cancelable: true });
    Object.defineProperty(evenement, 'clipboardData', {
      value: { files: fichiers, getData: () => options.texte ?? '' },
    });
    (options.cible ?? document.body).dispatchEvent(evenement);
    harness.detectChanges();
    return evenement.defaultPrevented;
  }

  async function lire(lecture: LectureCapture) {
    coller([image()]);
    http.expectOne('api/captures/lecture').flush(lecture);
    await stable();
  }

  async function refuser(status: number, type: string | null) {
    coller([image()]);
    http
      .expectOne('api/captures/lecture')
      .flush(type === null ? '<html>nginx</html>' : { type, detail: 'Détail du serveur.' }, { status, statusText: 'Erreur' });
    await stable();
  }

  const simulerPressePapiers = (clipboard: unknown) =>
    Object.defineProperty(navigator, 'clipboard', { value: clipboard, configurable: true });

  describe('zone de capture', () => {
    it('propose de coller ou de choisir une image, avec l’astuce Ctrl+V', () => {
      expect(bouton('Coller une capture')).toBeTruthy();
      expect(bouton('Choisir une image')).toBeTruthy();
      expect(q<HTMLInputElement>('input[type=file]').accept).toBe('image/png,image/jpeg');
      expect(norm(racine().textContent)).toContain('Ctrl+V fonctionne partout sur cette page');
    });

    it('Ctrl+V envoie l’image brute avec son type, une seule lecture à la fois', async () => {
      const capture = image();
      expect(coller([capture])).toBe(true);
      expect(norm(q('app-zone-capture').textContent)).toContain('Lecture de la capture…');
      expect(bouton('Coller une capture').disabled).toBe(true);
      coller([image()]); // ignorée

      const requete = http.expectOne('api/captures/lecture');
      expect(requete.request.method).toBe('POST');
      expect(requete.request.body).toBe(capture);
      expect(requete.request.headers.get('Content-Type')).toBe('image/png');
      requete.flush(combine());
      await stable();
      expect(TestBed.inject(Router).url).toBe('/nouveau-ticket?etape=verification');
    });

    it('laisse passer un collage de texte, même accompagné d’une image dans un champ', async () => {
      expect(coller([])).toBe(false);
      await cliquer(bouton('+ Sélection perso'));
      const champ = q<HTMLInputElement>('input[formcontrolname=match]');
      expect(coller([image()], { texte: 'PSG - OM', cible: champ })).toBe(false);
      expect(coller([image()], { cible: champ })).toBe(true); // image seule : c'est bien une capture
      http.expectOne('api/captures/lecture').flush(null, { status: 422, statusText: 'Illisible' });
    });

    it('n’est active qu’à l’étape 1', async () => {
      await lire(simple());
      expect(q('app-zone-capture')).toBeNull();
      expect(coller([image()])).toBe(false);
    });

    it('le bouton « Coller » lit le presse-papiers', async () => {
      const capture = image('image/png');
      simulerPressePapiers({
        read: () => Promise.resolve([{ types: ['text/plain', 'image/png'], getType: () => Promise.resolve(capture) }]),
      });
      bouton('Coller une capture').click();
      await new Promise((resolve) => setTimeout(resolve));
      expect(http.expectOne('api/captures/lecture').request.body).toBe(capture);
    });

    it('explique quand le bouton « Coller » ne peut pas marcher', async () => {
      const essayer = async () => {
        bouton('Coller une capture').click();
        await new Promise((resolve) => setTimeout(resolve));
        await stable();
        return alerte();
      };
      simulerPressePapiers(undefined);
      expect(await essayer()).toContain('utilisez Ctrl+V');
      simulerPressePapiers({ read: () => Promise.reject(new DOMException('refus', 'NotAllowedError')) });
      expect(await essayer()).toContain('Accès au presse-papiers refusé');
      simulerPressePapiers({ read: () => Promise.resolve([{ types: ['text/plain'] }]) });
      expect(await essayer()).toContain("ne contient pas d'image");
    });

    it('envoie l’image choisie', () => {
      const champ = q<HTMLInputElement>('input[type=file]');
      const capture = image('image/jpeg');
      Object.defineProperty(champ, 'files', { value: [capture] });
      champ.dispatchEvent(new Event('change'));
      const requete = http.expectOne('api/captures/lecture');
      expect(requete.request.headers.get('Content-Type')).toBe('image/jpeg');
    });

    it('refuse sans envoyer un autre format ou plus de 5 Mo', async () => {
      coller([image('image/webp')]);
      expect(alerte()).toContain('PNG et JPEG');
      coller([image('image/png', 5 * 1024 * 1024 + 1)]);
      expect(alerte()).toContain('5 Mo');
    });

    it('affiche un message clair et garde la saisie manuelle et le brouillon', async () => {
      await cliquer(bouton('Tout déplier'));
      await cliquer(q<HTMLInputElement>('label.prop input'));
      for (const [status, type, attendu] of [
        [413, null, 'trop lourde'],
        [415, 'format-image', 'PNG et JPEG'],
        [422, 'capture-illisible', 'Lecture impossible : aucun ticket'],
        [503, 'lecture-indisponible', 'Lecture indisponible. Détail du serveur.'],
        [500, null, 'Lecture impossible'],
      ] as const) {
        await refuser(status, type);
        expect(alerte()).toContain(attendu);
        expect(alerte()).toContain('à la main');
      }
      expect(norm(q('.barre-bas').textContent)).toContain('1 sélection');
      expect(bouton('Continuer').disabled).toBe(false);
    });
  });

  describe('vérification', () => {
    it('montre chaque sélection, son lien, la cote totale et la mise', async () => {
      await lire(combine());

      expect(norm(q('h1').textContent)).toBe('Nouveau ticket vérification');
      expect(qa('.selection .badge').map((b) => norm(b.textContent))).toEqual(['Perso', 'Perso', '+ remplaçant', 'Journal']);
      expect(valeur(0, 'match')).toBe('Cagliari - Milan AC'); // nom du journal : le match est reconnu
      expect(valeur(0, 'sport')).toBe('Football');
      expect(valeur(0, 'choix')).toBe('Nul');
      expect(valeur(1, 'match')).toBe('Benfica - Famalicao');
      expect(valeur(1, 'choix')).toBe('Vangelis Pavlidis (ou son remplaçant)');
      expect(valeur(1, 'sport')).toBe('');
      expect(norm(carte(2).textContent)).toContain('Score 0-1, 0-2 ou 0-3');
      expect(norm(carte(2).textContent)).toContain(
        'Lu sur la capture : Casa Pia Atletico - Sporting Braga · Score Exact - Multichoix · 0 - 1, 0 - 2 ou 0 - 3',
      );
      expect(norm(carte(2).textContent)).toContain('journal : 2,37');
      expect(valeur(2, 'cote')).toBe('2,33');
      expect(coteFinale().value).toBe('19,2');
      expect(mise().value).toBe('0,25');
      expect(qa('.bandeau.avertissement')).toHaveLength(0);
      expect(qa('.douteux')).toHaveLength(0);
      expect(bouton('Continuer').disabled).toBe(false);
    });

    it('surligne les champs douteux jusqu’à leur correction', async () => {
      await lire(
        combine({
          aVerifier: ['MISE', 'GAINS_POSSIBLES'],
          selections: [{ ...CAGLIARI, aVerifier: ['CHOIX', 'COTE'] }, PAVLIDIS, lue({ aVerifier: ['MARCHE'] })],
        }),
      );

      expect(norm(q('[role=status]').textContent)).toContain('4 champs à vérifier');
      expect(carte(0).querySelectorAll('.champ.douteux')).toHaveLength(2);
      expect(carte(2).querySelector('.lu')!.classList).toContain('douteux');

      await saisir(carte(0).querySelector('.saisie-choix')!, 'Match nul');
      await saisir(carte(0).querySelector('.saisie-cote')!, '3,70');
      await saisir(mise(), '0,5');
      expect(carte(0).querySelectorAll('.douteux')).toHaveLength(0);
      expect(norm(q('[role=status]').textContent)).toContain('1 champ à vérifier');
    });

    it('bloque « Continuer » tant qu’un champ obligatoire manque', async () => {
      await lire(
        combine({
          mise: null,
          aVerifier: ['MISE'],
          selections: [{ ...CAGLIARI, cote: null, aVerifier: ['COTE'] }, { ...PAVLIDIS, marche: null, aVerifier: ['MARCHE'] }],
        }),
      );
      expect(mise().value).toBe('');
      expect(valeur(0, 'cote')).toBe('');
      expect(bouton('Continuer').disabled).toBe(true);

      await saisir(carte(0).querySelector('.saisie-cote')!, '3,65');
      await saisir(carte(1).querySelector('.saisie-marche')!, 'Joueur décisif');
      expect(bouton('Continuer').disabled).toBe(true);
      await saisir(mise(), '2');
      expect(bouton('Continuer').disabled).toBe(false);
      await saisir(carte(0).querySelector('.saisie-cote')!, '1,0');
      expect(bouton('Continuer').disabled).toBe(true);
    });

    it('recalcule les avertissements après correction', async () => {
      await lire(
        combine({
          nbAnnonce: 4,
          coteTotale: 91.2,
          avertissements: [{ type: 'PLUSIEURS_TICKETS', lu: null, calcule: null }],
        }),
      );
      const messages = () => qa('.bandeau.avertissement').map((b) => norm(b.textContent));
      expect(messages()).toEqual([
        'La capture contient plusieurs tickets : seul le premier a été lu.',
        'La capture annonce 4 sélections, le ticket en compte 3.',
        'Cote totale 91,20, mais le produit des cotes donne 19,14 : boost ou erreur de lecture.',
        'Gains possibles lus : 4,80 €, mais mise × cote totale donne 22,80 € : boost ou erreur de lecture.',
      ]);
      expect(bouton('Continuer').disabled).toBe(false); // non bloquants

      await saisir(coteFinale(), '19,20');
      expect(messages()).toHaveLength(2);
    });

    it('délie, relie et garde la cote corrigée', async () => {
      await lire(combine());
      await saisir(carte(2).querySelector('.saisie-cote')!, '2,4');

      await choisirLien(2, '');
      expect(norm(carte(2).querySelector('.badge')!.textContent)).toBe('Perso');
      expect(valeur(2, 'match')).toBe('Casa Pia - Braga');
      expect(valeur(2, 'choix')).toBe('0 - 1, 0 - 2 ou 0 - 3');
      expect(valeur(2, 'cote')).toBe('2,4');

      await choisirLien(2, '30');
      expect(norm(carte(2).querySelector('.badge')!.textContent)).toBe('Journal');
      expect(norm(carte(2).textContent)).toContain('Plus de 0,5 (Braga marque en 2e MT)');
      expect(valeur(2, 'cote')).toBe('2,4');
    });

    it('ne propose pas de lier deux fois la même proposition, ni de lien sans match reconnu', async () => {
      await lire(combine({ selections: [lue(), lue({ propositionId: null, choix: '+ de 0,5' }), PAVLIDIS] }));
      const options = [...carte(1).querySelectorAll<HTMLOptionElement>('.saisie-lien option')].map((o) => o.value);
      expect(options).toEqual(['', '30']);
      expect(carte(2).querySelector('.saisie-lien')).toBeNull();
    });

    it('retire une sélection, jamais la dernière', async () => {
      await lire(combine({ nbAnnonce: 2, selections: [CAGLIARI, lue()] }));
      await cliquer(carte(0).querySelector<HTMLElement>('.retirer')!);
      expect(qa('.selection')).toHaveLength(1);
      expect(q('.retirer')).toBeNull();
      expect(coteFinale().value).toBe('2,33'); // une seule sélection : sa cote est la cote finale
      await saisir(coteFinale(), '2,50');
      expect(valeur(0, 'cote')).toBe('2,5');
    });

    it('cote totale illisible : produit des cotes, à vérifier', async () => {
      await lire(combine({ coteTotale: null, aVerifier: ['COTE_TOTALE'] }));
      expect(coteFinale().value).toBe('19,14');
      expect(coteFinale().closest('.champ')!.classList).toContain('douteux');
      expect(bouton('Continuer').disabled).toBe(false);
    });

    it('« Abandonner » rend les sélections et la saisie d’avant, même après deux captures', async () => {
      await cliquer(bouton('Tout déplier'));
      await cliquer(q<HTMLInputElement>('label.prop input'));
      await lire(combine());
      expect(norm(racine().textContent)).toContain('La capture remplace la sélection déjà choisie');

      await cliquer(q('.retour'));
      await new Promise((resolve) => setTimeout(resolve, 20));
      await stable();
      await lire(simple());
      expect(qa('.selection')).toHaveLength(1);

      await cliquer(bouton('Abandonner la lecture'));
      expect(norm(q('h1').textContent)).toContain('1/2');
      expect(norm(q('.barre-bas').textContent)).toContain('1 sélection');
      expect(norm(q('.barre-bas').textContent)).toContain('Cote 1,50');
    });

    it('recharge le journal si la proposition liée n’y était pas encore', async () => {
      coller([image()]);
      http.expectOne('api/captures/lecture').flush(
        simple({ selections: [lue({ marche: MARCHE_BRAGA, choix: '+ de 0,5', cote: 1.4, propositionId: 99 })] }),
      );
      const aJour = journal();
      aJour[1].propositions.push(proposition(99, { choix: 'Nouvelle proposition', cote: 1.42 }));
      http.expectOne('api/propositions').flush(aJour);
      await stable();
      expect(norm(carte(0).textContent)).toContain('Nouvelle proposition');
    });
  });

  describe('étape 2', () => {
    it('reprend la cote et la mise lues, sans les écraser, et enregistre le ticket', async () => {
      await lire(combine());
      await cliquer(bouton('Continuer'));
      expect(norm(q('h1').textContent)).toContain('2/2');
      expect(coteFinale().value).toBe('19,2');
      expect(mise().value).toBe('0,25'); // pas la dernière mise de la catégorie, ni 1 unité
      http.expectNone((r) => r.url === 'api/tickets' && r.method === 'GET');
      expect(q<HTMLInputElement>('input[formcontrolname=boost]').checked).toBe(false);

      await cliquer(bouton('Enregistrer'));
      const requete = http.expectOne((r) => r.url === 'api/tickets' && r.method === 'POST');
      expect(requete.request.body).toMatchObject({
        mise: 0.25,
        coteFinale: 19.2,
        boost: false,
        selections: [
          {
            sport: 'Football',
            competition: 'Serie A',
            match: 'Cagliari - Milan AC',
            marche: 'Résultat du match (t. rég)',
            choix: 'Nul',
            cote: 3.65,
            remplacant: false,
          },
          {
            match: 'Benfica - Famalicao',
            choix: 'Vangelis Pavlidis (ou son remplaçant)',
            cote: 2.25,
            famille: 'Décisif',
            remplacant: true,
          },
          { propositionId: 31, cote: 2.33, remplacant: false },
        ],
      });

      // Cadre de mise inchangé : 409, case et motif.
      requete.flush(
        { type: 'depassement-limite', depassements: [{ type: 'PLAFOND_SOIREE', valeur: 30.25, seuil: 30, bloquant: true }] },
        { status: 409, statusText: 'Conflict' },
      );
      await stable();
      expect(norm(q('.bloc-depassement').textContent)).toContain('Plafond de la soirée dépassé');
      expect(bouton('Enregistrer').disabled).toBe(true);
    });

    it('propose la bascule « + remplaçant » pour une sélection perso Décisif', async () => {
      await lire(combine());
      await cliquer(bouton('Continuer'));
      expect(qa('.remplacant')).toHaveLength(1);
      await cliquer(q('.remplacant'));
      expect(norm(q('.recap').textContent)).not.toContain('(ou son remplaçant)');
    });

    it('garde les corrections de l’étape 2 en revenant à la vérification', async () => {
      await lire(simple());
      expect(q('input[formcontrolname=coteFinale]')).toBeNull(); // simple : une seule cote à vérifier
      await saisir(carte(0).querySelector('.saisie-cote')!, '1,45');
      await cliquer(bouton('Continuer'));
      expect(coteFinale().value).toBe('1,45');
      await saisir(coteFinale(), '1,5');

      await cliquer(bouton('← Modifier'));
      await new Promise((resolve) => setTimeout(resolve, 20));
      await stable();
      expect(norm(q('h1').textContent)).toContain('vérification');
      expect(valeur(0, 'cote')).toBe('1,5');
    });

    it('une sélection incomplète ne passe jamais à l’étape 2, et la mise illisible reste vide', async () => {
      await lire(simple({ mise: null, selections: [{ ...PAVLIDIS, cote: null }] }));
      await harness.navigateByUrl('/nouveau-ticket?etape=2');
      await stable();
      expect(norm(q('h1').textContent)).toContain('vérification');

      // Compléter la cote ne change pas d'écran en pleine frappe.
      await saisir(carte(0).querySelector('.saisie-cote')!, '2');
      expect(norm(q('h1').textContent)).toContain('vérification');
      expect(bouton('Continuer').disabled).toBe(true); // mise illisible

      // Même ouverte par l'URL, l'étape 2 n'invente pas de mise.
      await harness.navigateByUrl('/nouveau-ticket?etape=2');
      await stable();
      expect(norm(q('h1').textContent)).toContain('2/2');
      expect(mise().value).toBe('');
      expect(bouton('Enregistrer').disabled).toBe(true);
    });
  });
});
