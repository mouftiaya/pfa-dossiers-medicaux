import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, OnDestroy, OnInit, inject, signal } from '@angular/core';

import { PatientMeasurementSummary } from './observation.model';
import { ObservationService } from './observation.service';

/**
 * Patient space: selected personal measurements recorded by the doctor (weight, height, BMI, date). Read-only; the
 * server only sends these values (never the clinical notes). Refreshed every minute so a new visit appears by itself.
 */
@Component({
  selector: 'app-my-measurements',
  standalone: true,
  imports: [DatePipe, DecimalPipe],
  styles: [
    `
      .vals { display: flex; gap: 24px; flex-wrap: wrap; }
      .vals strong { font-size: 20px; }
    `,
  ],
  template: `
    <div class="card">
      <h3 style="margin: 0 0 6px">Mes mesures</h3>
      @if (summary(); as s) {
        @if (s.hasData) {
          <div class="vals">
            <div><span class="muted">Poids</span><br /><strong>{{ s.weightKg === null ? '—' : (s.weightKg | number: '1.0-1') + ' kg' }}</strong></div>
            <div><span class="muted">Taille</span><br /><strong>{{ s.heightCm === null ? '—' : (s.heightCm | number: '1.0-1') + ' cm' }}</strong></div>
            <div><span class="muted">IMC</span><br /><strong>{{ s.bmi === null ? '—' : (s.bmi | number: '1.0-1') }}</strong></div>
            <div><span class="muted">Dernière mesure</span><br /><strong>{{ s.lastMeasurementDate | date: 'dd/MM/yyyy' }}</strong></div>
          </div>
        } @else {
          <p class="muted" style="margin: 0">Aucune mesure enregistrée par votre médecin pour le moment.</p>
        }
      }
    </div>
  `,
})
export class MyMeasurementsComponent implements OnInit, OnDestroy {
  private service = inject(ObservationService);
  summary = signal<PatientMeasurementSummary | null>(null);
  private timer?: ReturnType<typeof setInterval>;

  ngOnInit(): void {
    this.load();
    this.timer = setInterval(() => this.load(), 60_000);
  }

  ngOnDestroy(): void {
    clearInterval(this.timer);
  }

  private load(): void {
    this.service.mine().subscribe({ next: (s) => this.summary.set(s), error: () => undefined });
  }
}
