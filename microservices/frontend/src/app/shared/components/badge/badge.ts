import { ChangeDetectionStrategy, Component, input } from '@angular/core';

export type TonBadge = 'neutre' | 'accent' | 'succes' | 'avertissement' | 'danger' | 'info';

/** Pastille de statut (rôle, statut d'un examen…). La couleur suit le ton, jamais une valeur en dur. */
@Component({
  selector: 'app-badge',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<span class="badge" [class]="'badge badge--' + ton()"><ng-content /></span>`,
  styles: `
    .badge { display: inline-flex; align-items: center; gap: var(--space-1); height: 22px; padding: 0 var(--space-2);
             font-size: var(--text-xs); font-weight: var(--weight-medium); border-radius: var(--radius-full); }
    .badge--neutre { background: var(--color-surface-muted); color: var(--color-text-muted); }
    .badge--accent { background: var(--color-accent-soft); color: var(--color-accent); }
    .badge--succes { background: var(--color-success-soft); color: var(--color-success); }
    .badge--avertissement { background: var(--color-warning-soft); color: var(--color-warning); }
    .badge--danger { background: var(--color-danger-soft); color: var(--color-danger); }
    .badge--info { background: var(--color-info-soft); color: var(--color-info); }
  `,
})
export class BadgeComponent {
  readonly ton = input<TonBadge>('neutre');
}
