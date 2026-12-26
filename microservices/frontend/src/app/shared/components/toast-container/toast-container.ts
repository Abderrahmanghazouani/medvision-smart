import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { LucideX } from '@lucide/angular';
import { NotificationService } from '../../../core/notifications/notification.service';

/** Zone des notifications, en bas à droite, annoncée aux lecteurs d'écran (aria-live). */
@Component({
  selector: 'app-toast-container',
  imports: [LucideX],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="toasts" aria-live="polite">
      @for (n of notifications.notifications(); track n.id) {
        <div class="toast" [class]="'toast toast--' + n.type">
          <div class="toast__text">
            <p class="toast__title">{{ n.titre }}</p>
            @if (n.message) { <p class="toast__message">{{ n.message }}</p> }
          </div>
          <button class="btn btn--ghost btn--icon btn--sm" type="button" (click)="notifications.fermer(n.id)"
                  aria-label="Fermer la notification"><svg lucideX></svg></button>
        </div>
      }
    </div>
  `,
  styles: `
    .toasts { position: fixed; right: var(--space-4); bottom: var(--space-4); z-index: 1000;
              display: flex; flex-direction: column; gap: var(--space-2); width: min(360px, calc(100vw - 2rem)); }
    .toast { display: flex; gap: var(--space-2); align-items: flex-start; padding: var(--space-3) var(--space-3) var(--space-3) var(--space-4);
             background: var(--color-surface); border: 1px solid var(--color-border); border-left-width: 3px;
             border-radius: var(--radius-md); box-shadow: var(--shadow-md); }
    .toast--succes { border-left-color: var(--color-success); }
    .toast--erreur { border-left-color: var(--color-danger); }
    .toast--info { border-left-color: var(--color-info); }
    .toast__text { flex: 1; }
    .toast__title { font-weight: var(--weight-semibold); }
    .toast__message { color: var(--color-text-muted); font-size: var(--text-sm); }
  `,
})
export class ToastContainerComponent {
  protected readonly notifications = inject(NotificationService);
}
