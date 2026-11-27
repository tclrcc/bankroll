import { httpResource } from '@angular/common/http';
import { Component, computed, inject } from '@angular/core';
import { Router, RouterLink } from '@angular/router';

import { Alerte, Bilan, Resume, ResumeConfigure } from '../core/api';
import { Auth } from '../core/auth';
import { EurosPipe, classeGain, formatEuros, formatJour } from '../core/format';

/** Accueil (SPEC §8) : cartes bankroll, bilans, alertes, « + Ticket » et raccourci « À régler (n) ». */
@Component({
  selector: 'app-accueil',
  imports: [RouterLink, EurosPipe],
  templateUrl: './accueil.html',
  styleUrl: './accueil.scss',
})
export class Accueil {
  private readonly auth = inject(Auth);
  private readonly router = inject(Router);

  protected readonly resume = httpResource<Resume>(() => 'api/bankroll/resume');
  protected readonly donnees = computed<ResumeConfigure | null>(() => {
    const r = this.resume.hasValue() ? this.resume.value() : null;
    return r?.configure ? r : null;
  });
  protected readonly bilans = computed<{ libelle: string; bilan: Bilan }[]>(() => {
    const d = this.donnees();
    return d
      ? [
          { libelle: "Aujourd'hui", bilan: d.bilanJour },
          { libelle: 'Semaine', bilan: d.bilanSemaine },
          { libelle: 'Mois', bilan: d.bilanMois },
        ]
      : [];
  });
  protected readonly gain = classeGain;
  protected readonly jour = formatJour;

  protected libelleAlerte(a: Alerte): string {
    const d = a.depassement;
    const quoi = d.type === 'STOP_LOSS_HEBDO' ? 'hebdomadaire' : 'mensuel';
    return `Stop-loss ${quoi} atteint : perte nette de ${formatEuros(d.valeur)} (seuil ${formatEuros(d.seuil)}).`;
  }

  protected seDeconnecter(): void {
    this.auth.deconnexion().subscribe({
      complete: () => void this.router.navigate(['/connexion']),
      error: () => void this.router.navigate(['/connexion']),
    });
  }
}
