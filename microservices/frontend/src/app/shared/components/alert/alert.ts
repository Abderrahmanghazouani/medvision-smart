import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { LucideCircleExclamationPoint, LucideCircleCheck, LucideInfo, LucideTriangleExclamationPoint } from '@lucide/angular';

export type TypeAlerte = 'info' | 'succes' | 'avertissement' | 'erreur';

/** Message encadré dans une page (erreur d'un formulaire, information…). */
@Component({
  selector: 'app-alert',
  imports: [LucideCircleExclamationPoint, LucideCircleCheck, LucideInfo, LucideTriangleExclamationPoint],
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { '[attr.role]': "type() === 'erreur' ? 'alert' : 'status'" },
  template: `
    <div class="alert" [class]="'alert alert--' + type()">
      @switch (type()) {
        @case ('erreur') { <svg lucideCircleExclamationPoint aria-hidden="true"></svg> }
        @case ('succes') { <svg lucideCircleCheck aria-hidden="true"></svg> }
        @case ('avertissement') { <svg lucideTriangleExclamationPoint aria-hidden="true"></svg> }
        @default { <svg lucideInfo aria-hidden="true"></svg> }
      }
      <div>
        @if (titre()) { <p class="alert__title">{{ titre() }}</p> }
        <div class="alert__message"><ng-content /></div>
      </div>
    </div>
  `,
  styles: `
    .alert { display: flex; gap: var(--space-3); align-items: flex-start;
             padding: var(--space-3) var(--space-4); border-radius: var(--radius-md); border: 1px solid transparent;
             font-size: var(--text-sm); }
    .alert svg { width: 18px; height: 18px; flex: none; margin-top: 1px; }
    .alert__title { font-weight: var(--weight-semibold); }
    .alert--info { background: var(--color-info-soft); color: var(--color-info); }
    .alert--succes { background: var(--color-success-soft); color: var(--color-success); }
    .alert--avertissement { background: var(--color-warning-soft); color: var(--color-warning); }
    .alert--erreur { background: var(--color-danger-soft); color: var(--color-danger); }
    .alert__message { color: var(--color-text); }
  `,
})
export class AlertComponent {
  readonly type = input<TypeAlerte>('info');
  readonly titre = input<string>();
}
