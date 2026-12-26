import { DialogRef } from '@angular/cdk/dialog';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { AbstractControl, NonNullableFormBuilder, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import { Role, Utilisateur } from '../../core/auth/auth.models';
import { ApiError, isApiError } from '../../core/models/api-error';
import { AlertComponent } from '../../shared/components/alert/alert';
import { SpinnerComponent } from '../../shared/components/spinner/spinner';
import { ROLES } from './comptes.models';
import { ComptesService } from './comptes.service';

const auMoinsUnRole = (groupe: AbstractControl): ValidationErrors | null =>
  Object.values((groupe.value ?? {}) as Record<string, boolean>).some(Boolean) ? null : { aucunRole: true };

/** Création d'un compte (POST /api/v1/users). Se ferme avec le compte créé. */
@Component({
  selector: 'app-creation-compte-dialog',
  imports: [ReactiveFormsModule, AlertComponent, SpinnerComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './creation-compte-dialog.html',
})
export class CreationCompteDialogComponent {
  private readonly comptes = inject(ComptesService);
  protected readonly ref = inject<DialogRef<Utilisateur>>(DialogRef);
  protected readonly roles = ROLES;

  protected readonly formulaire = inject(NonNullableFormBuilder).group({
    nomAffiche: ['', [Validators.required, Validators.maxLength(100)]],
    email: ['', [Validators.required, Validators.email]],
    motDePasse: ['', [Validators.required, Validators.minLength(8), Validators.maxLength(72)]],
    roles: inject(NonNullableFormBuilder).group({ RADIOLOGUE: true, ADMIN: false }, { validators: auMoinsUnRole }),
  });

  protected readonly envoiEnCours = signal(false);
  protected readonly erreur = signal<ApiError | null>(null);

  protected creer(): void {
    if (this.formulaire.invalid) {
      this.formulaire.markAllAsTouched();
      return;
    }
    const valeur = this.formulaire.getRawValue();
    const roles = (Object.keys(valeur.roles) as Role[]).filter((r) => valeur.roles[r]);
    this.envoiEnCours.set(true);
    this.erreur.set(null);
    this.comptes.creer({ nomAffiche: valeur.nomAffiche.trim(), email: valeur.email.trim(), motDePasse: valeur.motDePasse, roles })
      .subscribe({
        next: (cree) => this.ref.close(cree),
        error: (e: unknown) => {
          this.envoiEnCours.set(false);
          if (!isApiError(e)) return;
          if (e.status === 409) {
            this.formulaire.controls.email.setErrors({ dejaUtilise: true });
          } else {
            this.erreur.set(e);
          }
        },
      });
  }

  protected invalide(nom: 'nomAffiche' | 'email' | 'motDePasse'): boolean {
    const champ = this.formulaire.controls[nom];
    return champ.invalid && champ.touched;
  }

  protected erreurServeur(champ: string): string | undefined {
    return this.erreur()?.fieldErrors[champ];
  }
}
