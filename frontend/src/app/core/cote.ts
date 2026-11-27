/**
 * Cote pré-remplie d'un combiné (SPEC §5.4) : produit exact des cotes, arrondi UNE fois à 2 décimales HALF_UP.
 * Même règle que `CalculCote.preRemplie` côté serveur. Calcul en entiers (BigInt) : pas d'erreur de flottant
 * (ex. 1,005 doit donner 1,01, pas 1,00).
 */

/** Décompose une cote (nombre JS) en mantisse entière et nombre de décimales, via sa forme décimale la plus courte. */
function decomposer(cote: number): { entier: bigint; decimales: number } {
  const texte = cote.toString();
  if (/e/i.test(texte)) {
    throw new Error(`Cote non représentable : ${texte}`);
  }
  const [partieEntiere, partieDecimale = ''] = texte.split('.');
  return { entier: BigInt(partieEntiere + partieDecimale), decimales: partieDecimale.length };
}

/**
 * @returns le produit arrondi à 2 décimales, ou null si la liste est vide ou contient une cote invalide (≤ 0).
 */
export function coteCombinee(cotes: readonly number[]): number | null {
  if (cotes.length === 0 || cotes.some((c) => !Number.isFinite(c) || c <= 0)) {
    return null;
  }
  let produit = 1n;
  let decimales = 0;
  for (const cote of cotes) {
    const d = decomposer(cote);
    produit *= d.entier;
    decimales += d.decimales;
  }
  // Ramène à 2 décimales : diviseur = 10^(decimales - 2), arrondi HALF_UP (valeurs positives).
  if (decimales <= 2) {
    return Number(produit * 10n ** BigInt(2 - decimales)) / 100;
  }
  const diviseur = 10n ** BigInt(decimales - 2);
  const centiemes = (produit + diviseur / 2n) / diviseur;
  return Number(centiemes) / 100;
}
