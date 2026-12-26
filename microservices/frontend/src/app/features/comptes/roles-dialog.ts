import { DIALOG_DATA, DialogRef } from '@angular/cdk/dialog';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { Role, Utilisateur } from '../../core/auth/auth.models';
import { ApiError, isApiError } from '../../core/models/api-error';
import { AlertComponent } from '../../shared/components/alert/alert';
import { ROLES } from './comptes.models';
import { ComptesService } from './comptes.service';

/** Modification des rôles d'un compte (PUT /api/v1/users/{id}/roles). */
@Component({
  selector: 'app-roles-dialog',
  imports: [AlertComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="dialog">
      <h2 id="titre-roles" class="dialog__titre">Rôles de {{ utilisateur.nomAffiche }}</h2>
      @if (erreur(); as e) { <app-alert type="erreur" [titre]="e.title">{{ e.detail }}</app-alert> }
      <fieldset class="choix-roles">
        <legend class="sr-only">Rôles</legend>
        @for (role of roles; track role.valeur) {
          <label class="choix-roles__option">
            <input type="checkbox" [checked]="selection().includes(role.valeur)" (change)="basculer(role.valeur)" />
            <span><strong>{{ role.libelle }}</strong><br /><span class="text-muted">{{ role.description }}</span></span>
          </label>
        }
      </fieldset>
      @if (selection().length === 0) { <p class="field__error">Choisissez au moins un rôle.</p> }
      <div class="dialog__actions">
        <button type="button" class="btn btn--secondary" (click)="ref.close()">Annuler</button>
        <button type="button" class="btn btn--primary" [disabled]="!valide() || envoiEnCours()" (click)="enregistrer()">Enregistrer</button>
      </div>
    </div>
  `,
})
export class RolesDialogComponent {
  private readonly comptes = inject(ComptesService);
  protected readonly ref = inject<DialogRef<Utilisateur>>(DialogRef);
  protected readonly utilisateur = inject<Utilisateur>(DIALOG_DATA);
  protected readonly roles = ROLES;

  protected readonly selection = signal<Role[]>([...this.utilisateur.roles]);
  protected readonly envoiEnCours = signal(false);
  protected readonly erreur = signal<ApiError | null>(null);
  protected readonly valide = computed(() => {
    const actuels = [...this.utilisateur.roles].sort((a, b) => a.localeCompare(b)).join();
    return this.selection().length > 0 && [...this.selection()].sort((a, b) => a.localeCompare(b)).join() !== actuels;
  });

  protected basculer(role: Role): void {
    this.selection.update((s) => (s.includes(role) ? s.filter((r) => r !== role) : [...s, role]));
  }

  protected enregistrer(): void {
    this.envoiEnCours.set(true);
    this.comptes.changerRoles(this.utilisateur.id, this.selection()).subscribe({
      next: (maj) => this.ref.close(maj),
      error: (e: unknown) => {
        this.envoiEnCours.set(false);
        if (isApiError(e)) this.erreur.set(e);
      },
    });
  }
}
