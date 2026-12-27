import { Dialog } from '@angular/cdk/dialog';
import { DatePipe, DecimalPipe, KeyValuePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, inject, input, OnInit, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { LucideArrowLeft, LucideEye, LucideEyeOff, LucideImageOff, LucideScanSearch, LucideTrash } from '@lucide/angular';
import { ApiError, isApiError } from '../../core/models/api-error';
import { NotificationService } from '../../core/notifications/notification.service';
import { AlertComponent } from '../../shared/components/alert/alert';
import { BadgeComponent } from '../../shared/components/badge/badge';
import { ConfirmDialogComponent, DonneesConfirmation } from '../../shared/components/confirm-dialog/confirm-dialog';
import { SpinnerComponent } from '../../shared/components/spinner/spinner';
import { LancementDialogComponent } from '../segmentation/lancement-dialog';
import { libelleModele, Segmentation, STATUTS_SEGMENTATION } from '../segmentation/segmentation.models';
import { SegmentationService } from '../segmentation/segmentation.service';
import { Examen, libelleJeu, LIBELLES_MODALITE, statut } from './examens.models';
import { ExamensService } from './examens.service';

/** Détail d'un examen : image, informations, métadonnées, suppression. */
@Component({
  selector: 'app-examen-detail',
  imports: [DatePipe, DecimalPipe, KeyValuePipe, RouterLink, AlertComponent, BadgeComponent, SpinnerComponent,
            LucideArrowLeft, LucideEye, LucideEyeOff, LucideImageOff, LucideScanSearch, LucideTrash],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './examen-detail.html',
  styleUrl: './examen-detail.scss',
})
export class ExamenDetailComponent implements OnInit {
  /** Paramètre de route :id (withComponentInputBinding). */
  readonly id = input.required<string>();

  private readonly examens = inject(ExamensService);
  private readonly segmentationService = inject(SegmentationService);
  private readonly dialog = inject(Dialog);
  private readonly router = inject(Router);
  private readonly notifications = inject(NotificationService);

  protected readonly examen = signal<Examen | null>(null);
  protected readonly erreur = signal<ApiError | null>(null);
  protected readonly imageUrl = signal<string | null>(null);
  protected readonly imageEnErreur = signal(false);
  protected readonly suppression = signal(false);

  /** Segmentations de l'examen (GET /segmentations?examId=) et masque affiché en surimpression. */
  protected readonly segmentations = signal<Segmentation[]>([]);
  protected readonly masqueAffiche = signal<string | null>(null);   // id de la segmentation affichée
  protected readonly masqueUrl = signal<string | null>(null);
  protected readonly statutsSegmentation = STATUTS_SEGMENTATION;
  protected readonly libelleModele = libelleModele;

  protected readonly statut = statut;
  protected readonly libelleJeu = libelleJeu;
  protected readonly libellesModalite = LIBELLES_MODALITE;

  constructor() {
    inject(DestroyRef).onDestroy(() => {
      const url = this.imageUrl();
      if (url) URL.revokeObjectURL(url);
      this.libererMasque();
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
    this.chargerSegmentations();
  }

  private chargerSegmentations(afficher?: string): void {
    this.segmentationService.parExamen(this.id()).subscribe({
      next: (liste) => {
        this.segmentations.set(liste);
        const cible = afficher ?? liste.find((s) => s.statut === 'TERMINEE')?.segmentationId;
        if (cible) this.afficherMasque(cible);
      },
      error: () => this.segmentations.set([]),   // service absent : la section reste vide, sans bloquer la page
    });
  }

  protected lancerSegmentation(e: Examen): void {
    this.dialog.open<Segmentation>(LancementDialogComponent, {
      data: { examId: e.examId, reference: e.reference }, ariaLabelledBy: 'titre-lancement',
      backdropClass: ['cdk-overlay-dark-backdrop', 'voile-dialog'], disableClose: true,
    }).closed.subscribe((s) => {
      if (!s) return;
      this.notifications.succes('Segmentation terminée', s.latenceMs ? `Inférence en ${Math.round(s.latenceMs)} ms` : undefined);
      this.chargerSegmentations(s.segmentationId);
      // Le statut de l'examen passe à SEGMENTE via l'événement RabbitMQ (asynchrone) : on le relit un peu après.
      setTimeout(() => this.examens.lire(e.examId).subscribe((maj) => this.examen.set(maj)), 1500);
    });
  }

  protected basculerMasque(id: string): void {
    if (this.masqueAffiche() === id) {
      this.libererMasque();
    } else {
      this.afficherMasque(id);
    }
  }

  private afficherMasque(id: string): void {
    this.segmentationService.masque(id).subscribe({
      next: (blob) => {
        this.libererMasque();
        this.masqueAffiche.set(id);
        this.masqueUrl.set(URL.createObjectURL(blob));
      },
      error: () => this.notifications.erreur('Masque indisponible', 'Le masque de cette segmentation ne peut pas être chargé.'),
    });
  }

  private libererMasque(): void {
    const url = this.masqueUrl();
    if (url) URL.revokeObjectURL(url);
    this.masqueUrl.set(null);
    this.masqueAffiche.set(null);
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
