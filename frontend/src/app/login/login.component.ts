import { Component, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';

import { AuthService } from '../auth/auth.service';
import { IconComponent } from '../shared/icon.component';

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [FormsModule, IconComponent],
  template: `
    <div class="auth">
      <section class="auth-hero">
        <div class="brand">
          <span class="brand-mark"><app-icon name="droplet" [size]="28" /></span>
          <span class="sep"></span>
          <div>
            <div class="brand-name">Cabinet de diabétologie</div>
            <div class="brand-sub">Gestion des dossiers médicaux</div>
          </div>
        </div>
        <div>
          <h1>Un suivi plus simple, des patients mieux <em>accompagnés.</em></h1>
          <div class="rule"></div>
          <p>Dossiers, analyses, suivi de la glycémie et alertes intelligentes réunis dans un seul espace sécurisé.</p>
        </div>
        <ul class="auth-points">
          <li><span class="chip"><app-icon name="shield" [size]="20" /></span>Accès sécurisé selon votre rôle</li>
          <li><span class="chip"><app-icon name="heart-pulse" [size]="20" /></span>Suivi de la glycémie sur plusieurs semaines</li>
          <li><span class="chip"><app-icon name="bell" [size]="20" /></span>Alertes ciblées pour l'équipe soignante</li>
        </ul>
        <div class="auth-art" aria-hidden="true">
          <svg viewBox="0 0 560 210" fill="none">
            <ellipse cx="270" cy="200" rx="250" ry="10" fill="#000" opacity="0.1" />
            <path d="M40 190c10-60 60-95 125-95" stroke="#bff4f1" stroke-width="7" stroke-linecap="round" opacity="0.55" />
            <circle cx="165" cy="95" r="12" fill="#bff4f1" opacity="0.7" />
            <g transform="rotate(-8 300 130)">
              <rect x="215" y="40" width="170" height="150" rx="26" fill="#f4fbfc" />
              <rect x="215" y="40" width="170" height="150" rx="26" stroke="#bfe3e6" stroke-width="3" />
              <rect x="236" y="58" width="128" height="62" rx="12" fill="#0b6f7b" />
              <path d="M248 100l16-14 14 9 18-22 16 16 14-8 24 12" stroke="#55cfcb" stroke-width="3.5" stroke-linecap="round" stroke-linejoin="round" />
              <circle cx="262" cy="150" r="15" fill="#d9eef0" />
              <circle cx="300" cy="150" r="15" fill="#d9eef0" />
              <rect x="326" y="138" width="38" height="24" rx="12" fill="#008c91" />
            </g>
            <g transform="rotate(-18 470 150)">
              <rect x="430" y="140" width="110" height="26" rx="13" fill="#f4fbfc" />
              <rect x="500" y="140" width="40" height="26" rx="13" fill="#008c91" />
            </g>
          </svg>
        </div>
      </section>

      <section class="auth-panel">
        <form class="auth-card" (ngSubmit)="submit()" #loginForm="ngForm">
          <div class="auth-badge"><app-icon name="clipboard-plus" [size]="38" /></div>
          <h1>Connexion</h1>
          <p class="lead">Entrez vos identifiants pour accéder à votre espace.</p>

          <label for="username"><app-icon name="user" [size]="18" />Nom d'utilisateur</label>
          <div class="field">
            <app-icon name="user" [size]="19" />
            <input id="username" name="username" [(ngModel)]="username" required autocomplete="username" />
          </div>

          <label for="password"><app-icon name="lock" [size]="18" />Mot de passe</label>
          <div class="field">
            <app-icon name="lock" [size]="19" />
            <input
              id="password"
              name="password"
              [type]="showPassword ? 'text' : 'password'"
              [(ngModel)]="password"
              required
              autocomplete="current-password"
            />
            <button
              type="button"
              class="reveal"
              (click)="showPassword = !showPassword"
              [attr.aria-label]="showPassword ? 'Masquer le mot de passe' : 'Afficher le mot de passe'"
              [attr.aria-pressed]="showPassword"
              [title]="showPassword ? 'Masquer le mot de passe' : 'Afficher le mot de passe'"
            >
              <app-icon [name]="showPassword ? 'eye' : 'eye-off'" [size]="20" />
            </button>
          </div>

          @if (activated) {
            <p class="alert info" style="margin-top: 14px">Votre compte est activé. Vous pouvez maintenant vous connecter.</p>
          }
          @if (error) {
            <p class="error" style="margin-top: 14px">{{ error }}</p>
          }

          <button type="submit" [disabled]="loading || loginForm.invalid">
            {{ loading ? 'Connexion…' : 'Se connecter' }}
            @if (!loading) {
              <app-icon name="arrow-right" [size]="20" />
            }
          </button>
          <div class="foot"><app-icon name="info" [size]="17" />© {{ year }} Cabinet de diabétologie</div>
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

  readonly year = new Date().getFullYear();
  showPassword = false;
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
