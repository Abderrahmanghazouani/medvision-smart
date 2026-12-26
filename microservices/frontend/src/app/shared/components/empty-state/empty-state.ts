import { ChangeDetectionStrategy, Component, input } from '@angular/core';

/** État vide : aucune donnée, ou fonctionnalité pas encore disponible. */
@Component({
  selector: 'app-empty-state',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="empty" role="status">
      <div class="empty__icon" aria-hidden="true"><ng-content select="[icon]" /></div>
      <h3 class="empty__title">{{ titre() }}</h3>
      @if (message()) { <p class="empty__message">{{ message() }}</p> }
      <div class="empty__actions"><ng-content /></div>
    </div>
  `,
  styles: `
    .empty { display: flex; flex-direction: column; align-items: center; text-align: center;
             gap: var(--space-2); padding: var(--space-10) var(--space-6); }
    .empty__icon { display: grid; place-items: center; width: 44px; height: 44px; margin-bottom: var(--space-2);
                   border-radius: var(--radius-full); background: var(--color-surface-muted); color: var(--color-text-muted); }
    .empty__icon :is(svg) { width: 22px; height: 22px; }
    .empty__icon:empty { display: none; }
    .empty__title { font-size: var(--text-lg); }
    .empty__message { max-width: 420px; color: var(--color-text-muted); }
    .empty__actions { margin-top: var(--space-3); }
  `,
})
export class EmptyStateComponent {
  readonly titre = input.required<string>();
  readonly message = input<string>();
}
