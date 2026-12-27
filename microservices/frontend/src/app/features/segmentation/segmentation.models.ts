/** Contrats de segmentation-service (/api/v1/segmentations). */

export type Modele = 'unet' | 'unetpp' | 'segformer';
export type StatutSegmentation = 'EN_COURS' | 'TERMINEE' | 'ECHEC';

/** Réponse de POST /segmentations, GET /segmentations/{id} et GET /segmentations?examId=. */
export interface Segmentation {
  segmentationId: string;
  statut: StatutSegmentation;
  latenceMs: number | null;
  surfacePx: number | null;
  /** Champs ajoutés par segmentation-service (PR #14) : absents des anciennes réponses. */
  modele?: string | null;
  jeuDonnees?: string | null;
  /** Dice entre le masque IA et le masque validé par le radiologue (rempli après la revue). */
  diceScore?: number | null;
  dateCreation?: string | null;
}

/** Réponse de GET /segmentations/stats (tableau de bord). */
export interface StatsSegmentation {
  nb: number;
  /** Clé = modèle (unet, unetpp, segformer), valeur = latence moyenne en ms. */
  latenceMoyenneParModeleMs: Record<string, number>;
  /** null tant qu'aucune revue n'a été validée. */
  diceIaHumainMoyen: number | null;
}

/** Les trois architectures entraînées dans la partie Deep Learning (une version par jeu de données). */
export const MODELES: { valeur: Modele; libelle: string; description: string }[] = [
  { valeur: 'unet', libelle: 'U-Net', description: 'Encodeur-décodeur avec connexions de saut : la référence.' },
  { valeur: 'unetpp', libelle: 'U-Net++', description: 'Connexions de saut imbriquées : contours plus fins.' },
  { valeur: 'segformer', libelle: 'SegFormer', description: 'Transformer : meilleur Dice sur nos deux jeux de données.' },
];

export const STATUTS_SEGMENTATION: Record<StatutSegmentation, { libelle: string; ton: 'neutre' | 'succes' | 'danger' }> = {
  EN_COURS: { libelle: 'En cours', ton: 'neutre' },
  TERMINEE: { libelle: 'Terminée', ton: 'succes' },
  ECHEC: { libelle: 'Échec', ton: 'danger' },
};

/** Libellé lisible d'un modèle, quelle que soit la casse renvoyée par le serveur (SEGFORMER, segformer…). */
export function libelleModele(modele: string | null | undefined): string {
  if (!modele) return '';
  const m = MODELES.find((x) => x.valeur === modele.toLowerCase());
  return m ? m.libelle : modele;
}
