/** Contrats de mask-review-service (/api/v1/reviews). */

export type StatutRevue = 'EN_ATTENTE' | 'VALIDEE' | 'CORRIGEE' | 'REJETEE';
export type TypeDecision = 'VALIDER' | 'CORRIGER' | 'REJETER';

export interface Decision {
  decisionId: string;
  version: number;
  statut: StatutRevue;
  type: TypeDecision;
  commentaire: string | null;
  auteurId: string;
  date: string;
  masqueCorrige: boolean;
}

export interface Revue {
  revueId: string;
  segmentationId: string;
  examId: string;
  modele: string;
  masqueSourceUrl: string;
  statut: StatutRevue;
  dateCreation: string;
  dateDerniereDecision: string | null;
  verrou: number;                    // à renvoyer avec la décision (verrou optimiste, 409 si changé)
  derniereDecision: Decision | null;
}

export interface PageRevues {
  content: Revue[];
  page: number;
  size: number;
  totalElements: number;
}

export const STATUTS_REVUE: Record<StatutRevue, { libelle: string; ton: 'neutre' | 'succes' | 'info' | 'danger' }> = {
  EN_ATTENTE: { libelle: 'À revoir', ton: 'neutre' },
  VALIDEE: { libelle: 'Validée', ton: 'succes' },
  CORRIGEE: { libelle: 'Corrigée', ton: 'info' },
  REJETEE: { libelle: 'Rejetée', ton: 'danger' },
};

export const DECISIONS: { valeur: TypeDecision; libelle: string; description: string }[] = [
  { valeur: 'VALIDER', libelle: 'Valider', description: 'Le masque proposé par l’IA est correct.' },
  { valeur: 'CORRIGER', libelle: 'Corriger', description: 'Je fournis un masque corrigé (PNG noir et blanc, même taille que l’image).' },
  { valeur: 'REJETER', libelle: 'Rejeter', description: 'Le masque est inutilisable ; aucun masque ne sera validé.' },
];

export const libelleDecision = (t: TypeDecision) => DECISIONS.find((d) => d.valeur === t)?.libelle ?? t;

/** Noms des modèles tels que segmentation-service les publie (en majuscules dans l'événement). */
export const libelleModele = (m: string): string =>
  ({ UNET: 'U-Net', UNETPP: 'U-Net++', SEGFORMER: 'SegFormer' } as Record<string, string>)[m?.toUpperCase()] ?? m;
