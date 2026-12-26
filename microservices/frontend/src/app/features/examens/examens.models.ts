/** Contrats d'exam-image-service (dossier de conception, « API d'exam-image-service »). */

export type JeuDonnees = 'BUSI' | 'KVASIR';
export type Modalite = 'ECHOGRAPHIE' | 'COLOSCOPIE';
export type StatutExamen = 'CREE' | 'SEGMENTE' | 'VALIDE';

/** Ligne de GET /api/v1/exams. */
export interface ExamenResume {
  examId: string;
  reference: string;
  jeuDonnees: JeuDonnees;
  modalite: Modalite;
  statut: StatutExamen;
  dateCreation: string;
}

/** Réponse de GET /api/v1/exams/{id} et de POST /api/v1/exams. */
export interface Examen extends ExamenResume {
  dateExamen: string | null;
  commentaire: string | null;
  imageUri: string;
  largeur: number;
  hauteur: number;
  metadonnees: Record<string, string> | null;
}

/** Partie JSON « metadonnees » du formulaire multipart de POST /api/v1/exams. */
export interface CreationExamen {
  jeuDonnees: JeuDonnees;
  modalite: Modalite;
  dateExamen: string | null;
  commentaire: string | null;
  metadonnees: Record<string, string>;
}

/** Pagination d'exam-image-service : { content, page, size, totalElements } (format du dossier de conception). */
export interface PageExamens {
  content: ExamenResume[];
  page: number;
  size: number;
  totalElements: number;
}

export interface FiltresExamens {
  jeuDonnees?: JeuDonnees | null;
  statut?: StatutExamen | null;
}

export const JEUX_DONNEES: { valeur: JeuDonnees; libelle: string; modalite: Modalite; description: string }[] = [
  { valeur: 'BUSI', libelle: 'BUSI', modalite: 'ECHOGRAPHIE', description: 'Échographie mammaire' },
  { valeur: 'KVASIR', libelle: 'Kvasir-SEG', modalite: 'COLOSCOPIE', description: 'Coloscopie (polypes)' },
];

export const LIBELLES_MODALITE: Record<Modalite, string> = { ECHOGRAPHIE: 'Échographie', COLOSCOPIE: 'Coloscopie' };

export const STATUTS: { valeur: StatutExamen; libelle: string; ton: 'neutre' | 'info' | 'succes' }[] = [
  { valeur: 'CREE', libelle: 'À segmenter', ton: 'neutre' },
  { valeur: 'SEGMENTE', libelle: 'Segmenté', ton: 'info' },
  { valeur: 'VALIDE', libelle: 'Validé', ton: 'succes' },
];

export const statut = (s: StatutExamen) => STATUTS.find((x) => x.valeur === s) ?? STATUTS[0]!;
export const libelleJeu = (j: JeuDonnees) => JEUX_DONNEES.find((x) => x.valeur === j)?.libelle ?? j;

/** Règles de téléversement (UC-01) : vérifiées ici pour un retour immédiat, et de nouveau par le serveur. */
export const TAILLE_MAX_OCTETS = 10 * 1024 * 1024;
export const TYPES_ACCEPTES = ['image/png', 'image/jpeg'];
