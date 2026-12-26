import { Routes } from '@angular/router';
import { authGuard } from './core/guards/auth.guard';
import { guestGuard } from './core/guards/guest.guard';
import { roleGuard } from './core/guards/role.guard';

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
      {
        path: 'segmentation',
        title: 'Segmentation · MedVision Smart',
        data: { breadcrumb: 'Segmentation' },
        loadComponent: () => import('./features/segmentation/segmentation').then((m) => m.SegmentationComponent),
      },
      {
        path: 'revue',
        data: { breadcrumb: 'Revue' },
        children: [
          {
            path: '',
            title: 'Revue · MedVision Smart',
            data: { mode: 'revue' },
            loadComponent: () => import('./features/revue/revues').then((m) => m.RevuesComponent),
          },
          {
            path: ':id',
            title: 'Revue · MedVision Smart',
            data: { breadcrumb: 'Détail' },
            loadComponent: () => import('./features/revue/revue-detail').then((m) => m.RevueDetailComponent),
          },
        ],
      },
      {
        path: 'historique',
        title: 'Historique · MedVision Smart',
        data: { breadcrumb: 'Historique', mode: 'historique' },
        loadComponent: () => import('./features/revue/revues').then((m) => m.RevuesComponent),
      },
      {
        path: 'modeles',
        title: 'Modèles · MedVision Smart',
        canActivate: [roleGuard],
        data: { breadcrumb: 'Modèles', roles: ['ADMIN'] },
        loadComponent: () => import('./features/modeles/modeles').then((m) => m.ModelesComponent),
      },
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
