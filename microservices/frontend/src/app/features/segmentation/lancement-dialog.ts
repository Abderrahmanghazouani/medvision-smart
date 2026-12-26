import { DIALOG_DATA, DialogRef } from '@angular/cdk/dialog';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { ApiError, isApiError } from '../../core/models/api-error';
import { AlertComponent } from '../../shared/components/alert/alert';
import { SpinnerComponent } from '../../shared/components/spinner/spinner';
import { Modele, MODELES, Segmentation } from './segmentation.models';
import { SegmentationService } from './segmentation.service';

export interface DonneesLancement { examId: string; reference: string; }

/** Choix du modèle puis lancement (POST /api/v1/segmentations). Se ferme avec la segmentation obtenue. */
@Component({
  selector: 'app-lancement-dialog',
  imports: [AlertComponent, SpinnerComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="dialog">
      <h2 id="titre-lancement" class="dialog__titre">Segmenter {{ data.reference }}</h2>
      <p class="text-muted">Choisissez le modèle. Le masque de la lésion sera superposé à l'image.</p>

      @if (erreur(); as e) { <app-alert type="erreur" [titre]="e.title">{{ e.detail }}</app-alert> }

      <fieldset class="choix-roles" [disabled]="enCours()">
        <legend class="sr-only">Modèle</legend>
        @for (m of modeles; track m.valeur) {
          <label class="choix-roles__option">
            <input type="radio" name="modele" [checked]="modele() === m.valeur" (change)="modele.set(m.valeur)" />
            <span><strong>{{ m.libelle }}</strong><br /><span class="text-muted">{{ m.description }}</span></span>
          </label>
        }
      </fieldset>

      @if (enCours()) {
        <p class="attente" role="status"><app-spinner libelle="Inférence en cours" /> Inférence en cours… (quelques secondes)</p>
      }

      <div class="dialog__actions">
        <button type="button" class="btn btn--secondary" (click)="ref.close()" [disabled]="enCours()">Annuler</button>
        <button type="button" class="btn btn--primary" (click)="lancer()" [disabled]="enCours()">Lancer</button>
      </div>
    </div>
  `,
  styles: `.attente { display: flex; align-items: center; gap: var(--space-2); color: var(--color-text-muted); font-size: var(--text-sm); }`,
})
export class LancementDialogComponent {
  private readonly segmentations = inject(SegmentationService);
  protected readonly ref = inject<DialogRef<Segmentation>>(DialogRef);
  protected readonly data = inject<DonneesLancement>(DIALOG_DATA);
  protected readonly modeles = MODELES;
  protected readonly modele = signal<Modele>('segformer');
  protected readonly enCours = signal(false);
  protected readonly erreur = signal<ApiError | null>(null);

  protected lancer(): void {
    this.enCours.set(true);
    this.erreur.set(null);
    this.segmentations.lancer(this.data.examId, this.modele()).subscribe({
      next: (s) => this.ref.close(s),
      error: (e: unknown) => {
        this.enCours.set(false);
        if (!isApiError(e)) return;
        this.erreur.set(e.status === 503
          ? { ...e, title: 'Segmentation indisponible', detail: "Le service d'inférence ou de stockage ne répond pas. Réessayez dans un instant." }
          : e);
      },
    });
  }
}
