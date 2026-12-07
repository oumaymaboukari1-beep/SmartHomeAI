import { Component } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { ActivatedRoute } from '@angular/router';
import { finalize } from 'rxjs';
import { ApiService } from '../../core/api/api.service';

@Component({
  selector: 'app-password-reset',
  standalone: false,
  template: `
    <ion-content>
      <main class="reset-wrap">
        <ion-card>
          <ion-card-header>
            <p class="eyebrow">SMART HOME</p>
            <ion-card-title>
              {{ token ? 'Choisir un nouveau mot de passe' : 'Réinitialiser le mot de passe' }}
            </ion-card-title>
            <ion-card-subtitle *ngIf="!token">
              Nous vous enverrons un lien sécurisé si un compte correspond à cette adresse.
            </ion-card-subtitle>
          </ion-card-header>
          <ion-card-content>
            <form *ngIf="!token && !requestSent" (ngSubmit)="requestReset()">
              <ion-item>
                <ion-input type="email" label="Adresse e-mail" labelPlacement="stacked" name="email"
                  [(ngModel)]="email" required maxlength="254" autocomplete="email"></ion-input>
              </ion-item>
              <ion-text color="danger" *ngIf="errorMessage"><p>{{ errorMessage }}</p></ion-text>
              <ion-button expand="block" type="submit" [disabled]="loading || !email.trim()" class="submit">
                {{ loading ? 'Envoi…' : 'Envoyer le lien' }}
              </ion-button>
            </form>

            <section *ngIf="requestSent">
              <ion-text color="success">
                <p>Si cette adresse correspond à un compte, un lien de réinitialisation a été envoyé. Vérifiez aussi vos courriers indésirables.</p>
              </ion-text>
            </section>

            <form *ngIf="token && !resetComplete" (ngSubmit)="resetPassword()">
              <ion-item>
                <ion-input type="password" label="Nouveau mot de passe" labelPlacement="stacked" name="newPassword"
                  [(ngModel)]="newPassword" required minlength="8" maxlength="72" autocomplete="new-password"></ion-input>
              </ion-item>
              <ion-item>
                <ion-input type="password" label="Confirmer le mot de passe" labelPlacement="stacked" name="confirmPassword"
                  [(ngModel)]="confirmPassword" required minlength="8" maxlength="72" autocomplete="new-password"></ion-input>
              </ion-item>
              <ion-text color="danger" *ngIf="errorMessage"><p>{{ errorMessage }}</p></ion-text>
              <ion-button expand="block" type="submit"
                [disabled]="loading || newPassword.length < 8 || !confirmPassword" class="submit">
                {{ loading ? 'Enregistrement…' : 'Enregistrer le nouveau mot de passe' }}
              </ion-button>
            </form>

            <ion-text color="success" *ngIf="resetComplete">
              <p>Votre mot de passe a été modifié. Vous pouvez maintenant vous connecter.</p>
            </ion-text>
            <ion-button fill="clear" expand="block" routerLink="/login">
              Retour à la connexion
            </ion-button>
          </ion-card-content>
        </ion-card>
      </main>
    </ion-content>
  `,
  styles: [`
    .reset-wrap { min-height: 100%; display: grid; place-items: center; padding: 20px; }
    ion-card { width: min(100%, 440px); padding: 14px; }
    .eyebrow { color: #167f78; font-size: .75rem; font-weight: 800; letter-spacing: .16em; }
    ion-item { margin: 8px 0; }
    .submit { margin-top: 20px; }
  `],
})
export class PasswordResetPage {
  readonly token: string;
  email = '';
  newPassword = '';
  confirmPassword = '';
  loading = false;
  requestSent = false;
  resetComplete = false;
  errorMessage = '';

  constructor(
    private readonly api: ApiService,
    private readonly route: ActivatedRoute,
  ) {
    this.token = this.route.snapshot.queryParamMap.get('token') ?? '';
  }

  requestReset(): void {
    if (this.loading || !this.email.trim()) return;
    this.errorMessage = '';
    this.loading = true;
    this.api.requestPasswordReset(this.email.trim()).pipe(finalize(() => { this.loading = false; }))
      .subscribe({
        next: () => { this.requestSent = true; },
        error: () => {
          this.errorMessage = 'Impossible de traiter la demande. Vérifiez que le serveur est disponible et réessayez.';
        },
      });
  }

  resetPassword(): void {
    this.errorMessage = '';
    if (this.loading) return;
    if (this.newPassword.length < 8) {
      this.errorMessage = 'Le mot de passe doit contenir au moins 8 caractères.';
      return;
    }
    if (this.newPassword !== this.confirmPassword) {
      this.errorMessage = 'La confirmation ne correspond pas au nouveau mot de passe.';
      return;
    }

    this.loading = true;
    this.api.resetPassword(this.token, this.newPassword).pipe(finalize(() => { this.loading = false; }))
      .subscribe({
        next: () => { this.resetComplete = true; },
        error: (error: HttpErrorResponse) => {
          this.errorMessage = error.status === 400
            ? 'Ce lien est invalide ou a expiré. Demandez un nouveau lien.'
            : 'Impossible de modifier le mot de passe. Vérifiez que le serveur est disponible et réessayez.';
        },
      });
  }
}
