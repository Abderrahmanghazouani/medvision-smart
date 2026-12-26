import { Dialog } from '@angular/cdk/dialog';
import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, OnInit, signal } from '@angular/core';
import { LucideChevronLeft, LucideChevronRight, LucideUserPlus, LucideUsers } from '@lucide/angular';
import { Utilisateur } from '../../core/auth/auth.models';
import { AuthService } from '../../core/auth/auth.service';
import { ApiError, isApiError } from '../../core/models/api-error';
import { Page } from '../../core/models/page';
import { NotificationService } from '../../core/notifications/notification.service';
import { AlertComponent } from '../../shared/components/alert/alert';
import { BadgeComponent } from '../../shared/components/badge/badge';
import { ConfirmDialogComponent, DonneesConfirmation } from '../../shared/components/confirm-dialog/confirm-dialog';
import { EmptyStateComponent } from '../../shared/components/empty-state/empty-state';
import { PageHeaderComponent } from '../../shared/components/page-header/page-header';
import { libelleRole } from './comptes.models';
import { ComptesService } from './comptes.service';
import { CreationCompteDialogComponent } from './creation-compte-dialog';
import { RolesDialogComponent } from './roles-dialog';

const TAILLE_PAGE = 10;
const OPTIONS_DIALOG = { backdropClass: ['cdk-overlay-dark-backdrop', 'voile-dialog'], autoFocus: 'first-tabbable' };

/** Gestion des comptes (UC « Gérer les comptes », rôle ADMIN). */
@Component({
  selector: 'app-comptes',
  imports: [DatePipe, PageHeaderComponent, BadgeComponent, AlertComponent, EmptyStateComponent,
            LucideChevronLeft, LucideChevronRight, LucideUserPlus, LucideUsers],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './comptes.html',
  styleUrl: './comptes.scss',
})
export class ComptesComponent implements OnInit {
  private readonly comptes = inject(ComptesService);
  private readonly dialog = inject(Dialog);
  private readonly notifications = inject(NotificationService);
  private readonly auth = inject(AuthService);

  protected readonly resultat = signal<Page<Utilisateur> | null>(null);
  protected readonly chargement = signal(true);
  protected readonly erreur = signal<ApiError | null>(null);
  protected readonly enCours = signal<string | null>(null);   // id du compte en cours de modification
  protected readonly page = signal(0);
  protected readonly libelleRole = libelleRole;
  protected readonly squelette = Array.from({ length: 5 }, (_, i) => i);

  protected readonly monId = computed(() => this.auth.utilisateur()?.id);
  protected readonly plage = computed(() => {
    const r = this.resultat();
    if (!r || r.page.totalElements === 0) return '';
    const debut = r.page.number * r.page.size + 1;
    return `${debut}–${debut + r.content.length - 1} sur ${r.page.totalElements}`;
  });

  ngOnInit(): void {
    this.charger();
  }

  protected charger(page = this.page()): void {
    this.chargement.set(true);
    this.erreur.set(null);
    this.comptes.lister(page, TAILLE_PAGE).subscribe({
      next: (r) => {
        this.resultat.set(r);
        this.page.set(r.page.number);
        this.chargement.set(false);
      },
      error: (e: unknown) => {
        this.chargement.set(false);
        if (isApiError(e)) this.erreur.set(e);
      },
    });
  }

  protected nouveauCompte(): void {
    this.dialog.open<Utilisateur>(CreationCompteDialogComponent, { ...OPTIONS_DIALOG, ariaLabelledBy: 'titre-creation' }).closed.subscribe((cree) => {
      if (!cree) return;
      this.notifications.succes('Compte créé', `${cree.nomAffiche} peut maintenant se connecter.`);
      this.charger(0);
    });
  }

  protected modifierRoles(u: Utilisateur): void {
    this.dialog.open<Utilisateur>(RolesDialogComponent, { ...OPTIONS_DIALOG, data: u, ariaLabelledBy: 'titre-roles' }).closed.subscribe((maj) => {
      if (!maj) return;
      this.remplacer(maj);
      this.notifications.succes('Rôles mis à jour', maj.nomAffiche);
    });
  }

  protected basculerStatut(u: Utilisateur): void {
    const data: DonneesConfirmation = u.actif
      ? { titre: 'Désactiver ce compte ?', danger: true, libelleConfirmer: 'Désactiver',
          message: `${u.nomAffiche} ne pourra plus se connecter et ses sessions en cours seront révoquées. Vous pourrez réactiver le compte plus tard.` }
      : { titre: 'Réactiver ce compte ?', libelleConfirmer: 'Réactiver',
          message: `${u.nomAffiche} pourra de nouveau se connecter.` };

    this.dialog.open<boolean>(ConfirmDialogComponent, {
      ...OPTIONS_DIALOG, data, role: 'alertdialog', ariaLabelledBy: 'titre-confirmation', ariaDescribedBy: 'message-confirmation',
    }).closed.subscribe((ok) => {
      if (!ok) return;
      this.enCours.set(u.id);
      this.comptes.changerStatut(u.id, !u.actif).subscribe({
        next: (maj) => {
          this.enCours.set(null);
          this.remplacer(maj);
          this.notifications.succes(maj.actif ? 'Compte réactivé' : 'Compte désactivé', maj.nomAffiche);
        },
        error: (e: unknown) => {
          this.enCours.set(null);
          if (isApiError(e) && e.status < 500) this.notifications.erreur(e.title, e.detail);
        },
      });
    });
  }

  private remplacer(maj: Utilisateur): void {
    this.resultat.update((r) => r && { ...r, content: r.content.map((u) => (u.id === maj.id ? maj : u)) });
  }
}
