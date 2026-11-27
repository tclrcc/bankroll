import { httpResource } from '@angular/common/http';
import { Component, computed, inject } from '@angular/core';
import { Router } from '@angular/router';

import { Auth } from '../core/auth';

interface Health {
  status: string;
}

/** Accueil (vide au lot 1) : affiche l'état de l'API et permet de se déconnecter. */
@Component({
  selector: 'app-accueil',
  templateUrl: './accueil.html',
  styleUrl: './accueil.scss',
})
export class Accueil {
  private readonly auth = inject(Auth);
  private readonly router = inject(Router);

  protected readonly utilisateur = this.auth.utilisateur;
  protected readonly health = httpResource<Health>(() => 'api/health');
  protected readonly etatApi = computed(() => {
    if (this.health.isLoading()) {
      return 'chargement';
    }
    return this.health.hasValue() && this.health.value().status === 'UP' ? 'UP' : 'indisponible';
  });

  protected seDeconnecter(): void {
    this.auth.deconnexion().subscribe({
      complete: () => void this.router.navigate(['/connexion']),
      error: () => void this.router.navigate(['/connexion']),
    });
  }
}
