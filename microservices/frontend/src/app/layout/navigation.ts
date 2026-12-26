import { Role } from '../core/auth/auth.models';

/** Entrées du menu latéral. Une seule source : le menu et le fil d'Ariane la partagent. */
export interface EntreeNavigation {
  libelle: string;
  chemin: string;
  icone: 'dashboard' | 'examens' | 'segmentation' | 'revue' | 'historique' | 'modeles' | 'comptes' | 'parametres';
  roles?: Role[];   // absent = visible par tous les utilisateurs connectés
}

export interface GroupeNavigation {
  titre?: string;
  entrees: EntreeNavigation[];
}

export const NAVIGATION: GroupeNavigation[] = [
  {
    entrees: [
      { libelle: 'Tableau de bord', chemin: '/tableau-de-bord', icone: 'dashboard' },
      { libelle: 'Examens', chemin: '/examens', icone: 'examens' },
      { libelle: 'Segmentation', chemin: '/segmentation', icone: 'segmentation' },
      { libelle: 'Revue', chemin: '/revue', icone: 'revue' },
      { libelle: 'Historique', chemin: '/historique', icone: 'historique' },
    ],
  },
  {
    titre: 'Administration',
    entrees: [
      { libelle: 'Modèles', chemin: '/modeles', icone: 'modeles', roles: ['ADMIN'] },
      { libelle: 'Comptes', chemin: '/comptes', icone: 'comptes', roles: ['ADMIN'] },
    ],
  },
  {
    entrees: [{ libelle: 'Paramètres', chemin: '/parametres', icone: 'parametres' }],
  },
];
