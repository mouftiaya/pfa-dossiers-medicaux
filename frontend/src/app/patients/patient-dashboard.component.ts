import { Component, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';

import { GlucoseRangeDashboardComponent } from '../glucose/glucose-range-dashboard.component';
import { ResultsDashboardComponent } from '../results/results-dashboard.component';
import { Patient } from './patient.model';
import { PatientService } from './patient.service';

type Section = 'analyses' | 'glycemia';

/**
 * Doctor: the two dashboards of a patient on one page. Each one can be shown or hidden (the choice is remembered in
 * this browser): the laboratory results, and the glycemic follow-up shown as percentages (never as values).
 */
@Component({
  selector: 'app-patient-dashboard',
  standalone: true,
  imports: [RouterLink, ResultsDashboardComponent, GlucoseRangeDashboardComponent],
  template: `
    <a class="back-link" [routerLink]="['/patients', patientId]">← Dossier du patient</a>

    <div class="page-hero">
      <div>
        <div class="hero-kicker">Tableaux de bord</div>
        @if (patient(); as p) {
          <h2>{{ p.firstName }} {{ p.lastName }}</h2>
        } @else {
          <h2>Patient</h2>
        }
        <p class="muted" style="margin: 2px 0 0">Analyses de laboratoire et suivi glycémique du patient.</p>
      </div>
      <div class="hero-links">
        <a [routerLink]="['/patients', patientId, 'results']">Tous les résultats</a>
        <a [routerLink]="['/patients', patientId, 'evolution']">Courbes détaillées</a>
        <a [routerLink]="['/patients', patientId, 'targets']">Objectifs thérapeutiques</a>
      </div>
    </div>

    <section class="panel">
      <button type="button" class="panel-head" (click)="toggle('analyses')" [attr.aria-expanded]="open().analyses" aria-controls="panel-analyses">
        <span class="panel-icon violet">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M9 3h6 M10 3v6.5L4.5 19a2 2 0 0 0 1.7 3h11.6a2 2 0 0 0 1.7-3L14 9.5V3" /><path d="M7.5 15h9" /></svg>
        </span>
        <span class="panel-title">
          <strong>Analyses de laboratoire</strong>
          <small>Dernières valeurs, référence du laboratoire et cible thérapeutique</small>
        </span>
        <span class="panel-toggle">{{ open().analyses ? 'Masquer' : 'Afficher' }}
          <svg [class.flip]="open().analyses" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"><path d="M6 9l6 6 6-6" /></svg>
        </span>
      </button>
      @if (open().analyses) {
        <div class="panel-body" id="panel-analyses">
          <app-results-dashboard [embedded]="true" />
        </div>
      }
    </section>

    <section class="panel">
      <button type="button" class="panel-head" (click)="toggle('glycemia')" [attr.aria-expanded]="open().glycemia" aria-controls="panel-glycemia">
        <span class="panel-icon amber">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M12 2.7c3.3 4 6 7.2 6 10.8a6 6 0 0 1-12 0c0-3.6 2.7-6.8 6-10.8z" /></svg>
        </span>
        <span class="panel-title">
          <strong>Suivi glycémique</strong>
          <small>Part des mesures sous la cible, dans la cible et au-dessus, par période</small>
        </span>
        <span class="panel-toggle">{{ open().glycemia ? 'Masquer' : 'Afficher' }}
          <svg [class.flip]="open().glycemia" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"><path d="M6 9l6 6 6-6" /></svg>
        </span>
      </button>
      @if (open().glycemia) {
        <div class="panel-body" id="panel-glycemia">
          <app-glucose-range-dashboard [patientId]="patientId" />
        </div>
      }
    </section>
  `,
})
export class PatientDashboardComponent implements OnInit {
  private route = inject(ActivatedRoute);
  private patientService = inject(PatientService);

  readonly patientId = Number(this.route.snapshot.paramMap.get('id'));
  patient = signal<Patient | null>(null);
  open = signal<Record<Section, boolean>>({ analyses: this.remembered('analyses'), glycemia: this.remembered('glycemia') });

  ngOnInit(): void {
    this.patientService.get(this.patientId).subscribe({ next: (p) => this.patient.set(p), error: () => undefined });
  }

  toggle(section: Section): void {
    const next = { ...this.open(), [section]: !this.open()[section] };
    this.open.set(next);
    try {
      localStorage.setItem('dashboard.' + section, next[section] ? '1' : '0');
    } catch {
      // storage unavailable: the choice just is not remembered
    }
  }

  private remembered(section: Section): boolean {
    try {
      return localStorage.getItem('dashboard.' + section) !== '0';
    } catch {
      return true;
    }
  }
}
