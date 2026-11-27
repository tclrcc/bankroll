import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { Accueil } from './accueil';

describe('Accueil', () => {
  let fixture: ComponentFixture<Accueil>;
  let http: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Accueil],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(Accueil);
    fixture.detectChanges();
    TestBed.tick();
  });

  afterEach(() => http.verify());

  const badge = () => (fixture.nativeElement as HTMLElement).querySelector('.badge')!;

  it('affiche UP quand /api/health répond UP', async () => {
    http.expectOne('api/health').flush({ status: 'UP' });
    await fixture.whenStable();

    expect(badge().textContent?.trim()).toBe('UP');
    expect(badge().classList).toContain('ok');
  });

  it('affiche « indisponible » quand /api/health échoue', async () => {
    http.expectOne('api/health').flush({ status: 'DOWN' }, { status: 503, statusText: 'Service Unavailable' });
    await fixture.whenStable();

    expect(badge().textContent?.trim()).toBe('indisponible');
    expect(badge().classList).toContain('ko');
  });
});
