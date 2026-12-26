import { ChangeDetectionStrategy, Component, input } from '@angular/core';

/** Indicateur de chargement accessible (annoncé aux lecteurs d'écran). */
@Component({
  selector: 'app-spinner',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<span class="spinner" [style.width.px]="taille()" [style.height.px]="taille()" role="status">
               <span class="sr-only">{{ libelle() }}</span></span>`,
  styles: `
    .spinner { display: inline-block; border-radius: 50%;
               border: 2px solid currentColor; border-right-color: transparent;
               animation: tourner 0.7s linear infinite; vertical-align: middle; }
    @keyframes tourner { to { transform: rotate(360deg); } }
  `,
})
export class SpinnerComponent {
  readonly taille = input(16);
  readonly libelle = input('Chargement…');
}
