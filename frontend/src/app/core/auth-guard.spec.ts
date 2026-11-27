import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, Router, RouterStateSnapshot, UrlTree, provideRouter } from '@angular/router';
import { Observable, firstValueFrom } from 'rxjs';

import { authGuard } from './auth-guard';

describe('authGuard', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  function executer(): Promise<boolean | UrlTree> {
    const resultat = TestBed.runInInjectionContext(() =>
      authGuard({} as ActivatedRouteSnapshot, {} as RouterStateSnapshot),
    ) as Observable<boolean | UrlTree>;
    return firstValueFrom(resultat);
  }

  it('laisse passer quand la session est valide', async () => {
    const promesse = executer();
    http.expectOne('api/auth/me').flush({ utilisateur: 'tony' });

    expect(await promesse).toBe(true);
  });

  it('redirige vers /connexion sans session (401)', async () => {
    const promesse = executer();
    http.expectOne('api/auth/me').flush(null, { status: 401, statusText: 'Unauthorized' });

    const resultat = await promesse;
    expect(resultat).toBeInstanceOf(UrlTree);
    expect(TestBed.inject(Router).serializeUrl(resultat as UrlTree)).toBe('/connexion');
  });
});
