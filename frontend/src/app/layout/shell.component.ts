import { Component, OnInit, inject, signal } from '@angular/core';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { filter } from 'rxjs';

import { AlertService } from '../alerts/alert.service';
import { AuthService, Role } from '../auth/auth.service';
import { IconComponent, IconName } from '../shared/icon.component';

const ROLE_LABELS: Record<Role, string> = {
  DOCTOR: 'Médecin',
  ASSISTANT: 'Assistant(e)',
  ADMIN: 'Administrateur',
  PATIENT: 'Patient',
};

interface NavItem {
  path: string;
  label: string;
  icon: IconName;
  exact?: boolean;
  badge?: boolean;
}

/** Sidebar navigation of the user's role, shared by every page after login. */
@Component({
  selector: 'app-shell',
  standalone: true,
  imports: [RouterOutlet, RouterLink, RouterLinkActive, IconComponent],
  template: `
    <div class="app">
      <aside class="sidebar" [class.open]="menuOpen()">
        <div class="brand">
          <span class="brand-mark"><app-icon name="droplet" [size]="22" /></span>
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
              <app-icon [name]="item.icon" [size]="19" />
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
            <app-icon name="log-out" [size]="18" />
          </button>
        </div>
      </aside>
      <div class="scrim" [class.open]="menuOpen()" (click)="menuOpen.set(false)"></div>

      <div class="main">
        <header class="topbar">
          <button class="secondary menu-btn sm" type="button" (click)="menuOpen.set(!menuOpen())" aria-label="Ouvrir le menu" title="Menu">
            <app-icon name="menu" [size]="19" />
          </button>
          <div>
            <div class="crumb">Cabinet de diabétologie</div>
            <div class="page-title">{{ pageTitle() }}</div>
          </div>
          <span class="spacer"></span>
          @if (role === 'DOCTOR' || role === 'ASSISTANT') {
            <a class="btn top-icon" routerLink="/alerts" title="Alertes" aria-label="Alertes">
              <app-icon name="bell" [size]="19" />
              @if (openAlerts() > 0) {
                <span class="dot-count">{{ openAlerts() }}</span>
              }
            </a>
          }
          <div class="account">
            <button type="button" class="account-btn" (click)="accountOpen.set(!accountOpen())" [attr.aria-expanded]="accountOpen()" aria-haspopup="menu">
              <span class="avatar sm">{{ initials }}</span>
              <span class="who"><strong>{{ username }}</strong><span>{{ roleLabel }}</span></span>
              <app-icon name="chevron-down" [size]="16" />
            </button>
            @if (accountOpen()) {
              <div class="menu-pop" role="menu">
                <div class="info"><strong>{{ username }}</strong><span>{{ roleLabel }}</span></div>
                <button type="button" role="menuitem" (click)="logout()"><app-icon name="log-out" />Se déconnecter</button>
              </div>
            }
          </div>
        </header>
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
  accountOpen = signal(false);
  pageTitle = signal('');
  openAlerts = signal(0);

  get role(): Role | undefined {
    return this.auth.session?.role;
  }

  get items(): NavItem[] {
    switch (this.role) {
      case 'ADMIN':
        return [
          { path: '/admin/users', label: 'Utilisateurs', icon: 'users' },
          { path: '/admin/audit', label: "Journal d'activité", icon: 'file-text' },
        ];
      case 'PATIENT':
        return [
          { path: '/portal', label: 'Ma glycémie', icon: 'droplet', exact: true },
        ];
      default:
        return [
          { path: '/patients', label: 'Patients', icon: 'users' },
          { path: '/alerts', label: 'Alertes', icon: 'bell', badge: true },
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
    this.pageTitle.set(this.titleFor(this.router.url));
    this.router.events.pipe(filter((e) => e instanceof NavigationEnd)).subscribe(() => {
      this.refreshAlertCount();
      this.accountOpen.set(false);
      this.pageTitle.set(this.titleFor(this.router.url));
    });
  }

  /** Title shown in the header, from the current URL (display only). */
  private titleFor(url: string): string {
    const path = url.split('?')[0];
    const rules: [RegExp, string][] = [
      [/^\/patients\/\d+\/dashboard/, 'Tableau de bord du patient'],
      [/^\/patients\/\d+\/results/, "Résultats d'analyses"],
      [/^\/patients\/\d+\/evolution/, 'Évolution des résultats'],
      [/^\/patients\/\d+\/targets/, 'Objectifs thérapeutiques'],
      [/^\/patients\/\d+/, 'Dossier patient'],
      [/^\/patients/, 'Patients'],
      [/^\/results\/\d+/, "Détail d'un résultat"],
      [/^\/alerts\/\d+/, "Détail d'une alerte"],
      [/^\/alerts/, 'Alertes'],
      [/^\/admin\/users/, 'Utilisateurs'],
      [/^\/admin\/audit/, "Journal d'activité"],
      [/^\/portal/, 'Ma glycémie'],
    ];
    return rules.find(([rx]) => rx.test(path))?.[1] ?? 'Cabinet de diabétologie';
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
