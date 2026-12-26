import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, OnInit, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { LucideChevronLeft, LucideChevronRight, LucideClipboardCheck, LucideRotateCcwClock } from '@lucide/angular';
import { catchError, forkJoin, map, of } from 'rxjs';
import { ApiError, isApiError } from '../../core/models/api-error';
import { AlertComponent } from '../../shared/components/alert/alert';
import { BadgeComponent } from '../../shared/components/badge/badge';
import { EmptyStateComponent } from '../../shared/components/empty-state/empty-state';
import { PageHeaderComponent } from '../../shared/components/page-header/page-header';
import { ExamensService } from '../examens/examens.service';
import { libelleDecision, libelleModele, PageRevues, StatutRevue, STATUTS_REVUE } from './revue.models';
import { RevueService } from './revue.service';

const TAILLE_PAGE = 10;

/**
 * Deux usages, choisis par la route (data.mode) :
 * - « revue »      : les masques à revoir (EN_ATTENTE) ;
 * - « historique » : toutes les revues, filtrables par statut, avec la dernière décision.
 */
@Component({
  selector: 'app-revues',
  imports: [DatePipe, RouterLink, PageHeaderComponent, AlertComponent, BadgeComponent, EmptyStateComponent,
            LucideChevronLeft, LucideChevronRight, LucideClipboardCheck, LucideRotateCcwClock],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './revues.html',
  styleUrl: './revues.scss',
})
export class RevuesComponent implements OnInit {
  private readonly revues = inject(RevueService);
  private readonly examens = inject(ExamensService);
  protected readonly mode = inject(ActivatedRoute).snapshot.data['mode'] as 'revue' | 'historique';

  protected readonly resultat = signal<PageRevues | null>(null);
  protected readonly references = signal<Record<string, string>>({});   // examId -> référence de l'examen
  protected readonly chargement = signal(true);
  protected readonly erreur = signal<ApiError | null>(null);
  protected readonly page = signal(0);
  protected readonly filtre = signal<StatutRevue | null>(this.mode === 'revue' ? 'EN_ATTENTE' : null);

  protected readonly statuts = STATUTS_REVUE;
  protected readonly options: StatutRevue[] = ['VALIDEE', 'CORRIGEE', 'REJETEE', 'EN_ATTENTE'];
  protected readonly libelleModele = libelleModele;
  protected readonly libelleDecision = libelleDecision;
  protected readonly squelette = Array.from({ length: 4 }, (_, i) => i);
  protected readonly totalPages = computed(() => {
    const r = this.resultat();
    return r ? Math.max(1, Math.ceil(r.totalElements / r.size)) : 1;
  });

  ngOnInit(): void {
    this.charger(0);
  }

  protected charger(page = this.page()): void {
    this.chargement.set(true);
    this.erreur.set(null);
    this.revues.lister(this.filtre(), page, TAILLE_PAGE).subscribe({
      next: (r) => {
        this.resultat.set(r);
        this.page.set(r.page);
        this.chargement.set(false);
        this.chargerReferences(r.content.map((x) => x.examId));
      },
      error: (e: unknown) => {
        this.chargement.set(false);
        if (isApiError(e)) this.erreur.set(e);
      },
    });
  }

  protected filtrer(valeur: string): void {
    this.filtre.set((valeur || null) as StatutRevue | null);
    this.charger(0);
  }

  /** La revue ne contient que l'examId : on va chercher la référence lisible auprès d'exam-image-service. */
  private chargerReferences(ids: string[]): void {
    const manquants = [...new Set(ids)].filter((id) => !this.references()[id]);
    if (manquants.length === 0) return;
    forkJoin(manquants.map((id) => this.examens.lire(id).pipe(
      map((e) => [id, e.reference] as const),
      catchError(() => of([id, 'Examen introuvable'] as const)),
    ))).subscribe((paires) => this.references.update((r) => ({ ...r, ...Object.fromEntries(paires) })));
  }
}
