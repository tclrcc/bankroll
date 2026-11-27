import { Injectable, signal } from '@angular/core';

export interface MessageToast {
  texte: string;
  /** Avertissements non bloquants (ex. mise > 5 unités), en orange. */
  avertissements: string[];
}

/** Message éphémère affiché au retour sur l'accueil (« Ticket enregistré »). */
@Injectable({ providedIn: 'root' })
export class Toast {
  private readonly courant = signal<MessageToast | null>(null);
  private minuteur: ReturnType<typeof setTimeout> | undefined;

  readonly message = this.courant.asReadonly();

  afficher(texte: string, avertissements: string[] = []): void {
    this.courant.set({ texte, avertissements });
    clearTimeout(this.minuteur);
    this.minuteur = setTimeout(() => this.fermer(), avertissements.length > 0 ? 8000 : 4000);
  }

  fermer(): void {
    clearTimeout(this.minuteur);
    this.courant.set(null);
  }
}
