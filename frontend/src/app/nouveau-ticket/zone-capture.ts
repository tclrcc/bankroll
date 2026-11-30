import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, inject, output, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';

import { Api, LectureCapture, problemeDe } from '../core/api';

const FORMATS = ['image/png', 'image/jpeg'];
const TAILLE_MAX = 5 * 1024 * 1024;
const A_LA_MAIN = 'Vous pouvez saisir le ticket à la main ci-dessous.';

/**
 * Coller ou choisir la capture d'un ticket Betclic (SPEC §13). Présente à l'étape 1 de la création seulement ; tant
 * qu'elle est affichée, Ctrl+V fonctionne partout dans la page.
 */
@Component({
  selector: 'app-zone-capture',
  templateUrl: './zone-capture.html',
  styleUrl: './zone-capture.scss',
  host: { '(document:paste)': 'surCollage($event)' },
})
export class ZoneCapture {
  private readonly api = inject(Api);
  private readonly destroyRef = inject(DestroyRef);

  readonly lue = output<LectureCapture>();

  protected readonly enCours = signal(false);
  protected readonly erreur = signal<string | null>(null);

  /** Ctrl+V : seulement si le presse-papiers contient une image ; le collage de texte reste normal. */
  protected surCollage(evenement: ClipboardEvent): void {
    const donnees = evenement.clipboardData;
    const image = [...(donnees?.files ?? [])].find((f) => f.type.startsWith('image/'));
    if (!donnees || !image || (dansUnChamp(evenement.target) && donnees.getData('text/plain') !== '')) {
      return;
    }
    evenement.preventDefault();
    this.lire(image);
  }

  /** Bouton « Coller une capture » : le navigateur peut demander l'autorisation de lire le presse-papiers. */
  protected async coller(): Promise<void> {
    if (!navigator.clipboard?.read) {
      this.erreur.set('Ce navigateur ne permet pas de coller avec ce bouton : utilisez Ctrl+V ou « Choisir une image ».');
      return;
    }
    this.erreur.set(null);
    try {
      for (const element of await navigator.clipboard.read()) {
        const type = FORMATS.find((f) => element.types.includes(f));
        if (type) {
          this.lire(await element.getType(type));
          return;
        }
      }
      this.erreur.set("Le presse-papiers ne contient pas d'image PNG ou JPEG.");
    } catch {
      this.erreur.set('Accès au presse-papiers refusé : utilisez Ctrl+V ou « Choisir une image ».');
    }
  }

  protected choisir(champ: HTMLInputElement): void {
    const image = champ.files?.[0];
    // Vidé pour pouvoir choisir deux fois de suite la même image.
    champ.value = '';
    if (image) {
      this.lire(image);
    }
  }

  private lire(image: Blob): void {
    if (this.enCours()) {
      return;
    }
    if (!FORMATS.includes(image.type)) {
      this.erreur.set(`Seules les images PNG et JPEG sont acceptées. ${A_LA_MAIN}`);
      return;
    }
    if (image.size > TAILLE_MAX) {
      this.erreur.set(`L'image dépasse 5 Mo. ${A_LA_MAIN}`);
      return;
    }
    this.enCours.set(true);
    this.erreur.set(null);
    this.api
      .lireCapture(image)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (lecture) => {
          this.enCours.set(false);
          this.lue.emit(lecture);
        },
        error: (error: unknown) => {
          this.enCours.set(false);
          this.erreur.set(`${messageErreur(error)} ${A_LA_MAIN}`);
        },
      });
  }
}

function dansUnChamp(cible: EventTarget | null): boolean {
  return cible instanceof HTMLInputElement || cible instanceof HTMLTextAreaElement;
}

function messageErreur(error: unknown): string {
  switch (error instanceof HttpErrorResponse ? error.status : -1) {
    // 413 peut venir de nginx, sans ProblemDetail.
    case 413:
      return "L'image est trop lourde (5 Mo maximum).";
    case 415:
      return 'Seules les images PNG et JPEG sont acceptées.';
    case 422:
      return problemeDe(error)?.type === 'capture-illisible'
        ? 'Lecture impossible : aucun ticket Betclic lisible sur cette image.'
        : 'Lecture impossible.';
    case 503:
      return `Lecture indisponible. ${problemeDe(error)?.detail ?? ''}`.trim();
    default:
      return 'Lecture impossible. Vérifiez la connexion puis réessayez.';
  }
}
