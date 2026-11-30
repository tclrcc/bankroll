import { Routes } from '@angular/router';

import { authGuard } from './core/auth-guard';
import { configureGuard } from './core/configuration';

export const routes: Routes = [
  {
    path: 'connexion',
    title: 'Connexion · Bankroll',
    loadComponent: () => import('./connexion/connexion').then((m) => m.Connexion),
  },
  {
    path: 'parametres',
    title: 'Paramètres · Bankroll',
    canActivate: [authGuard],
    loadComponent: () => import('./parametres/parametres').then((m) => m.Parametres),
  },
  {
    path: '',
    pathMatch: 'full',
    title: 'Bankroll',
    canActivate: [authGuard, configureGuard],
    loadComponent: () => import('./accueil/accueil').then((m) => m.Accueil),
  },
  {
    path: 'nouveau-ticket',
    title: 'Nouveau ticket · Bankroll',
    canActivate: [authGuard, configureGuard],
    loadComponent: () => import('./nouveau-ticket/nouveau-ticket').then((m) => m.NouveauTicket),
  },
  {
    path: 'a-regler',
    title: 'À régler · Bankroll',
    canActivate: [authGuard, configureGuard],
    loadComponent: () => import('./a-regler/a-regler').then((m) => m.ARegler),
  },
  {
    path: 'mouvements',
    title: 'Mouvements · Bankroll',
    canActivate: [authGuard, configureGuard],
    loadComponent: () => import('./mouvements/mouvements').then((m) => m.Mouvements),
  },
  {
    path: 'stats',
    title: 'Stats · Bankroll',
    canActivate: [authGuard, configureGuard],
    loadComponent: () => import('./stats/stats').then((m) => m.Stats),
  },
  {
    path: 'historique',
    title: 'Historique · Bankroll',
    canActivate: [authGuard, configureGuard],
    loadComponent: () => import('./historique/historique').then((m) => m.Historique),
  },
  {
    path: 'historique/:id',
    title: 'Ticket · Bankroll',
    canActivate: [authGuard, configureGuard],
    loadComponent: () => import('./historique/detail-ticket').then((m) => m.DetailTicket),
  },
  {
    path: 'historique/:id/modifier',
    title: 'Modifier le ticket · Bankroll',
    canActivate: [authGuard, configureGuard],
    loadComponent: () => import('./historique/edition-ticket').then((m) => m.EditionTicket),
  },
  { path: '**', redirectTo: '' },
];
