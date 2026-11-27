import { Injectable, inject, signal } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { Observable, map, of, tap } from 'rxjs';

import { Api } from './api';

/** Mémorise « les paramètres sont configurés » pour ne pas interroger l'API à chaque navigation. */
@Injectable({ providedIn: 'root' })
export class Configuration {
  private readonly api = inject(Api);
  private readonly etat = signal(false);

  readonly configure = this.etat.asReadonly();

  verifier(): Observable<boolean> {
    if (this.etat()) {
      return of(true);
    }
    return this.api.parametres().pipe(
      map((p) => p.configure),
      tap((ok) => this.etat.set(ok)),
    );
  }

  marquerConfigure(): void {
    this.etat.set(true);
  }
}

/**
 * Premier lancement : tant que {@code GET /api/parametres} répond {@code configure: false}, tout écran métier
 * renvoie vers l'écran Paramètres (sans quoi {@code POST /api/tickets} répond 409).
 */
export const configureGuard: CanActivateFn = () => {
  const router = inject(Router);
  return inject(Configuration)
    .verifier()
    .pipe(map((ok) => (ok ? true : router.createUrlTree(['/parametres']))));
};
