import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, OnInit, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { LucideChevronLeft, LucideChevronRight, LucideImagePlus, LucideImages } from '@lucide/angular';
import { ApiError, isApiError } from '../../core/models/api-error';
import { AlertComponent } from '../../shared/components/alert/alert';
import { BadgeComponent } from '../../shared/components/badge/badge';
import { EmptyStateComponent } from '../../shared/components/empty-state/empty-state';
import { PageHeaderComponent } from '../../shared/components/page-header/page-header';
import {
  FiltresExamens, JEUX_DONNEES, JeuDonnees, libelleJeu, LIBELLES_MODALITE, PageExamens, statut, STATUTS, StatutExamen,
} from './examens.models';
import { ExamensService } from './examens.service';

const TAILLE_PAGE = 10;

/** Liste des examens (UC-02 « Consulter les examens »), avec filtres et pagination. */
@Component({
  selector: 'app-examens',
  imports: [DatePipe, RouterLink, PageHeaderComponent, BadgeComponent, AlertComponent, EmptyStateComponent,
            LucideChevronLeft, LucideChevronRight, LucideImagePlus, LucideImages],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './examens.html',
  styleUrl: './examens.scss',
})
export class ExamensComponent implements OnInit {
  private readonly examens = inject(ExamensService);
  protected readonly router = inject(Router);

  protected readonly resultat = signal<PageExamens | null>(null);
  protected readonly chargement = signal(true);
  protected readonly erreur = signal<ApiError | null>(null);
  protected readonly page = signal(0);
  protected readonly filtres = signal<FiltresExamens>({});

  protected readonly jeux = JEUX_DONNEES;
  protected readonly statuts = STATUTS;
  protected readonly statut = statut;
  protected readonly libelleJeu = libelleJeu;
  protected readonly libellesModalite = LIBELLES_MODALITE;
  protected readonly squelette = Array.from({ length: 5 }, (_, i) => i);

  protected readonly totalPages = computed(() => {
    const r = this.resultat();
    return r ? Math.max(1, Math.ceil(r.totalElements / r.size)) : 1;
  });
  protected readonly filtreActif = computed(() => !!this.filtres().jeuDonnees || !!this.filtres().statut);

  ngOnInit(): void {
    this.charger(0);
  }

  protected charger(page = this.page()): void {
    this.chargement.set(true);
    this.erreur.set(null);
    this.examens.lister(this.filtres(), page, TAILLE_PAGE).subscribe({
      next: (r) => {
        this.resultat.set(r);
        this.page.set(r.page);
        this.chargement.set(false);
      },
      error: (e: unknown) => {
        this.chargement.set(false);
        if (isApiError(e)) this.erreur.set(e);
      },
    });
  }

  protected filtrerJeu(valeur: string): void {
    this.filtres.update((f) => ({ ...f, jeuDonnees: (valeur || null) as JeuDonnees | null }));
    this.charger(0);
  }

  protected filtrerStatut(valeur: string): void {
    this.filtres.update((f) => ({ ...f, statut: (valeur || null) as StatutExamen | null }));
    this.charger(0);
  }

  protected reinitialiser(): void {
    this.filtres.set({});
    this.charger(0);
  }
}
