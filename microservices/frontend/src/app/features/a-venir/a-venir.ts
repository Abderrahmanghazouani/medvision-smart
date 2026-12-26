import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { LucideConstruction } from '@lucide/angular';
import { EmptyStateComponent } from '../../shared/components/empty-state/empty-state';
import { PageHeaderComponent } from '../../shared/components/page-header/page-header';

/**
 * Page provisoire d'une fonctionnalité qui attend son microservice.
 * Elle dit honnêtement ce qui manque, sans données fictives (data : titre, service).
 */
@Component({
  selector: 'app-a-venir',
  imports: [PageHeaderComponent, EmptyStateComponent, LucideConstruction],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="page">
      <app-page-header [titre]="titre" />
      <section class="card">
        <app-empty-state titre="Fonctionnalité en cours d'intégration"
                         [message]="'Cette page sera branchée sur ' + service + ' dès son intégration dans la branche develop.'">
          <svg icon lucideConstruction></svg>
        </app-empty-state>
      </section>
    </div>
  `,
})
export class AVenirComponent {
  private readonly data = inject(ActivatedRoute).snapshot.data;
  protected readonly titre = this.data['titre'] as string;
  protected readonly service = this.data['service'] as string;
}
