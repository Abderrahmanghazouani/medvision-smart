import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { LucideArrowRight, LucideChartColumn, LucideClipboardCheck, LucideImages, LucideScanSearch } from '@lucide/angular';
import { AuthService } from '../../core/auth/auth.service';
import { BadgeComponent } from '../../shared/components/badge/badge';
import { EmptyStateComponent } from '../../shared/components/empty-state/empty-state';
import { PageHeaderComponent } from '../../shared/components/page-header/page-header';

/**
 * Tableau de bord. Les statistiques viendront de GET /api/v1/segmentations/stats
 * (segmentation-service) : aucune donnée fictive n'est affichée en attendant.
 */
@Component({
  selector: 'app-dashboard',
  imports: [RouterLink, PageHeaderComponent, BadgeComponent, EmptyStateComponent,
            LucideArrowRight, LucideChartColumn, LucideClipboardCheck, LucideImages, LucideScanSearch],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './dashboard.html',
  styleUrl: './dashboard.scss',
})
export class DashboardComponent {
  protected readonly auth = inject(AuthService);
  protected readonly prenom = computed(() => (this.auth.utilisateur()?.nomAffiche ?? '').split(' ')[0] ?? '');

  protected readonly raccourcis = [
    { titre: 'Téléverser un examen', texte: "Ajouter une échographie ou une coloscopie.", lien: '/examens/nouveau', icone: 'examens' },
    { titre: 'Lancer une segmentation', texte: "Choisir un modèle et obtenir le masque de la lésion.", lien: '/segmentation', icone: 'segmentation' },
    { titre: 'Revoir les masques', texte: 'Valider, corriger ou rejeter les propositions de l\'IA.', lien: '/revue', icone: 'revue' },
  ] as const;
}
