import { Component, input, output } from '@angular/core';

import { ResultatSelection, SelectionTicket } from '../core/api';

/**
 * Boutons G / P / A d'une sélection (SPEC §8) : partagés par « À régler », le détail de l'Historique et le réglage
 * rapide de la liste. Un tap sur le résultat déjà posé le remet « en attente » : {@link choisi} émet le résultat à
 * poser, le parent fait l'appel.
 */
@Component({
  selector: 'app-resultat-boutons',
  templateUrl: './resultat-boutons.html',
  styleUrl: './resultat-boutons.scss',
})
export class ResultatBoutons {
  readonly selection = input.required<SelectionTicket>();
  readonly desactive = input(false);
  readonly choisi = output<ResultatSelection>();

  protected readonly boutons: { resultat: ResultatSelection; lettre: string; libelle: string }[] = [
    { resultat: 'GAGNE', lettre: 'G', libelle: 'Gagné' },
    { resultat: 'PERDU', lettre: 'P', libelle: 'Perdu' },
    { resultat: 'ANNULE', lettre: 'A', libelle: 'Annulé' },
  ];

  protected choisir(resultat: ResultatSelection): void {
    this.choisi.emit(this.selection().resultat === resultat ? 'EN_ATTENTE' : resultat);
  }
}
