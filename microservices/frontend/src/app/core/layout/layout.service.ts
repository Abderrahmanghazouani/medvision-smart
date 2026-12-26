import { Injectable, signal } from '@angular/core';

const CLE = 'medvision.sidebarReduite';

/** État de la coque : barre latérale réduite (bureau) ou ouverte en tiroir (mobile). */
@Injectable({ providedIn: 'root' })
export class LayoutService {
  readonly sidebarReduite = signal(localStorage.getItem(CLE) === 'true');
  readonly tiroirOuvert = signal(false);

  basculerReduction(): void {
    this.sidebarReduite.update((v) => {
      localStorage.setItem(CLE, String(!v));
      return !v;
    });
  }

  ouvrirTiroir(): void { this.tiroirOuvert.set(true); }
  fermerTiroir(): void { this.tiroirOuvert.set(false); }
}
