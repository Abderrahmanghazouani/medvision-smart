import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { LucideEye, LucideEyeOff, LucideLogIn } from '@lucide/angular';
import { AuthService } from '../../../core/auth/auth.service';
import { ApiError, isApiError } from '../../../core/models/api-error';
import { AlertComponent } from '../../../shared/components/alert/alert';
import { SpinnerComponent } from '../../../shared/components/spinner/spinner';

/** Page de connexion (UC-04 « S'authentifier »). */
@Component({
  selector: 'app-login',
  imports: [ReactiveFormsModule, AlertComponent, SpinnerComponent, LucideEye, LucideEyeOff, LucideLogIn],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './login.html',
  styleUrl: './login.scss',
})
export class LoginComponent {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);

  protected readonly formulaire = inject(NonNullableFormBuilder).group({
    email: ['', [Validators.required, Validators.email]],
    motDePasse: ['', [Validators.required]],
  });

  protected readonly envoiEnCours = signal(false);
  protected readonly erreur = signal<ApiError | null>(null);
  protected readonly motDePasseVisible = signal(false);

  protected seConnecter(): void {
    if (this.formulaire.invalid) {
      this.formulaire.markAllAsTouched();
      return;
    }
    this.envoiEnCours.set(true);
    this.erreur.set(null);
    this.auth.login(this.formulaire.getRawValue()).subscribe({
      next: () => {
        const retour = this.route.snapshot.queryParamMap.get('retour') ?? '/tableau-de-bord';
        void this.router.navigateByUrl(retour);
      },
      error: (e: unknown) => {
        this.envoiEnCours.set(false);
        if (isApiError(e)) this.erreur.set(e);
      },
    });
  }

  /** Message adapté au code de réponse (401 identifiants, 423 compte bloqué). */
  protected messageErreur(e: ApiError): string {
    if (e.status === 423) {
      const jusqua = e.extras['bloqueJusqua'];
      const heure = typeof jusqua === 'string'
        ? new Date(jusqua).toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' })
        : null;
      return heure
        ? `Trop de tentatives. Réessayez après ${heure}.`
        : 'Trop de tentatives. Réessayez dans quelques minutes.';
    }
    if (e.status === 401) return 'E-mail ou mot de passe incorrect.';
    return e.detail;
  }

  protected champInvalide(nom: 'email' | 'motDePasse'): boolean {
    const champ = this.formulaire.controls[nom];
    return champ.invalid && champ.touched;
  }
}
