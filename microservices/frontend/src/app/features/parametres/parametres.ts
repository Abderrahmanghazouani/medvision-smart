import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { AuthService } from '../../core/auth/auth.service';
import { Theme, ThemeService } from '../../core/layout/theme.service';
import { AlertComponent } from '../../shared/components/alert/alert';
import { BadgeComponent } from '../../shared/components/badge/badge';
import { PageHeaderComponent } from '../../shared/components/page-header/page-header';

/** Profil (GET /auth/me, lecture seule) et préférences locales. */
@Component({
  selector: 'app-parametres',
  imports: [DatePipe, PageHeaderComponent, BadgeComponent, AlertComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './parametres.html',
  styleUrl: './parametres.scss',
})
export class ParametresComponent {
  protected readonly auth = inject(AuthService);
  protected readonly themeService = inject(ThemeService);

  protected choisirTheme(theme: Theme): void {
    this.themeService.theme.set(theme);
  }
}
