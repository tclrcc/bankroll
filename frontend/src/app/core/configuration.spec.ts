import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, Router, RouterStateSnapshot, UrlTree, provideRouter } from '@angular/router';
import { Observable, firstValueFrom } from 'rxjs';

import { configureGuard } from './configuration';

describe('configureGuard (premier lancement)', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  const executer = () =>
    firstValueFrom(
      TestBed.runInInjectionContext(() => configureGuard({} as ActivatedRouteSnapshot, {} as RouterStateSnapshot)) as Observable<
        boolean | UrlTree
      >,
    );

  it('redirige vers /parametres tant que GET /api/parametres répond configure: false', async () => {
    const promesse = executer();
    http.expectOne('api/parametres').flush({ configure: false });

    const resultat = await promesse;
    expect(resultat).toBeInstanceOf(UrlTree);
    expect(TestBed.inject(Router).serializeUrl(resultat as UrlTree)).toBe('/parametres');
  });

  it('laisse passer une fois configuré, puis ne réinterroge plus l’API', async () => {
    const premiere = executer();
    http.expectOne('api/parametres').flush({ configure: true });
    expect(await premiere).toBe(true);

    expect(await executer()).toBe(true);
    http.expectNone('api/parametres');
  });
});
