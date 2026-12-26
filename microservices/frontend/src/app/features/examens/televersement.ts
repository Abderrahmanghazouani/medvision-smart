import { ChangeDetectionStrategy, Component, computed, DestroyRef, inject, signal } from '@angular/core';
import { FormArray, NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { LucideImagePlus, LucidePlus, LucideUpload, LucideX } from '@lucide/angular';
import { ApiError, isApiError } from '../../core/models/api-error';
import { NotificationService } from '../../core/notifications/notification.service';
import { AlertComponent } from '../../shared/components/alert/alert';
import { PageHeaderComponent } from '../../shared/components/page-header/page-header';
import { SpinnerComponent } from '../../shared/components/spinner/spinner';
import { JEUX_DONNEES, JeuDonnees, LIBELLES_MODALITE, TAILLE_MAX_OCTETS, TYPES_ACCEPTES } from './examens.models';
import { ExamensService } from './examens.service';

/** Téléversement d'un examen (UC-01) : image PNG/JPEG ≤ 10 Mo + métadonnées non identifiantes. */
@Component({
  selector: 'app-televersement',
  imports: [ReactiveFormsModule, RouterLink, PageHeaderComponent, AlertComponent, SpinnerComponent,
            LucideImagePlus, LucidePlus, LucideUpload, LucideX],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './televersement.html',
  styleUrl: './televersement.scss',
})
export class TeleversementComponent {
  private readonly examens = inject(ExamensService);
  private readonly router = inject(Router);
  private readonly notifications = inject(NotificationService);
  private readonly fb = inject(NonNullableFormBuilder);

  protected readonly jeux = JEUX_DONNEES;
  protected readonly libellesModalite = LIBELLES_MODALITE;
  protected readonly aujourdhui = new Date().toISOString().slice(0, 10);

  protected readonly fichier = signal<File | null>(null);
  protected readonly apercu = signal<string | null>(null);
  protected readonly erreurFichier = signal<string | null>(null);
  protected readonly survol = signal(false);
  protected readonly envoiEnCours = signal(false);
  protected readonly erreur = signal<ApiError | null>(null);
  protected readonly champRefuse = signal<string | null>(null);

  protected readonly formulaire = this.fb.group({
    jeuDonnees: this.fb.control<JeuDonnees | null>(null, Validators.required),
    dateExamen: [''],
    commentaire: ['', Validators.maxLength(500)],
    metadonnees: this.fb.array<ReturnType<TeleversementComponent['ligne']>>([]),
  });

  protected readonly jeuChoisi = signal<JeuDonnees | null>(null);
  protected readonly modalite = computed(() => this.jeux.find((j) => j.valeur === this.jeuChoisi())?.modalite ?? null);

  constructor() {
    this.formulaire.controls.jeuDonnees.valueChanges.subscribe((v) => this.jeuChoisi.set(v));
    inject(DestroyRef).onDestroy(() => this.libererApercu());
  }

  protected get lignes(): FormArray {
    return this.formulaire.controls.metadonnees;
  }

  private ligne(cle = '', valeur = '') {
    return this.fb.group({ cle: [cle, [Validators.required, Validators.maxLength(50)]], valeur: [valeur, [Validators.required, Validators.maxLength(200)]] });
  }

  protected ajouterLigne(): void {
    this.formulaire.controls.metadonnees.push(this.ligne());
  }

  protected retirerLigne(i: number): void {
    this.formulaire.controls.metadonnees.removeAt(i);
    this.champRefuse.set(null);
  }

  // ---------- Fichier : sélection, glisser-déposer, contrôles ----------
  protected choisir(event: Event): void {
    const input = event.target as HTMLInputElement;
    this.prendre(input.files?.[0] ?? null);
    input.value = '';   // permet de re-choisir le même fichier
  }

  protected deposer(event: DragEvent): void {
    event.preventDefault();
    this.survol.set(false);
    this.prendre(event.dataTransfer?.files?.[0] ?? null);
  }

  protected survoler(event: DragEvent, actif: boolean): void {
    event.preventDefault();
    this.survol.set(actif);
  }

  protected retirerFichier(): void {
    this.fichier.set(null);
    this.libererApercu();
  }

  private prendre(f: File | null): void {
    if (!f) return;
    this.erreur.set(null);
    if (!TYPES_ACCEPTES.includes(f.type)) {
      this.erreurFichier.set('Format non pris en charge : choisissez une image PNG ou JPEG.');
      return;
    }
    if (f.size > TAILLE_MAX_OCTETS) {
      this.erreurFichier.set(`Fichier trop volumineux (${this.taille(f.size)}) : 10 Mo maximum.`);
      return;
    }
    this.erreurFichier.set(null);
    this.libererApercu();
    this.fichier.set(f);
    this.apercu.set(URL.createObjectURL(f));
  }

  private libererApercu(): void {
    const url = this.apercu();
    if (url) URL.revokeObjectURL(url);
    this.apercu.set(null);
  }

  protected taille(octets: number): string {
    return octets < 1024 * 1024 ? `${Math.round(octets / 1024)} Ko` : `${(octets / 1024 / 1024).toFixed(1)} Mo`;
  }

  // ---------- Envoi ----------
  protected televerser(): void {
    const f = this.fichier();
    if (!f) this.erreurFichier.set('Choisissez une image.');
    if (this.formulaire.invalid || !f) {
      this.formulaire.markAllAsTouched();
      return;
    }
    const v = this.formulaire.getRawValue();
    const metadonnees = Object.fromEntries(v.metadonnees.map((l) => [l.cle.trim(), l.valeur.trim()]));

    this.envoiEnCours.set(true);
    this.erreur.set(null);
    this.champRefuse.set(null);
    this.examens.televerser(f, {
      jeuDonnees: v.jeuDonnees!,
      modalite: this.modalite()!,
      dateExamen: v.dateExamen || null,
      commentaire: v.commentaire.trim() || null,
      metadonnees,
    }).subscribe({
      next: (examen) => {
        this.notifications.succes('Examen téléversé', `Référence ${examen.reference}`);
        void this.router.navigate(['/examens', examen.examId]);
      },
      error: (e: unknown) => {
        this.envoiEnCours.set(false);
        if (!isApiError(e)) return;
        if (e.status === 413 || e.status === 415) {
          this.erreurFichier.set(e.detail);
        } else if (e.status === 422) {
          const champ = e.extras['champ'];
          this.champRefuse.set(typeof champ === 'string' ? champ : null);
          this.erreur.set(e);
        } else if (e.status < 500) {
          this.erreur.set(e);
        }
      },
    });
  }

  protected invalide(chemin: string): boolean {
    const c = this.formulaire.get(chemin);
    return !!c && c.invalid && c.touched;
  }

  protected estRefusee(i: number): boolean {
    const cle = (this.lignes.at(i).value as { cle: string }).cle?.trim().toLowerCase();
    return !!cle && cle === this.champRefuse()?.toLowerCase();
  }
}
