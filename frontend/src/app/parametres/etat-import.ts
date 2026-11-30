import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';

import { Api, RapportImport, problemeDe } from '../core/api';
import { formatDateHeure } from '../core/format';

/** Plus de numéros de ligne que cela : on abrège (« … et 12 autres »). */
const LIGNES_AFFICHEES = 15;

const DECLENCHEURS: Record<string, string> = { MANUEL: 'manuel', PLANIFIE: 'planifié' };

/** État et rapport du dernier import du journal (SPEC §7, §8) + bouton « Synchroniser ». */
@Component({
  selector: 'app-parametres-import',
  templateUrl: './etat-import.html',
  styleUrl: './etat-import.scss',
})
export class ParametresImport implements OnInit {
  private readonly api = inject(Api);

  protected readonly rapport = signal<RapportImport | null>(null);
  protected readonly chargement = signal(true);
  protected readonly enCours = signal(false);
  protected readonly erreur = signal<string | null>(null);
  protected readonly dateHeure = formatDateHeure;

  ngOnInit(): void {
    this.api.dernierImport().subscribe({
      next: (rapport) => {
        this.rapport.set(rapport);
        this.chargement.set(false);
      },
      error: () => {
        this.erreur.set("Impossible de charger l'état de l'import.");
        this.chargement.set(false);
      },
    });
  }

  protected declencheur(r: RapportImport): string {
    return DECLENCHEURS[r.declencheur] ?? r.declencheur;
  }

  protected compteurs(r: RapportImport): { libelle: string; valeur: number }[] {
    return [
      { libelle: 'Lues', valeur: r.lues },
      { libelle: 'Créées', valeur: r.creees },
      { libelle: 'Mises à jour', valeur: r.misesAJour },
      { libelle: 'Inchangées', valeur: r.inchangees },
      { libelle: 'Ignorées', valeur: r.ignorees },
      { libelle: 'Devenues absentes', valeur: r.devenuesAbsentes },
      { libelle: 'Résultats reportés', valeur: r.resultatsReportes },
    ];
  }

  protected lignes(lignes: number[]): string {
    const visibles = lignes.slice(0, LIGNES_AFFICHEES).join(', ');
    return lignes.length > LIGNES_AFFICHEES ? `${visibles} … et ${lignes.length - LIGNES_AFFICHEES} autres` : visibles;
  }

  protected synchroniser(): void {
    if (this.enCours()) {
      return;
    }
    this.enCours.set(true);
    this.erreur.set(null);
    this.api.synchroniserJournal().subscribe({
      next: (rapport) => {
        this.rapport.set(rapport);
        this.enCours.set(false);
      },
      error: (error: unknown) => {
        this.enCours.set(false);
        const indisponible = error instanceof HttpErrorResponse && (error.status === 502 || error.status === 503 || error.status === 504);
        this.erreur.set(
          indisponible
            ? (problemeDe(error)?.detail ?? 'Google Sheets est momentanément indisponible. Réessayez dans un instant.')
            : (problemeDe(error)?.detail ?? 'Synchronisation impossible. Réessayez.'),
        );
      },
    });
  }
}
