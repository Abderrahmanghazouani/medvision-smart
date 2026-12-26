import { CdkMenu, CdkMenuItem, CdkMenuTrigger } from '@angular/cdk/menu';
import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRouteSnapshot, NavigationEnd, Router, RouterLink } from '@angular/router';
import { LucideChevronDown, LucideChevronRight, LucideLogOut, LucideMenu, LucideMoon, LucideSun, LucideUserRound } from '@lucide/angular';
import { filter, map, startWith } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { LayoutService } from '../../core/layout/layout.service';
import { ThemeService } from '../../core/layout/theme.service';

interface Miette { libelle: string; url: string; }

/** Barre du haut : menu mobile, fil d'Ariane, thème, menu du profil. */
@Component({
  selector: 'app-header',
  imports: [
    RouterLink, CdkMenu, CdkMenuItem, CdkMenuTrigger,
    LucideChevronDown, LucideChevronRight, LucideLogOut, LucideMenu, LucideMoon, LucideSun, LucideUserRound,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './header.html',
  styleUrl: './header.scss',
})
export class HeaderComponent {
  private readonly router = inject(Router);
  protected readonly auth = inject(AuthService);
  protected readonly layout = inject(LayoutService);
  protected readonly themeService = inject(ThemeService);

  /** Fil d'Ariane construit à partir de data.breadcrumb de chaque route active. */
  protected readonly miettes = toSignal(
    this.router.events.pipe(
      filter((e) => e instanceof NavigationEnd),
      startWith(null),
      map(() => this.construireMiettes(this.router.routerState.snapshot.root)),
    ),
    { initialValue: [] as Miette[] },
  );

  protected readonly initiales = computed(() => {
    const nom = this.auth.utilisateur()?.nomAffiche ?? '';
    return nom.split(/\s+/).filter(Boolean).slice(0, 2).map((m) => m[0]!.toUpperCase()).join('') || '?';
  });

  private construireMiettes(racine: ActivatedRouteSnapshot): Miette[] {
    const miettes: Miette[] = [];
    let route: ActivatedRouteSnapshot | null = racine;
    let url = '';
    while (route) {
      const segment = route.url.map((s) => s.path).join('/');
      if (segment) url += `/${segment}`;
      const libelle = route.data['breadcrumb'] as string | undefined;
      if (libelle && miettes.at(-1)?.libelle !== libelle) miettes.push({ libelle, url: url || '/' });
      route = route.firstChild;
    }
    return miettes;
  }
}
