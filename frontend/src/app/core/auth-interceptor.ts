import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';

import { Auth } from './auth';

/** Les appels d'authentification gèrent eux-mêmes leur 401. */
const URLS_AUTH = ['api/auth/me', 'api/auth/login'];

/** Session expirée (401) sur un appel métier : retour à l'écran de connexion. */
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(Auth);
  const router = inject(Router);
  return next(req).pipe(
    catchError((error: unknown) => {
      if (error instanceof HttpErrorResponse && error.status === 401 && !URLS_AUTH.includes(req.url)) {
        auth.marquerDeconnecte();
        void router.navigate(['/connexion']);
      }
      return throwError(() => error);
    }),
  );
};
