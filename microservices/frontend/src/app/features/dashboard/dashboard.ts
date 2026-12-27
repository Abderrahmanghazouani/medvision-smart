import { DecimalPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { LucideArrowRight, LucideChartColumn, LucideClipboardCheck, LucideImages, LucideScanSearch } from '@lucide/angular';
import { AuthService } from '../../core/auth/auth.service';
import { BadgeComponent } from '../../shared/components/badge/badge';
import { EmptyStateComponent } from '../../shared/components/empty-state/empty-state';
import { PageHeaderComponent } from '../../shared/components/page-header/page-header';
import { SpinnerComponent } from '../../shared/components/spinner/spinner';
import { libelleModele, MODELES, StatsSegmentation } from '../segmentation/segmentation.models';
import { SegmentationService } from '../segmentation/segmentation.service';

/**
 * Tableau de bord : raccourcis + statistiques de GET /api/v1/segmentations/stats (segmentation-service).
 * Si le service ne répond pas, on l'indique sans afficher de données fictives.
 */
@Component({
  selector: 'app-dashboard',
  imports: [RouterLink, DecimalPipe, PageHeaderComponent, BadgeComponent, EmptyStateComponent, SpinnerComponent,
            LucideArrowRight, LucideChartColumn, LucideClipboardCheck, LucideImages, LucideScanSearch],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './dashboard.html',
  styleUrl: './dashboard.scss',
})
export class DashboardComponent {
  protected readonly auth = inject(AuthService);
  protected readonly prenom = computed(() => (this.auth.utilisateur()?.nomAffiche ?? '').split(' ')[0] ?? '');

  private readonly segmentations = inject(SegmentationService);

  protected readonly stats = signal<StatsSegmentation | null>(null);
  protected readonly etat = signal<'chargement' | 'ok' | 'erreur'>('chargement');

  /** Une ligne par modèle connu (ordre U-Net, U-Net++, SegFormer), puis les éventuels autres. */
  protected readonly latences = computed(() => {
    const parModele = this.stats()?.latenceMoyenneParModeleMs ?? {};
    const cles = Object.keys(parModele);
    const ordre = [...MODELES.map((m) => m.valeur).filter((v) => cles.some((c) => c.toLowerCase() === v)),
                   ...cles.map((c) => c.toLowerCase()).filter((c) => !MODELES.some((m) => m.valeur === c))];
    const max = Math.max(1, ...Object.values(parModele));
    return ordre.map((v) => {
      const cle = cles.find((c) => c.toLowerCase() === v) ?? v;
      const ms = parModele[cle];
      return { modele: libelleModele(v), ms, pourcent: Math.round((ms / max) * 100) };
    });
  });

  constructor() {
    this.charger();
  }

  protected charger(): void {
    this.etat.set('chargement');
    this.segmentations.stats().subscribe({
      next: (s) => { this.stats.set(s); this.etat.set('ok'); },
      error: () => this.etat.set('erreur'),
    });
  }

  protected readonly raccourcis = [
    { titre: 'Téléverser un examen', texte: "Ajouter une échographie ou une coloscopie.", lien: '/examens/nouveau', icone: 'examens' },
    { titre: 'Lancer une segmentation', texte: "Choisir un modèle et obtenir le masque de la lésion.", lien: '/segmentation', icone: 'segmentation' },
    { titre: 'Revoir les masques', texte: 'Valider, corriger ou rejeter les propositions de l\'IA.', lien: '/revue', icone: 'revue' },
  ] as const;
}
