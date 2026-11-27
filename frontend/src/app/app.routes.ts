import { Routes } from '@angular/router';

import { authGuard } from './core/auth-guard';

export const routes: Routes = [
  {
    path: 'connexion',
    title: 'Connexion · Bankroll',
    loadComponent: () => import('./connexion/connexion').then((m) => m.Connexion),
  },
  {
    path: '',
    pathMatch: 'full',
    title: 'Bankroll',
    canActivate: [authGuard],
    loadComponent: () => import('./accueil/accueil').then((m) => m.Accueil),
  },
  { path: '**', redirectTo: '' },
];
