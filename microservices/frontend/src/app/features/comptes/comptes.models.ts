import { Role } from '../../core/auth/auth.models';

/** Corps de POST /api/v1/users (CreationUtilisateurDto côté auth-service). */
export interface CreationCompte {
  email: string;
  nomAffiche: string;
  motDePasse: string;
  roles: Role[];
}

export const ROLES: { valeur: Role; libelle: string; description: string }[] = [
  { valeur: 'RADIOLOGUE', libelle: 'Radiologue', description: 'Téléverse des examens, lance des segmentations, revoit les masques.' },
  { valeur: 'ADMIN', libelle: 'Administrateur', description: 'Gère les comptes et les modèles.' },
];

export const libelleRole = (role: Role): string => ROLES.find((r) => r.valeur === role)?.libelle ?? role;
