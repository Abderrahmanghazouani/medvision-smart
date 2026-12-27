import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, DestroyRef, inject, input, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { LucideArrowLeft, LucideImageOff } from '@lucide/angular';
import { AuthService } from '../../core/auth/auth.service';
import { ApiError, isApiError } from '../../core/models/api-error';
import { NotificationService } from '../../core/notifications/notification.service';
import { AlertComponent } from '../../shared/components/alert/alert';
import { BadgeComponent } from '../../shared/components/badge/badge';
import { SpinnerComponent } from '../../shared/components/spinner/spinner';
import { Examen, libelleJeu } from '../examens/examens.models';
import { ExamensService } from '../examens/examens.service';
import { SegmentationService } from '../segmentation/segmentation.service';
import { Decision, DECISIONS, libelleDecision, libelleModele, Revue, STATUTS_REVUE, TypeDecision } from './revue.models';
import { RevueService } from './revue.service';

type Calque = 'ia' | 'valide' | 'aucun';

/** Poste de revue : image + masque, décision (valider / corriger / rejeter) et historique des versions. */
@Component({
  selector: 'app-revue-detail',
  imports: [DatePipe, FormsModule, RouterLink, AlertComponent, BadgeComponent, SpinnerComponent, LucideArrowLeft, LucideImageOff],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './revue-detail.html',
  styleUrl: './revue-detail.scss',
})
export class RevueDetailComponent implements OnInit {
  readonly id = input.required<string>();

  private readonly revues = inject(RevueService);
  private readonly examens = inject(ExamensService);
  private readonly segmentations = inject(SegmentationService);
  private readonly notifications = inject(NotificationService);
  private readonly auth = inject(AuthService);

  protected readonly revue = signal<Revue | null>(null);
  protected readonly examen = signal<Examen | null>(null);
  protected readonly historique = signal<Decision[]>([]);
  protected readonly erreur = signal<ApiError | null>(null);

  // Calques d'image (URL locales créées à partir de Blobs : les images sont protégées par le JWT)
  protected readonly imageUrl = signal<string | null>(null);
  protected readonly masqueIaUrl = signal<string | null>(null);
  protected readonly masqueValideUrl = signal<string | null>(null);
  protected readonly imageEnErreur = signal(false);
  protected readonly calque = signal<Calque>('ia');
  protected readonly masqueAffiche = computed(() => {
    switch (this.calque()) {
      case 'ia': return this.masqueIaUrl();
      case 'valide': return this.masqueValideUrl();
      default: return null;
    }
  });

  // Formulaire de décision
  protected type: TypeDecision | null = null;
  protected commentaire = '';
  protected readonly masqueCorrige = signal<File | null>(null);
  protected readonly envoi = signal(false);
  protected readonly erreurDecision = signal<ApiError | null>(null);
  protected readonly tentative = signal(false);

  protected readonly decisions = DECISIONS;
  protected readonly statuts = STATUTS_REVUE;
  protected readonly libelleModele = libelleModele;
  protected readonly libelleDecision = libelleDecision;
  protected readonly libelleJeu = libelleJeu;
  protected readonly monId = computed(() => this.auth.utilisateur()?.id);

  constructor() {
    inject(DestroyRef).onDestroy(() =>
      [this.imageUrl(), this.masqueIaUrl(), this.masqueValideUrl()].forEach((u) => u && URL.revokeObjectURL(u)));
  }

  ngOnInit(): void {
    this.chargerRevue(true);
  }

  private chargerRevue(premierChargement = false): void {
    this.revues.lire(this.id()).subscribe({
      next: (r) => {
        this.revue.set(r);
        if (premierChargement) this.chargerImages(r);
        if (r.statut === 'VALIDEE' || r.statut === 'CORRIGEE') this.chargerMasqueValide(r.revueId);
      },
      error: (e: unknown) => { if (isApiError(e)) this.erreur.set(e); },
    });
    this.revues.historique(this.id()).subscribe({ next: (h) => this.historique.set([...h].reverse()), error: () => undefined });
  }

  private chargerImages(r: Revue): void {
    this.examens.lire(r.examId).subscribe({ next: (e) => this.examen.set(e), error: () => undefined });
    this.examens.image(r.examId).subscribe({
      next: (b) => this.imageUrl.set(URL.createObjectURL(b)),
      error: () => this.imageEnErreur.set(true),
    });
    this.segmentations.masque(r.segmentationId).subscribe({
      next: (b) => this.masqueIaUrl.set(URL.createObjectURL(b)),
      error: () => undefined,
    });
  }

  private chargerMasqueValide(revueId: string): void {
    this.revues.masqueValide(revueId).subscribe({
      next: (b) => {
        const ancien = this.masqueValideUrl();
        if (ancien) URL.revokeObjectURL(ancien);
        this.masqueValideUrl.set(URL.createObjectURL(b));
      },
      error: () => undefined,
    });
  }

  protected choisirMasque(event: Event): void {
    const input = event.target as HTMLInputElement;
    const f = input.files?.[0] ?? null;
    if (f && f.type !== 'image/png') {
      this.erreurDecision.set({ status: 400, title: 'Format non pris en charge', detail: 'Le masque corrigé doit être un PNG.', fieldErrors: {}, extras: {} });
      input.value = '';
      return;
    }
    this.erreurDecision.set(null);
    this.masqueCorrige.set(f);
  }

  protected decider(r: Revue): void {
    this.tentative.set(true);
    if (!this.type || (this.type === 'CORRIGER' && !this.masqueCorrige()) || this.commentaire.length > 1000) return;

    this.envoi.set(true);
    this.erreurDecision.set(null);
    this.revues.decider(r.revueId, this.type, r.verrou, this.commentaire.trim() || null,
                        this.type === 'CORRIGER' ? this.masqueCorrige() : null).subscribe({
      next: (d) => {
        this.envoi.set(false);
        this.notifications.succes(`Décision enregistrée : ${libelleDecision(d.type)}`, `Version ${d.version}`);
        this.type = null;
        this.commentaire = '';
        this.masqueCorrige.set(null);
        this.tentative.set(false);
        this.chargerRevue();
        if (d.type !== 'REJETER') this.calque.set('valide');
      },
      error: (e: unknown) => {
        this.envoi.set(false);
        if (!isApiError(e)) return;
        if (e.status === 403) {
          this.erreurDecision.set({ ...e, title: 'Réservé aux radiologues', detail: 'Seul un compte avec le rôle Radiologue peut décider d’une revue.' });
        } else if (e.status === 409) {
          this.erreurDecision.set({ ...e, title: 'Revue modifiée entre-temps', detail: 'Quelqu’un a décidé pendant que vous examiniez ce masque. Rechargez pour voir sa décision.' });
        } else if (e.status < 500) {
          this.erreurDecision.set(e);
        }
      },
    });
  }

  protected recharger(): void {
    this.erreurDecision.set(null);
    this.chargerRevue();
  }

  protected auteur(id: string): string {
    return id === this.monId() ? 'vous' : `utilisateur ${id.slice(0, 8)}`;
  }
}
