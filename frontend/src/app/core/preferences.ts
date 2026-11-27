import { Injectable } from '@angular/core';

const CLE_CATEGORIE = 'bankroll.derniereCategorie';

/** Petites préférences d'usage, gardées dans le navigateur ; l'appli fonctionne sans (mode privé, stockage bloqué). */
@Injectable({ providedIn: 'root' })
export class Preferences {
  derniereCategorie(): number | null {
    try {
      const valeur = Number(localStorage.getItem(CLE_CATEGORIE));
      return Number.isInteger(valeur) && valeur > 0 ? valeur : null;
    } catch {
      return null;
    }
  }

  memoriserCategorie(id: number): void {
    try {
      localStorage.setItem(CLE_CATEGORIE, String(id));
    } catch {
      // Stockage indisponible : on retombera sur la première catégorie.
    }
  }
}
