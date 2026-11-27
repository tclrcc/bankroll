import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Observable, catchError, finalize, map, of, tap } from 'rxjs';

export interface UtilisateurCourant {
  utilisateur: string;
}

/** Session de l'utilisateur unique. URLs relatives : résolues sous le base href /bankroll/. */
@Injectable({ providedIn: 'root' })
export class Auth {
  private readonly http = inject(HttpClient);
  private readonly utilisateurCourant = signal<string | null>(null);

  readonly utilisateur = this.utilisateurCourant.asReadonly();
  readonly connecte = computed(() => this.utilisateurCourant() !== null);

  /** Interroge le serveur ; au passage, le serveur pose le cookie XSRF-TOKEN nécessaire à la connexion. */
  verifierSession(): Observable<boolean> {
    return this.http.get<UtilisateurCourant>('api/auth/me').pipe(
      tap((u) => this.utilisateurCourant.set(u.utilisateur)),
      map(() => true),
      catchError(() => {
        this.utilisateurCourant.set(null);
        return of(false);
      }),
    );
  }

  connexion(identifiant: string, motDePasse: string, resterConnecte: boolean): Observable<void> {
    const body = new HttpParams()
      .set('username', identifiant)
      .set('password', motDePasse)
      .set('remember-me', String(resterConnecte));
    return this.http
      .post<UtilisateurCourant>('api/auth/login', body.toString(), {
        headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
      })
      .pipe(
        tap((u) => this.utilisateurCourant.set(u.utilisateur)),
        map(() => undefined),
      );
  }

  deconnexion(): Observable<void> {
    return this.http.post<void>('api/auth/logout', null).pipe(finalize(() => this.marquerDeconnecte()));
  }

  marquerDeconnecte(): void {
    this.utilisateurCourant.set(null);
  }
}
