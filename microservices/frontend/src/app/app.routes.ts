import { Routes } from '@angular/router';
import { authGuard } from './core/guards/auth.guard';
import { guestGuard } from './core/guards/guest.guard';
import { roleGuard } from './core/guards/role.guard';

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
    loadComponent: () => import('./layout/shell/shell').then((m) => m.ShellComponent),
    canActivate: [authGuard],
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'tableau-de-bord' },
      {
        path: 'tableau-de-bord',
        title: 'Tableau de bord · MedVision Smart',
        data: { breadcrumb: 'Tableau de bord' },
        loadComponent: () => import('./features/dashboard/dashboard').then((m) => m.DashboardComponent),
      },
      {
        path: 'examens',
        data: { breadcrumb: 'Examens' },
        children: [
          {
            path: '',
            title: 'Examens · MedVision Smart',
            loadComponent: () => import('./features/examens/examens').then((m) => m.ExamensComponent),
          },
          {
            path: 'nouveau',
            title: 'Téléverser un examen · MedVision Smart',
            data: { breadcrumb: 'Téléverser' },
            loadComponent: () => import('./features/examens/televersement').then((m) => m.TeleversementComponent),
          },
          {
            path: ':id',
            title: 'Examen · MedVision Smart',
            data: { breadcrumb: 'Détail' },
            loadComponent: () => import('./features/examens/examen-detail').then((m) => m.ExamenDetailComponent),
          },
        ],
      },
      aVenir('segmentation', 'Segmentation', 'segmentation-service'),
      aVenir('revue', 'Revue', 'mask-review-service'),
      aVenir('historique', 'Historique', 'segmentation-service'),
      aVenir('modeles', 'Modèles', 'ai-inference', ['ADMIN']),
      {
        path: 'comptes',
        title: 'Comptes · MedVision Smart',
        canActivate: [roleGuard],
        data: { breadcrumb: 'Comptes', roles: ['ADMIN'] },
        loadComponent: () => import('./features/comptes/comptes').then((m) => m.ComptesComponent),
      },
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
