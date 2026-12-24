import { Component, OnInit, inject, signal } from '@angular/core';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { filter } from 'rxjs';

import { AlertService } from '../alerts/alert.service';
import { AuthService, Role } from '../auth/auth.service';

const ROLE_LABELS: Record<Role, string> = {
  DOCTOR: 'Médecin',
  ASSISTANT: 'Assistant(e)',
  ADMIN: 'Administrateur',
  PATIENT: 'Patient',
};

/** Feather-style icon paths (24x24, stroke). */
const ICONS = {
  users:
    'M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2 M9 3a4 4 0 1 0 0 8 4 4 0 0 0 0-8 M23 21v-2a4 4 0 0 0-3-3.87 M16 3.13a4 4 0 0 1 0 7.75',
  bell: 'M18 8A6 6 0 0 0 6 8c0 7-3 9-3 9h18s-3-2-3-9 M13.73 21a2 2 0 0 1-3.46 0',
  drop: 'M12 2.69l5.66 5.66a8 8 0 1 1-11.31 0z',
  file: 'M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z M14 2v6h6 M16 13H8 M16 17H8 M10 9H8',
};

interface NavItem {
  path: string;
  label: string;
  icon: string;
  exact?: boolean;
  badge?: boolean;
}

/** Sidebar navigation of the user's role, shared by every page after login. */
@Component({
  selector: 'app-shell',
  standalone: true,
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  template: `
    <div class="app">
      <aside class="sidebar" [class.open]="menuOpen()">
        <div class="brand">
          <span class="brand-mark">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
              <path d="M12 2.69l5.66 5.66a8 8 0 1 1-11.31 0z" />
            </svg>
          </span>
          <div>
            <div class="brand-name">Cabinet de diabétologie</div>
            <div class="brand-sub">Dossiers médicaux</div>
          </div>
        </div>

        <div class="nav-label">Navigation</div>
        <nav class="side-nav">
          @for (item of items; track item.path) {
            <a
              [routerLink]="item.path"
              routerLinkActive="active"
              [routerLinkActiveOptions]="{ exact: !!item.exact }"
              (click)="menuOpen.set(false)"
            >
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                <path [attr.d]="item.icon" />
              </svg>
              <span>{{ item.label }}</span>
              @if (item.badge && openAlerts() > 0) {
                <span class="nav-count">{{ openAlerts() }}</span>
              }
            </a>
          }
        </nav>

        <div class="side-user">
          <span class="avatar">{{ initials }}</span>
          <div class="who">
            <strong>{{ username }}</strong>
            <span>{{ roleLabel }}</span>
          </div>
          <button class="icon-btn" type="button" (click)="logout()" title="Déconnexion" aria-label="Déconnexion">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
              <path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4 M16 17l5-5-5-5 M21 12H9" />
            </svg>
          </button>
        </div>
      </aside>
      <div class="scrim" [class.open]="menuOpen()" (click)="menuOpen.set(false)"></div>

      <div class="main">
        <div class="mobile-bar">
          <button class="secondary" type="button" (click)="menuOpen.set(!menuOpen())" aria-label="Menu">
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round">
              <path d="M3 12h18 M3 6h18 M3 18h18" />
            </svg>
          </button>
          <strong>Cabinet de diabétologie</strong>
        </div>
        <main class="container">
          <router-outlet />
        </main>
      </div>
    </div>
  `,
})
export class ShellComponent implements OnInit {
  private auth = inject(AuthService);
  private router = inject(Router);
  private alerts = inject(AlertService);

  menuOpen = signal(false);
  openAlerts = signal(0);

  get role(): Role | undefined {
    return this.auth.session?.role;
  }

  get items(): NavItem[] {
    switch (this.role) {
      case 'ADMIN':
        return [
          { path: '/admin/users', label: 'Utilisateurs', icon: ICONS.users },
          { path: '/admin/audit', label: "Journal d'activité", icon: ICONS.file },
        ];
      case 'PATIENT':
        return [
          { path: '/portal', label: 'Ma glycémie', icon: ICONS.drop, exact: true },
        ];
      default:
        return [
          { path: '/patients', label: 'Patients', icon: ICONS.users },
          { path: '/alerts', label: 'Alertes', icon: ICONS.bell, badge: true },
        ];
    }
  }

  get username(): string {
    return this.auth.session?.username ?? '';
  }

  get initials(): string {
    return this.username.slice(0, 2);
  }

  get roleLabel(): string {
    return this.role ? ROLE_LABELS[this.role] : '';
  }

  ngOnInit(): void {
    this.refreshAlertCount();
    this.router.events.pipe(filter((e) => e instanceof NavigationEnd)).subscribe(() => this.refreshAlertCount());
  }

  /** Number of unread alerts (open alerts with an older backend), shown next to "Alertes" for the medical staff. */
  private refreshAlertCount(): void {
    if (this.role !== 'DOCTOR' && this.role !== 'ASSISTANT') {
      return;
    }
    this.alerts.summary().subscribe({
      next: (s) => this.openAlerts.set(s.unread ?? s.open),
      error: () => undefined,
    });
  }

  logout(): void {
    this.auth.logout();
    this.router.navigate(['/login']);
  }
}
