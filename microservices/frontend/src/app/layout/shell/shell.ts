import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { LayoutService } from '../../core/layout/layout.service';
import { HeaderComponent } from '../header/header';
import { SidebarComponent } from '../sidebar/sidebar';

/** Coque de l'application connectée : menu latéral + barre du haut + contenu. */
@Component({
  selector: 'app-shell',
  imports: [RouterOutlet, SidebarComponent, HeaderComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <a class="lien-evitement" href="#contenu">Aller au contenu</a>
    <div class="shell">
      <app-sidebar />
      @if (layout.tiroirOuvert()) {
        <div class="shell__voile" (click)="layout.fermerTiroir()" aria-hidden="true"></div>
      }
      <div class="shell__principal">
        <app-header />
        <main id="contenu" class="shell__contenu" tabindex="-1"><router-outlet /></main>
      </div>
    </div>
  `,
  styles: `
    .shell { display: flex; min-height: 100vh; }
    .shell__principal { flex: 1; min-width: 0; display: flex; flex-direction: column; }
    .shell__contenu { flex: 1; padding: var(--space-8) var(--space-6); }
    .shell__contenu:focus { box-shadow: none; }
    .shell__voile { position: fixed; inset: 0; z-index: 150; background: rgba(15, 18, 22, 0.45); }
    .lien-evitement { position: absolute; left: var(--space-2); top: var(--space-2); transform: translateY(-200%); z-index: 300; padding: var(--space-2) var(--space-3);
                      background: var(--color-surface); border-radius: var(--radius-md); box-shadow: var(--shadow-md); }
    .lien-evitement:focus { transform: none; }
    @media (max-width: 640px) { .shell__contenu { padding: var(--space-6) var(--space-4); } }
  `,
})
export class ShellComponent {
  protected readonly layout = inject(LayoutService);
}
