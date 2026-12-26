import { DOCUMENT } from '@angular/common';
import { effect, inject, Injectable, signal } from '@angular/core';

export type Theme = 'clair' | 'sombre';
const CLE = 'medvision.theme';

/** Thème clair / sombre, mémorisé dans le navigateur (simple préférence, sans donnée sensible). */
@Injectable({ providedIn: 'root' })
export class ThemeService {
  private readonly document = inject(DOCUMENT);
  readonly theme = signal<Theme>(this.themeInitial());

  constructor() {
    effect(() => {
      const theme = this.theme();
      this.document.documentElement.dataset['theme'] = theme === 'sombre' ? 'dark' : 'light';
      localStorage.setItem(CLE, theme);
    });
  }

  basculer(): void {
    this.theme.update((t) => (t === 'clair' ? 'sombre' : 'clair'));
  }

  private themeInitial(): Theme {
    const memorise = localStorage.getItem(CLE);
    if (memorise === 'clair' || memorise === 'sombre') return memorise;
    return window.matchMedia?.('(prefers-color-scheme: dark)').matches ? 'sombre' : 'clair';
  }
}
