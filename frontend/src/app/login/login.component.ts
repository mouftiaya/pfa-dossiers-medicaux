import { Component, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';

import { AuthService } from '../auth/auth.service';

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [FormsModule],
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
      <form class="card auth-card" (ngSubmit)="submit()" #loginForm="ngForm">
        <h1>Connexion</h1>
        <p class="muted">Entrez vos identifiants pour accéder à votre espace.</p>

        <label for="username">Nom d'utilisateur</label>
        <input id="username" name="username" [(ngModel)]="username" required autocomplete="username" />

        <label for="password">Mot de passe</label>
        <input
          id="password"
          name="password"
          type="password"
          [(ngModel)]="password"
          required
          autocomplete="current-password"
        />

        @if (activated) {
          <p class="alert info">Votre compte est activé. Vous pouvez maintenant vous connecter.</p>
        }
        @if (error) {
          <p class="error">{{ error }}</p>
        }

        <button type="submit" [disabled]="loading || loginForm.invalid">
          {{ loading ? 'Connexion…' : 'Se connecter' }}
        </button>
      </form>
      </section>
    </div>
  `,
})
export class LoginComponent {
  private auth = inject(AuthService);
  private router = inject(Router);
  private route = inject(ActivatedRoute);

  readonly activated = this.route.snapshot.queryParamMap.get('activated') === '1';

  username = '';
  password = '';
  error = '';
  loading = false;

  submit(): void {
    this.loading = true;
    this.error = '';
    this.auth.login(this.username, this.password).subscribe({
      next: () => this.router.navigate(['/']), // the home guard picks the page of the role
      error: (err) => {
        this.loading = false;
        this.error =
          err.status === 401
            ? 'Identifiants incorrects.'
            : 'Impossible de joindre le serveur. Vérifiez que le backend est démarré.';
      },
    });
  }
}
