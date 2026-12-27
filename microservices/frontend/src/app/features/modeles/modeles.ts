import { HttpClient } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, computed, inject, OnInit, signal } from '@angular/core';
import { LucideCpu } from '@lucide/angular';
import { API_BASE_URL } from '../../core/config/api.config';
import { ApiError, isApiError } from '../../core/models/api-error';
import { AlertComponent } from '../../shared/components/alert/alert';
import { BadgeComponent } from '../../shared/components/badge/badge';
import { PageHeaderComponent } from '../../shared/components/page-header/page-header';
import { MODELES } from '../segmentation/segmentation.models';

/** Réponse de GET /api/v1/models (ai-inference) : uniquement les modèles réellement chargés en mémoire. */
interface ReponseModeles { modeles: { modele: string; dataset: string }[]; }

const JEUX = [
  { cle: 'busi', libelle: 'BUSI', description: 'Échographie mammaire' },
  { cle: 'kvasir', libelle: 'Kvasir-SEG', description: 'Coloscopie' },
];

/**
 * Modèles servis par ai-inference (rôle ADMIN).
 * 3 architectures × 2 jeux de données = 6 modèles attendus ; un modèle absent de la réponse n'a pas pu être chargé.
 */
@Component({
  selector: 'app-modeles',
  imports: [PageHeaderComponent, AlertComponent, BadgeComponent, LucideCpu],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="page">
      <app-page-header titre="Modèles" description="Modèles de segmentation servis par ai-inference : 3 architectures entraînées sur chacun des 2 jeux de données." />

      @if (erreur(); as e) {
        <app-alert type="erreur" [titre]="e.status === 503 || e.status === 0 ? 'ai-inference injoignable' : e.title">
          {{ e.status === 503 ? "Le service d'inférence n'est pas démarré ou pas encore enregistré dans Consul." : e.detail }}
        </app-alert>
      } @else if (charges(); as c) {
        <p class="resume text-muted">{{ c.size }} modèle(s) chargé(s) sur {{ jeux.length * architectures.length }} attendus.</p>
        <div class="grid grid--3">
          @for (j of jeux; track j.cle) {
            <section class="card">
              <div class="card__header">
                <h2 class="card__title">{{ j.libelle }}</h2>
                <span class="text-muted petit">{{ j.description }}</span>
              </div>
              <ul class="liste">
                @for (a of architectures; track a.valeur) {
                  <li class="liste__ligne">
                    <span class="liste__nom"><svg lucideCpu aria-hidden="true"></svg>{{ a.libelle }}</span>
                    @if (c.has(a.valeur + '/' + j.cle)) { <app-badge ton="succes">Chargé</app-badge> }
                    @else { <app-badge ton="danger">Non chargé</app-badge> }
                  </li>
                }
              </ul>
            </section>
          }
        </div>
      } @else {
        <div class="skeleton" style="height: 180px"></div>
      }
    </div>
  `,
  styles: `
    .resume { font-size: var(--text-sm); }
    .petit { font-size: var(--text-xs); }
    .liste { margin: 0; padding: 0; list-style: none; }
    .liste__ligne { display: flex; align-items: center; justify-content: space-between; padding: var(--space-3) var(--space-5);
                    border-bottom: 1px solid var(--color-border); font-size: var(--text-sm); }
    .liste__ligne:last-child { border-bottom: 0; }
    .liste__nom { display: flex; align-items: center; gap: var(--space-2); font-weight: var(--weight-medium);
                  svg { width: 16px; height: 16px; color: var(--color-text-muted); } }
  `,
})
export class ModelesComponent implements OnInit {
  private readonly http = inject(HttpClient);
  private readonly url = `${inject(API_BASE_URL)}/models`;

  protected readonly jeux = JEUX;
  protected readonly architectures = MODELES;
  protected readonly reponse = signal<ReponseModeles | null>(null);
  protected readonly erreur = signal<ApiError | null>(null);
  protected readonly charges = computed(() => {
    const r = this.reponse();
    return r ? new Set(r.modeles.map((m) => `${m.modele}/${m.dataset}`)) : null;
  });

  ngOnInit(): void {
    this.http.get<ReponseModeles>(this.url).subscribe({
      next: (r) => this.reponse.set(r),
      error: (e: unknown) => { if (isApiError(e)) this.erreur.set(e); },
    });
  }
}
