import { Injectable, signal } from '@angular/core';

export type TypeNotification = 'succes' | 'erreur' | 'info';

export interface Notification {
  id: number;
  type: TypeNotification;
  titre: string;
  message?: string;
}

/** Notifications éphémères (toasts), affichées par ToastContainerComponent. */
@Injectable({ providedIn: 'root' })
export class NotificationService {
  private compteur = 0;
  private readonly liste = signal<Notification[]>([]);
  readonly notifications = this.liste.asReadonly();

  succes(titre: string, message?: string): void { this.ajouter('succes', titre, message); }
  erreur(titre: string, message?: string): void { this.ajouter('erreur', titre, message); }
  info(titre: string, message?: string): void { this.ajouter('info', titre, message); }

  fermer(id: number): void {
    this.liste.update((l) => l.filter((n) => n.id !== id));
  }

  private ajouter(type: TypeNotification, titre: string, message?: string): void {
    const id = ++this.compteur;
    this.liste.update((l) => [...l, { id, type, titre, message }]);
    setTimeout(() => this.fermer(id), type === 'erreur' ? 8000 : 5000);
  }
}
