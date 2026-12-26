import { DIALOG_DATA, DialogRef } from '@angular/cdk/dialog';
import { ChangeDetectionStrategy, Component, inject } from '@angular/core';

export interface DonneesConfirmation {
  titre: string;
  message: string;
  libelleConfirmer: string;
  danger?: boolean;
}

/** Fenêtre de confirmation générique (ouverte avec le service Dialog du CDK). Renvoie true si confirmé. */
@Component({
  selector: 'app-confirm-dialog',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="dialog" role="alertdialog" aria-labelledby="titre-confirmation" aria-describedby="message-confirmation">
      <h2 id="titre-confirmation" class="dialog__titre">{{ data.titre }}</h2>
      <p id="message-confirmation" class="text-muted">{{ data.message }}</p>
      <div class="dialog__actions">
        <button type="button" class="btn btn--secondary" (click)="ref.close(false)">Annuler</button>
        <button type="button" class="btn" [class.btn--danger]="data.danger" [class.btn--primary]="!data.danger"
                (click)="ref.close(true)" cdkFocusInitial>{{ data.libelleConfirmer }}</button>
      </div>
    </div>
  `,
})
export class ConfirmDialogComponent {
  protected readonly data = inject<DonneesConfirmation>(DIALOG_DATA);
  protected readonly ref = inject<DialogRef<boolean>>(DialogRef);
}
