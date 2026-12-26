/** Contrats d'auth-service (dossier de conception, tableau « API d'auth-service »). */

export type Role = 'RADIOLOGUE' | 'ADMIN';

export interface LoginRequest {
  email: string;
  motDePasse: string;
}

export interface TokenResponse {
  accessToken: string;
  refreshToken: string;
  expiresIn: number; // secondes
  roles: Role[];
}

export interface Utilisateur {
  id: string;
  email: string;
  nomAffiche: string;
  actif: boolean;
  roles: Role[];
  dateCreation: string;
  derniereConnexion: string | null;
}
