import { ChangeDetectionStrategy, Component, input } from '@angular/core';

/** En-tête commun à toutes les pages : titre, description, actions à droite. */
@Component({
  selector: 'app-page-header',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <header class="page-header">
      <div>
        <h1>{{ titre() }}</h1>
        @if (description()) { <p class="text-muted">{{ description() }}</p> }
      </div>
      <div class="page-header__actions"><ng-content /></div>
    </header>
  `,
  styles: `
    .page-header { display: flex; align-items: flex-end; justify-content: space-between; gap: var(--space-4); flex-wrap: wrap; }
    .page-header p { margin-top: var(--space-1); }
    .page-header__actions { display: flex; gap: var(--space-2); }
  `,
})
export class PageHeaderComponent {
  readonly titre = input.required<string>();
  readonly description = input<string>();
}
