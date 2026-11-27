import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { map } from 'rxjs';

import { Auth } from './auth';

export const authGuard: CanActivateFn = () => {
  const auth = inject(Auth);
  const router = inject(Router);
  if (auth.connecte()) {
    return true;
  }
  return auth.verifierSession().pipe(map((ok) => (ok ? true : router.createUrlTree(['/connexion']))));
};
