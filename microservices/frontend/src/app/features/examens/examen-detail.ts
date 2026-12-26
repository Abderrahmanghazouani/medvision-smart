import { Dialog } from '@angular/cdk/dialog';
import { DatePipe, KeyValuePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, inject, input, OnInit, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { LucideArrowLeft, LucideImageOff, LucideScanSearch, LucideTrash } from '@lucide/angular';
import { ApiError, isApiError } from '../../core/models/api-error';
import { NotificationService } from '../../core/notifications/notification.service';
import { AlertComponent } from '../../shared/components/alert/alert';
import { BadgeComponent } from '../../shared/components/badge/badge';
import { ConfirmDialogComponent, DonneesConfirmation } from '../../shared/components/confirm-dialog/confirm-dialog';
import { SpinnerComponent } from '../../shared/components/spinner/spinner';
import { Examen, libelleJeu, LIBELLES_MODALITE, statut } from './examens.models';
import { ExamensService } from './examens.service';

/** Détail d'un examen : image, informations, métadonnées, suppression. */
@Component({
  selector: 'app-examen-detail',
  imports: [DatePipe, KeyValuePipe, RouterLink, AlertComponent, BadgeComponent, SpinnerComponent,
            LucideArrowLeft, LucideImageOff, LucideScanSearch, LucideTrash],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './examen-detail.html',
  styleUrl: './examen-detail.scss',
})
export class ExamenDetailComponent implements OnInit {
  /** Paramètre de route :id (withComponentInputBinding). */
  readonly id = input.required<string>();

  private readonly examens = inject(ExamensService);
  private readonly dialog = inject(Dialog);
  private readonly router = inject(Router);
  private readonly notifications = inject(NotificationService);

  protected readonly examen = signal<Examen | null>(null);
  protected readonly erreur = signal<ApiError | null>(null);
  protected readonly imageUrl = signal<string | null>(null);
  protected readonly imageEnErreur = signal(false);
  protected readonly suppression = signal(false);

  protected readonly statut = statut;
  protected readonly libelleJeu = libelleJeu;
  protected readonly libellesModalite = LIBELLES_MODALITE;

  constructor() {
    inject(DestroyRef).onDestroy(() => {
      const url = this.imageUrl();
      if (url) URL.revokeObjectURL(url);
    });
  }

  ngOnInit(): void {
    this.examens.lire(this.id()).subscribe({
      next: (e) => this.examen.set(e),
      error: (e: unknown) => { if (isApiError(e)) this.erreur.set(e); },
    });
    this.examens.image(this.id()).subscribe({
      next: (blob) => this.imageUrl.set(URL.createObjectURL(blob)),
      error: () => this.imageEnErreur.set(true),
    });
  }

  protected supprimer(e: Examen): void {
    const data: DonneesConfirmation = {
      titre: 'Supprimer cet examen ?', danger: true, libelleConfirmer: 'Supprimer',
      message: `L'examen ${e.reference} et son image seront supprimés définitivement. Cette action est irréversible.`,
    };
    this.dialog.open<boolean>(ConfirmDialogComponent, {
      data, role: 'alertdialog', ariaLabelledBy: 'titre-confirmation', ariaDescribedBy: 'message-confirmation',
      backdropClass: ['cdk-overlay-dark-backdrop', 'voile-dialog'],
    }).closed.subscribe((ok) => {
      if (!ok) return;
      this.suppression.set(true);
      this.examens.supprimer(e.examId).subscribe({
        next: () => {
          this.notifications.succes('Examen supprimé', e.reference);
          void this.router.navigate(['/examens']);
        },
        error: (err: unknown) => {
          this.suppression.set(false);
          if (isApiError(err) && err.status < 500) this.notifications.erreur(err.title, err.detail);
        },
      });
    });
  }
}
