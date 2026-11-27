import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';

import { Connexion } from './connexion';

describe('Connexion', () => {
  let fixture: ComponentFixture<Connexion>;
  let http: HttpTestingController;
  let router: Router;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Connexion],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();

    http = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
    vi.spyOn(router, 'navigate').mockResolvedValue(true);

    fixture = TestBed.createComponent(Connexion);
    fixture.detectChanges();
    // Au chargement, la page vérifie la session (et récupère ainsi le cookie XSRF-TOKEN).
    http.expectOne('api/auth/me').flush(null, { status: 401, statusText: 'Unauthorized' });
    await fixture.whenStable();
  });

  afterEach(() => http.verify());

  const element = () => fixture.nativeElement as HTMLElement;
  const bouton = () => element().querySelector<HTMLButtonElement>('button[type=submit]')!;

  async function saisir(identifiant: string, motDePasse: string): Promise<void> {
    const [champId, champMdp] = Array.from(element().querySelectorAll<HTMLInputElement>('input:not([type=checkbox])'));
    champId.value = identifiant;
    champId.dispatchEvent(new Event('input'));
    champMdp.value = motDePasse;
    champMdp.dispatchEvent(new Event('input'));
    await fixture.whenStable();
  }

  it('désactive le bouton tant que le formulaire est incomplet', async () => {
    expect(bouton().disabled).toBe(true);
    await saisir('tony', '');
    expect(bouton().disabled).toBe(true);
  });

  it('coche « Rester connecté » par défaut', () => {
    expect(element().querySelector<HTMLInputElement>('input[type=checkbox]')!.checked).toBe(true);
  });

  it('envoie un formulaire urlencodé puis va à l’accueil', async () => {
    await saisir('tony', 'secret');
    bouton().click();

    const req = http.expectOne('api/auth/login');
    expect(req.request.method).toBe('POST');
    expect(req.request.headers.get('Content-Type')).toBe('application/x-www-form-urlencoded');
    expect(req.request.body).toBe('username=tony&password=secret&remember-me=true');
    req.flush({ utilisateur: 'tony' });
    await fixture.whenStable();

    expect(router.navigate).toHaveBeenCalledWith(['/']);
  });

  it('affiche une erreur sur mauvais identifiants et vide le mot de passe', async () => {
    await saisir('tony', 'faux');
    bouton().click();
    http.expectOne('api/auth/login').flush({ status: 401 }, { status: 401, statusText: 'Unauthorized' });
    await fixture.whenStable();

    expect(element().querySelector('[role=alert]')?.textContent).toContain('Identifiant ou mot de passe incorrect');
    expect(element().querySelector<HTMLInputElement>('input[type=password]')!.value).toBe('');
    expect(router.navigate).not.toHaveBeenCalled();
  });

  it('affiche le message du serveur quand les tentatives sont bloquées (429)', async () => {
    await saisir('tony', 'faux');
    bouton().click();
    http
      .expectOne('api/auth/login')
      .flush({ status: 429, detail: 'Trop de tentatives de connexion. Réessayez dans 15 min.' }, { status: 429, statusText: 'Too Many Requests' });
    await fixture.whenStable();

    expect(element().querySelector('[role=alert]')?.textContent).toContain('Réessayez dans 15 min');
  });
});
