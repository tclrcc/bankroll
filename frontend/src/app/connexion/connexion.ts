import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';

import { Auth } from '../core/auth';

@Component({
  selector: 'app-connexion',
  imports: [ReactiveFormsModule],
  templateUrl: './connexion.html',
  styleUrl: './connexion.scss',
})
export class Connexion implements OnInit {
  private readonly auth = inject(Auth);
  private readonly router = inject(Router);

  protected readonly form = inject(NonNullableFormBuilder).group({
    identifiant: ['', Validators.required],
    motDePasse: ['', Validators.required],
    resterConnecte: [true],
  });
  protected readonly enCours = signal(false);
  protected readonly erreur = signal<string | null>(null);

  ngOnInit(): void {
    // Déjà connecté (cookie remember-me) → accueil. Sinon, cet appel récupère le cookie XSRF-TOKEN.
    this.auth.verifierSession().subscribe((ok) => {
      if (ok) {
        void this.router.navigate(['/']);
      }
    });
  }

  protected seConnecter(): void {
    if (this.form.invalid || this.enCours()) {
      this.form.markAllAsTouched();
      return;
    }
    const { identifiant, motDePasse, resterConnecte } = this.form.getRawValue();
    this.enCours.set(true);
    this.erreur.set(null);
    this.auth.connexion(identifiant, motDePasse, resterConnecte).subscribe({
      next: () => {
        this.enCours.set(false);
        void this.router.navigate(['/']);
      },
      error: (error: unknown) => {
        this.enCours.set(false);
        this.form.controls.motDePasse.reset();
        this.erreur.set(messageErreur(error));
        if (error instanceof HttpErrorResponse && error.status === 403) {
          // Jeton CSRF absent ou périmé : on en récupère un neuf pour la tentative suivante.
          this.auth.verifierSession().subscribe();
        }
      },
    });
  }
}

function messageErreur(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    switch (error.status) {
      case 401:
        return 'Identifiant ou mot de passe incorrect.';
      case 403:
        return 'Session de connexion expirée, réessayez.';
      case 429:
        return error.error?.detail ?? 'Trop de tentatives. Réessayez plus tard.';
    }
  }
  return 'Serveur injoignable. Réessayez dans un instant.';
}
