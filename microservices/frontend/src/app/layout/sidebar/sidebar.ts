import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';
import {
  LucideClipboardCheck, LucideCpu, LucideImages, LucideLayoutDashboard, LucidePanelLeftClose,
  LucidePanelLeftOpen, LucideRotateCcwClock, LucideScanSearch, LucideSettings, LucideUsers, LucideX,
} from '@lucide/angular';
import { AuthService } from '../../core/auth/auth.service';
import { LayoutService } from '../../core/layout/layout.service';
import { NAVIGATION } from '../navigation';

/** Menu latéral : repliable sur bureau, tiroir sur mobile. Les entrées dépendent du rôle. */
@Component({
  selector: 'app-sidebar',
  imports: [
    RouterLink, RouterLinkActive, LucideClipboardCheck, LucideCpu, LucideImages, LucideLayoutDashboard,
    LucidePanelLeftClose, LucidePanelLeftOpen, LucideRotateCcwClock, LucideScanSearch, LucideSettings, LucideUsers, LucideX,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './sidebar.html',
  styleUrl: './sidebar.scss',
})
export class SidebarComponent {
  private readonly auth = inject(AuthService);
  protected readonly layout = inject(LayoutService);

  /** Groupes filtrés selon les rôles ; un groupe vide n'est pas affiché. */
  protected readonly groupes = computed(() => {
    const roles = this.auth.roles();
    return NAVIGATION
      .map((g) => ({ ...g, entrees: g.entrees.filter((e) => !e.roles || e.roles.some((r) => roles.includes(r))) }))
      .filter((g) => g.entrees.length > 0);
  });
}
