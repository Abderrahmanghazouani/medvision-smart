/** Contrats de segmentation-service (/api/v1/segmentations). */

export type Modele = 'unet' | 'unetpp' | 'segformer';
export type StatutSegmentation = 'EN_COURS' | 'TERMINEE' | 'ECHEC';

/** Réponse de POST /segmentations, GET /segmentations/{id} et GET /segmentations?examId=. */
export interface Segmentation {
  segmentationId: string;
  statut: StatutSegmentation;
  latenceMs: number | null;
  surfacePx: number | null;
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
