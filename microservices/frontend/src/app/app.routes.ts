import { Routes } from '@angular/router';
import { authGuard } from './core/guards/auth.guard';
import { guestGuard } from './core/guards/guest.guard';
import { roleGuard } from './core/guards/role.guard';
import { ShellComponent } from './layout/shell/shell';

/** Page provisoire : chaque écran métier attend l'intégration de son microservice. */
const aVenir = (chemin: string, titre: string, service: string, roles?: string[]) => ({
  path: chemin,
  loadComponent: () => import('./features/a-venir/a-venir').then((m) => m.AVenirComponent),
  data: { breadcrumb: titre, titre, service, ...(roles ? { roles } : {}) },
  ...(roles ? { canActivate: [roleGuard] } : {}),
});

export const routes: Routes = [
  {
    path: 'login',
    title: 'Connexion · MedVision Smart',
    canActivate: [guestGuard],
    loadComponent: () => import('./features/auth/login/login').then((m) => m.LoginComponent),
  },
  {
    path: '',
    component: ShellComponent,
    canActivate: [authGuard],
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'tableau-de-bord' },
      {
        path: 'tableau-de-bord',
        title: 'Tableau de bord · MedVision Smart',
        data: { breadcrumb: 'Tableau de bord' },
        loadComponent: () => import('./features/dashboard/dashboard').then((m) => m.DashboardComponent),
      },
      aVenir('examens', 'Examens', 'exam-image-service'),
      aVenir('segmentation', 'Segmentation', 'segmentation-service'),
      aVenir('revue', 'Revue', 'mask-review-service'),
      aVenir('historique', 'Historique', 'segmentation-service'),
      aVenir('modeles', 'Modèles', 'ai-inference', ['ADMIN']),
      aVenir('comptes', 'Comptes', 'auth-service (gestion des comptes)', ['ADMIN']),
      {
        path: 'parametres',
        title: 'Paramètres · MedVision Smart',
        data: { breadcrumb: 'Paramètres' },
        loadComponent: () => import('./features/parametres/parametres').then((m) => m.ParametresComponent),
      },
    ],
  },
  { path: '**', redirectTo: '' },
];
