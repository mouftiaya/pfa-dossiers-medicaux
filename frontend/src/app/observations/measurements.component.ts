import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, Input, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { Consultation } from '../consultations/consultation.model';
import { Comparison, MeasurementForm, Observation } from './observation.model';
import { ObservationService } from './observation.service';
import { IconComponent } from '../shared/icon.component';

/**
 * Doctor: measurements of a patient. New measurements are attached to ONE consultation and never replace the ones of
 * other visits; the table shows the full history and the comparison between the last two visits.
 */
@Component({
  selector: 'app-measurements',
  standalone: true,
  imports: [IconComponent, FormsModule, DatePipe, DecimalPipe],
  styles: [
    `
      table { width: 100%; border-collapse: collapse; }
      th, td { text-align: left; padding: 6px 8px; border-bottom: 1px solid #e2e8f0; }
      .up { color: #b45309; } .down { color: #0369a1; }
      .grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(150px, 1fr)); gap: 10px; }
    `,
  ],
  template: `
    <div class="card">
      <div class="toolbar">
        <h3 style="margin: 0">Mesures et évolution</h3>
        <span class="spacer"></span>
        <button class="secondary" (click)="toggleForm()"><app-icon name="x" />{{ showForm() ? 'Fermer' : 'Saisir des mesures' }}</button>
      </div>

      @if (showForm()) {
        <form class="form-grid" (ngSubmit)="save()">
          <div class="full">
            <label for="mConsultation">Consultation concernée</label>
            <select id="mConsultation" name="consultationId" [(ngModel)]="consultationId">
              <option [ngValue]="null">Choisir une consultation…</option>
              @for (c of consultations; track c.id) {
                <option [ngValue]="c.id">{{ c.consultationDate | date: 'dd/MM/yyyy' }} · {{ c.reason }}</option>
              }
            </select>
          </div>
          @if (latest(); as l) {
            <p class="muted full" style="margin: 0">
              Dernières mesures ({{ l.recordedAt | date: 'dd/MM/yyyy' }}) : {{ l.weightKg ?? '—' }} kg · {{ l.heightCm ?? '—' }} cm ·
              TA {{ l.bloodPressure ?? '—' }} · FC {{ l.heartRate ?? '—' }}
            </p>
          }
          <div class="grid full">
            <div><label for="mw">Poids (kg)</label><input id="mw" name="w" type="number" step="0.1" [(ngModel)]="form.weightKg" /></div>
            <div><label for="mh">Taille (cm)</label><input id="mh" name="h" type="number" step="0.1" [(ngModel)]="form.heightCm" /></div>
            <div><label for="ms">Tension systolique</label><input id="ms" name="s" type="number" [(ngModel)]="form.systolic" /></div>
            <div><label for="md">Tension diastolique</label><input id="md" name="d" type="number" [(ngModel)]="form.diastolic" /></div>
            <div><label for="mhr">Fréquence cardiaque (bpm)</label><input id="mhr" name="hr" type="number" [(ngModel)]="form.heartRate" /></div>
            <div><label for="mg">Glycémie capillaire (mg/dL)</label><input id="mg" name="g" type="number" [(ngModel)]="form.glucoseMgDl" /></div>
          </div>
          <p class="muted full" style="margin: 0">L'IMC est calculé automatiquement à partir du poids et de la taille saisis ici.</p>
          @if (error) {
            <p class="error full">{{ error }}</p>
          }
          <div class="full"><button type="submit" [disabled]="!consultationId"><app-icon name="save" />Enregistrer les mesures</button></div>
        </form>
      }

      @if (history().length === 0) {
        <p class="muted">Aucune mesure enregistrée pour ce patient.</p>
      } @else {
        @if (comparison(); as c) {
          @if (c.previous && c.current) {
            <h4>Comparaison : {{ c.previous.recordedAt | date: 'dd/MM/yyyy' }} → {{ c.current.recordedAt | date: 'dd/MM/yyyy' }}</h4>
            <table>
              <thead><tr><th>Paramètre</th><th>Visite précédente</th><th>Dernière visite</th><th>Variation</th></tr></thead>
              <tbody>
                @for (r of c.rows; track r.parameter) {
                  <tr>
                    <td>{{ r.label }}</td>
                    <td>{{ r.previous === null ? '—' : (r.previous | number: '1.0-1') + ' ' + r.unit }}</td>
                    <td>{{ r.current === null ? '—' : (r.current | number: '1.0-1') + ' ' + r.unit }}</td>
                    <td [class.up]="(r.change ?? 0) > 0" [class.down]="(r.change ?? 0) < 0">
                      {{ r.change === null ? '—' : (r.change > 0 ? '+' : '') + (r.change | number: '1.0-1') }}
                    </td>
                  </tr>
                }
              </tbody>
            </table>
          } @else {
            <p class="muted">Une seule visite avec mesures : la comparaison apparaîtra à la prochaine.</p>
          }
        }
        <h4>Historique</h4>
        <table>
          <thead><tr><th>Date</th><th>Poids</th><th>Taille</th><th>IMC</th><th>TA</th><th>FC</th><th>Glycémie</th><th></th></tr></thead>
          <tbody>
            @for (o of historyNewestFirst(); track o.id) {
              <tr>
                <td>{{ o.recordedAt | date: 'dd/MM/yyyy' }}</td>
                <td>{{ o.weightKg ?? '—' }}</td>
                <td>{{ o.heightCm ?? '—' }}</td>
                <td>{{ o.bmi ?? '—' }}</td>
                <td>{{ o.bloodPressure ?? '—' }}</td>
                <td>{{ o.heartRate ?? '—' }}</td>
                <td>{{ o.glucoseMgDl ?? '—' }}</td>
                <td class="muted">{{ o.validated ? 'validée' : 'brouillon' }}</td>
              </tr>
            }
          </tbody>
        </table>
      }
    </div>
  `,
})
export class MeasurementsComponent implements OnInit {
  private service = inject(ObservationService);

  @Input({ required: true }) patientId!: number;
  @Input() consultations: Consultation[] = [];

  history = signal<Observation[]>([]);
  comparison = signal<Comparison | null>(null);
  latest = signal<Observation | null>(null);
  showForm = signal(false);
  consultationId: number | null = null;
  form: MeasurementForm = emptyMeasurement();
  error = '';

  ngOnInit(): void {
    this.load();
  }

  historyNewestFirst(): Observation[] {
    return [...this.history()].reverse();
  }

  toggleForm(): void {
    this.showForm.update((v) => !v);
    this.error = '';
  }

  load(): void {
    this.service.history(this.patientId).subscribe({
      next: (h) => {
        this.history.set(h);
        this.latest.set(h.length ? h[h.length - 1] : null);
      },
      error: () => undefined,
    });
    this.service.compare(this.patientId).subscribe({ next: (c) => this.comparison.set(c), error: () => undefined });
  }

  save(): void {
    if (!this.consultationId) {
      return;
    }
    this.service.saveForConsultation(this.consultationId, this.form).subscribe({
      next: () => {
        this.form = emptyMeasurement();
        this.showForm.set(false);
        this.error = '';
        this.load();
      },
      error: (err) => {
        this.error =
          err.error?.message ||
          err.error?.detail ||
          (err.status === 409 ? 'Cette consultation est validée : utilisez la correction contrôlée.' : "Enregistrement impossible. Vérifiez les valeurs.");
      },
    });
  }
}

function emptyMeasurement(): MeasurementForm {
  return { weightKg: null, heightCm: null, systolic: null, diastolic: null, heartRate: null, glucoseMgDl: null };
}
