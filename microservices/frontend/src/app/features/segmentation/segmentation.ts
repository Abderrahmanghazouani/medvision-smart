import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, OnInit, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { LucideScanSearch } from '@lucide/angular';
import { ApiError, isApiError } from '../../core/models/api-error';
import { AlertComponent } from '../../shared/components/alert/alert';
import { EmptyStateComponent } from '../../shared/components/empty-state/empty-state';
import { PageHeaderComponent } from '../../shared/components/page-header/page-header';
import { ExamenResume, libelleJeu, LIBELLES_MODALITE } from '../examens/examens.models';
import { ExamensService } from '../examens/examens.service';

/**
 * File d'attente : les examens encore « À segmenter » (statut CREE d'exam-image-service).
 * La segmentation elle-même se lance depuis le détail de l'examen, où l'on voit l'image et le masque.
 */
@Component({
  selector: 'app-segmentation',
  imports: [DatePipe, RouterLink, PageHeaderComponent, AlertComponent, EmptyStateComponent, LucideScanSearch],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="page">
      <app-page-header titre="Segmentation" description="Examens en attente de segmentation. Ouvrez-en un pour choisir le modèle et voir le masque." />

      @if (erreur(); as e) { <app-alert type="erreur" [titre]="e.title">{{ e.detail }}</app-alert> }

      <section class="card">
        @if (chargement()) {
          <div class="card__body"><div class="skeleton" style="height: 120px"></div></div>
        } @else if (examens().length === 0) {
          <app-empty-state titre="Aucun examen en attente" message="Tous les examens téléversés ont déjà été segmentés.">
            <svg icon lucideScanSearch aria-hidden="true"></svg>
            <a class="btn btn--secondary" routerLink="/examens/nouveau">Téléverser un examen</a>
          </app-empty-state>
        } @else {
          <ul class="file" role="list">
            @for (e of examens(); track e.examId) {
              <li class="file__ligne">
                <div class="file__infos">
                  <span class="file__reference">{{ e.reference }}</span>
                  <span class="text-muted">{{ libelleJeu(e.jeuDonnees) }} · {{ libellesModalite[e.modalite] }} · {{ e.dateCreation | date: 'short' }}</span>
                </div>
                <a class="btn btn--primary btn--sm" [routerLink]="['/examens', e.examId]">
                  <svg lucideScanSearch aria-hidden="true"></svg> Segmenter
                </a>
              </li>
            }
          </ul>
        }
      </section>
    </div>
  `,
  styles: `
    .file { margin: 0; padding: 0; list-style: none; }
    .file__ligne { display: flex; align-items: center; justify-content: space-between; gap: var(--space-4);
                   padding: var(--space-4) var(--space-5); border-bottom: 1px solid var(--color-border); }
    .file__ligne:last-child { border-bottom: 0; }
    .file__infos { display: flex; flex-direction: column; gap: 2px; font-size: var(--text-sm); }
    .file__reference { font-family: var(--font-mono); font-weight: var(--weight-medium); font-size: var(--text-md); }
  `,
})
export class SegmentationComponent implements OnInit {
  private readonly examensService = inject(ExamensService);
  protected readonly examens = signal<ExamenResume[]>([]);
  protected readonly chargement = signal(true);
  protected readonly erreur = signal<ApiError | null>(null);
  protected readonly libelleJeu = libelleJeu;
  protected readonly libellesModalite = LIBELLES_MODALITE;

  ngOnInit(): void {
    this.examensService.lister({ statut: 'CREE' }, 0, 50).subscribe({
      next: (r) => { this.examens.set(r.content); this.chargement.set(false); },
      error: (e: unknown) => { this.chargement.set(false); if (isApiError(e)) this.erreur.set(e); },
    });
  }
}
