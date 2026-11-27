import { coteCombinee } from './cote';

/** Cote pré-remplie, SPEC §5.4 : produit des cotes arrondi une fois à 2 décimales HALF_UP. */
describe('coteCombinee (pré-remplissage SPEC §5.4)', () => {
  it('renvoie la cote seule pour un simple', () => {
    expect(coteCombinee([1.85])).toBe(1.85);
  });

  it('multiplie les cotes d’un combiné de 3 : 1,54 × 1,50 × 2,00 = 4,62', () => {
    expect(coteCombinee([1.54, 1.5, 2])).toBe(4.62);
  });

  it('arrondit une seule fois, à la fin', () => {
    // 1,55 × 1,55 × 1,55 = 3,723875 → 3,72
    expect(coteCombinee([1.55, 1.55, 1.55])).toBe(3.72);
    // 1,33 × 1,33 = 1,7689 → 1,77
    expect(coteCombinee([1.33, 1.33])).toBe(1.77);
  });

  it('arrondit HALF_UP sans erreur de flottant (1,005 → 1,01, alors que toFixed donne 1,00)', () => {
    expect(coteCombinee([1.005])).toBe(1.01);
    expect(coteCombinee([1.005, 1])).toBe(1.01);
    // 2,675 × 1 : le flottant vaut 2,67499999… → HALF_UP exact : 2,68
    expect(coteCombinee([2.675])).toBe(2.68);
  });

  it('gère les cotes à 3 décimales stockées par le serveur', () => {
    expect(coteCombinee([1.234, 2.5])).toBe(3.09); // 3,085 → 3,09
  });

  it('renvoie null sans sélection ou avec une cote invalide', () => {
    expect(coteCombinee([])).toBeNull();
    expect(coteCombinee([1.5, 0])).toBeNull();
    expect(coteCombinee([Number.NaN])).toBeNull();
  });
});
