import { Component, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';

import { AuthService } from '../auth/auth.service';
import { IconComponent } from '../shared/icon.component';

/** Public page opened from the activation link given by the assistant: /activate?token=... */
@Component({
  selector: 'app-activate',
  standalone: true,
  imports: [IconComponent, FormsModule],
  template: `
    <div class="auth">
      <section class="auth-hero">
        <div class="brand">
          <span class="brand-mark">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
              <path d="M12 2.69l5.66 5.66a8 8 0 1 1-11.31 0z" />
            </svg>
          </span>
          <div>
            <div class="brand-name">Cabinet de diabétologie</div>
            <div class="brand-sub">Gestion des dossiers médicaux</div>
          </div>
        </div>
        <div>
          <h1>Un suivi plus simple, des patients mieux accompagnés.</h1>
          <p>Dossiers, analyses, suivi de la glycémie et alertes intelligentes réunis dans un seul espace sécurisé.</p>
          <ul class="auth-points">
            <li>
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z" /></svg>
              Accès sécurisé selon votre rôle
            </li>
            <li>
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M22 12h-4l-3 9L9 3l-3 9H2" /></svg>
              Suivi de la glycémie sur plusieurs semaines
            </li>
            <li>
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M18 8A6 6 0 0 0 6 8c0 7-3 9-3 9h18s-3-2-3-9 M13.73 21a2 2 0 0 1-3.46 0" /></svg>
              Alertes ciblées pour l'équipe soignante
            </li>
          </ul>
        </div>
        <small>© Cabinet de diabétologie</small>
      </section>
      <section class="auth-panel">
      <form class="card auth-card" (ngSubmit)="submit()" #activateForm="ngForm">
        <h1>Activer mon compte</h1>
        <p class="muted">Choisissez le mot de passe qui vous permettra d'accéder à votre espace patient.</p>

        @if (!token) {
          <p class="error">Lien d'activation invalide : le code est manquant.</p>
        } @else {
          <label for="password">Nouveau mot de passe (8 caractères minimum)</label>
          <input
            id="password"
            name="password"
            type="password"
            [(ngModel)]="password"
            required
            minlength="8"
            autocomplete="new-password"
          />

          <label for="confirm">Confirmer le mot de passe</label>
          <input
            id="confirm"
            name="confirm"
            type="password"
            [(ngModel)]="confirm"
            required
            minlength="8"
            autocomplete="new-password"
          />

          @if (error) {
            <p class="error">{{ error }}</p>
          }

          <button type="submit" [disabled]="loading || activateForm.invalid"><app-icon name="check" />
            {{ loading ? 'Activation…' : 'Activer mon compte' }}
          </button>
        }
      </form>
      </section>
    </div>
  `,
})
export class ActivateComponent {
  private auth = inject(AuthService);
  private router = inject(Router);
  private route = inject(ActivatedRoute);

  readonly token = this.route.snapshot.queryParamMap.get('token') ?? '';

  password = '';
  confirm = '';
  error = '';
  loading = false;

  submit(): void {
    this.error = '';
    if (this.password.length < 8) {
      this.error = 'Le mot de passe doit contenir au moins 8 caractères.';
      return;
    }
    if (this.password !== this.confirm) {
      this.error = 'Les deux mots de passe ne sont pas identiques.';
      return;
    }
    this.loading = true;
    this.auth.activate(this.token, this.password).subscribe({
      next: () => this.router.navigate(['/login'], { queryParams: { activated: '1' } }),
      error: (err) => {
        this.loading = false;
        if (err.status === 400 || err.status === 410) {
          this.error =
            "Ce lien d'activation est invalide ou a expiré. Demandez un nouveau lien au cabinet.";
        } else if (err.status === 0) {
          this.error = 'Impossible de joindre le serveur. Réessayez plus tard.';
        } else {
          this.error = "L'activation a échoué. Réessayez ou contactez le cabinet.";
        }
      },
    });
  }
}
