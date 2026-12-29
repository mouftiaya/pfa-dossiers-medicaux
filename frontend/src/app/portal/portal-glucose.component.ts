import { DatePipe } from '@angular/common';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MyMeasurementsComponent } from '../observations/my-measurements.component';
import { DIABETES_LABELS, Patient } from '../patients/patient.model';
import { PatientService } from '../patients/patient.service';
import { ChartLine, ChartPoint, LineChartComponent } from '../shared/line-chart.component';
import {
  CONTEXT_LABELS,
  GLUCOSE_FLAG_LABELS,
  GlucoseFlag,
  MeasureContext,
  Measurement,
  PERIOD_LABELS,
  ImportResult,
  Period,
  Stats,
  flagClass,
  flagFor,
  fmt,
  localDate,
  localDateTimeInput,
  serverMessage,
} from '../glucose/glucose.model';
import { GlucoseService } from '../glucose/glucose.service';
import { IconComponent } from '../shared/icon.component';

interface MeasurementForm {
  value: number | null;
  measuredAt: string; // yyyy-MM-ddTHH:mm
  context: MeasureContext;
  note: string;
}

function emptyForm(): MeasurementForm {
  return { value: null, measuredAt: localDateTimeInput(), context: 'FASTING', note: '' };
}

/** Patient space: self-monitoring of blood glucose (mg/dL). */
@Component({
  selector: 'app-portal-glucose',
  standalone: true,
  imports: [IconComponent, FormsModule, DatePipe, LineChartComponent, MyMeasurementsComponent],
  template: `
    <div class="toolbar">
      <div>
        <h2>Bonjour{{ patient() ? ' ' + patient()!.firstName : '' }}</h2>
        <p class="muted" style="margin: 2px 0 0">
          Suivi de votre glycémie
          @if (patient(); as p) {
            @if (p.diabetesType) {
              · Diabète {{ diabetesLabels[p.diabetesType] }}
            }
          }
        </p>
      </div>
      <span class="spacer"></span>
      <button class="secondary" (click)="toggleImport()"><app-icon name="upload" />{{ showImport() ? 'Fermer' : 'Importer un fichier' }}</button>
      <button (click)="toggleForm()"><app-icon name="x" />{{ showForm() ? 'Annuler' : 'Ajouter une mesure' }}</button>
    </div>

    <app-my-measurements />

    @if (showImport()) {
      <div class="card">
        <h2>Importer des mesures depuis un fichier</h2>
        <p class="muted">
          Fichier CSV exporté de votre lecteur de glycémie ou de votre application (ou créé dans Excel). Une ligne par
          mesure : date, heure, valeur (mg/dL ou mmol/L), moment (facultatif), remarque (facultatif).
          Les mesures déjà enregistrées sont ignorées.
        </p>
        <div class="row-inline">
          <input type="file" accept=".csv,.txt,text/csv" (change)="onFile($event)" />
          <button type="button" [disabled]="!importFile || importBusy" (click)="runImport()"><app-icon name="upload" />
            {{ importBusy ? 'Import en cours…' : 'Importer' }}
          </button>
          <button type="button" class="secondary" (click)="downloadTemplate()"><app-icon name="download" />Télécharger un modèle</button>
        </div>
        @if (importError) {
          <p class="error">{{ importError }}</p>
        }
        @if (importResult(); as r) {
          <p class="alert info">
            {{ r.imported }} mesure(s) importée(s), {{ r.duplicates }} déjà présente(s), {{ r.rejected }} ligne(s) refusée(s).
          </p>
          @if (r.errors.length > 0) {
            <ul class="muted">
              @for (e of r.errors; track $index) {
                <li>{{ e }}</li>
              }
            </ul>
          }
        }
      </div>
    }

    @if (latest(); as l) {
      <div [class]="'status-banner ' + badgeClass(l.flag)">
        <div class="status-main">
          <div class="status-label">Dernière mesure · {{ l.measuredAt | date: 'dd/MM/yyyy HH:mm' }}</div>
          <div class="status-value">{{ fmt(l.value) }} <small>mg/dL</small></div>
        </div>
        <div class="status-text">
          <strong>{{ flagLabels[l.flag] }}</strong>
          <span>{{ flagMessage(l.flag) }}</span>
        </div>
      </div>
    } @else {
      <div class="status-banner empty-state">
        <div class="status-text">
          <strong>Aucune mesure pour le moment</strong>
          <span>Ajoutez votre première mesure pour suivre votre glycémie.</span>
        </div>
      </div>
    }

    @if (error) {
      <p class="error">{{ error }}</p>
    }
    @if (info) {
      <p class="alert info">{{ info }}</p>
    }

    @if (stats(); as s) {
      @if (!s.target.defined) {
        <p class="alert warn">
          Votre médecin n'a pas encore défini vos objectifs : les valeurs cibles affichées ci-dessous sont des valeurs
          par défaut, données à titre indicatif.
        </p>
      }
    }

    @if (showForm()) {
      <form class="card form-grid" (ngSubmit)="save()" #measureForm="ngForm">
        <div>
          <label for="value">Glycémie (mg/dL)</label>
          <input id="value" name="value" type="number" step="1" min="20" max="800" [(ngModel)]="form.value" required />
        </div>
        <div>
          <label for="measuredAt">Date et heure</label>
          <input id="measuredAt" name="measuredAt" type="datetime-local" [(ngModel)]="form.measuredAt" required />
        </div>
        <div>
          <label for="context">Moment de la mesure</label>
          <select id="context" name="context" [(ngModel)]="form.context">
            @for (c of contexts; track c.value) {
              <option [value]="c.value">{{ c.label }}</option>
            }
          </select>
        </div>
        <div>
          <label for="note">Remarque (facultatif)</label>
          <input id="note" name="note" maxlength="500" [(ngModel)]="form.note" />
        </div>
        @if (formError) {
          <p class="error full">{{ formError }}</p>
        }
        <div class="full">
          <button type="submit" [disabled]="busy || measureForm.invalid"><app-icon name="save" />
            {{ editingId() === null ? 'Enregistrer la mesure' : 'Enregistrer les modifications' }}
          </button>
        </div>
      </form>
    }

    <div class="card">
      <div class="row-inline">
        @for (p of periods; track p.value) {
          <button [class.secondary]="period() !== p.value" (click)="setPeriod(p.value)">{{ p.label }}</button>
        }
        <input type="date" name="date" [ngModel]="date()" (ngModelChange)="setDate($event)" [max]="today" />
        <button class="secondary" (click)="setDate(today)">Aujourd'hui</button>
      </div>
    </div>

    @if (stats(); as s) {
      <p class="muted">
        Période du {{ s.from | date: 'dd/MM/yyyy' }} au {{ s.to | date: 'dd/MM/yyyy' }}. Objectif :
        {{ fmt(s.target.targetMin) }} – {{ fmt(s.target.targetMax) }} mg/dL.
      </p>
      <div class="stats">
        <div class="stat"><div class="label">Mesures</div><div class="num">{{ s.count }}</div></div>
        <div class="stat"><div class="label">Moyenne (mg/dL)</div><div class="num">{{ fmt(s.average) }}</div></div>
        <div class="stat"><div class="label">Minimum</div><div class="num">{{ fmt(s.minimum) }}</div></div>
        <div class="stat"><div class="label">Maximum</div><div class="num">{{ fmt(s.maximum) }}</div></div>
        <div class="stat"><div class="label">Dans la cible</div><div class="num">{{ s.percentInTarget === null ? '—' : fmt(s.percentInTarget) + ' %' }}</div></div>
        <div class="stat"><div class="label">Mesures hautes</div><div class="num">{{ s.highCount }}</div></div>
        <div class="stat"><div class="label">Mesures basses</div><div class="num">{{ s.lowCount }}</div></div>
      </div>

      @if (dist(); as d) {
        <div class="card">
          <h3>Répartition de vos mesures sur la période</h3>
          <div class="dist" role="img" aria-label="Répartition des mesures">
            @if (d.low > 0) {
              <span class="seg low" [style.flex-grow]="d.low">{{ d.lowPct }} %</span>
            }
            @if (d.inTarget > 0) {
              <span class="seg ok" [style.flex-grow]="d.inTarget">{{ d.inTargetPct }} %</span>
            }
            @if (d.high > 0) {
              <span class="seg high" [style.flex-grow]="d.high">{{ d.highPct }} %</span>
            }
          </div>
          <p class="legend">
            <span><i class="dot-key LOW"></i> Basses : {{ d.low }}</span>
            <span><i class="dot-key NORMAL"></i> Dans la cible : {{ d.inTarget }}</span>
            <span><i class="dot-key HIGH"></i> Élevées : {{ d.high }}</span>
          </p>
        </div>
      }

      <div class="card">
        <h3>Évolution de votre glycémie</h3>
        <app-line-chart
          [points]="chartPoints()"
          [refMin]="s.target.targetMin"
          [refMax]="s.target.targetMax"
          [lines]="chartLines()"
          unit="mg/dL"
          emptyText="Aucune mesure sur cette période."
        />
        <p class="legend">
          <span><i class="dot-key NORMAL"></i> Dans la cible</span>
          <span><i class="dot-key HIGH"></i> Élevé</span>
          <span><i class="dot-key LOW"></i> Bas</span>
          <span><i class="dot-key CRITICAL_HIGH"></i> Critique</span>
          <span><i class="band-key"></i> Cible</span>
        </p>
      </div>
    }

    <div class="card">
      <table>
        <thead>
          <tr>
            <th>Date</th>
            <th>Valeur</th>
            <th>Moment</th>
            <th>Interprétation</th>
            <th>Remarque</th>
            <th></th>
          </tr>
        </thead>
        <tbody>
          @for (m of measurements(); track m.id) {
            <tr>
              <td>{{ m.measuredAt | date: 'dd/MM/yyyy HH:mm' }}</td>
              <td>
                <strong [class]="'flag ' + m.flag">{{ fmt(m.value) }}</strong> <span class="muted">mg/dL</span>
              </td>
              <td>{{ contextLabels[m.context] }}</td>
              <td>
                <span [class]="'badge ' + badgeClass(m.flag)">{{ flagLabels[m.flag] }}</span>
              </td>
              <td class="muted">{{ m.note || '' }}</td>
              <td class="actions">
                <button class="secondary sm" (click)="edit(m)"><app-icon name="pencil" />Modifier</button>
                <button class="danger sm" (click)="remove(m)"><app-icon name="trash" />Supprimer</button>
              </td>
            </tr>
          } @empty {
            <tr>
              <td colspan="6" class="muted">Aucune mesure sur cette période.</td>
            </tr>
          }
        </tbody>
      </table>
    </div>
  `,
})
export class PortalGlucoseComponent implements OnInit {
  private glucose = inject(GlucoseService);
  private patientService = inject(PatientService);

  readonly diabetesLabels = DIABETES_LABELS;
  readonly contextLabels = CONTEXT_LABELS;
  readonly flagLabels = GLUCOSE_FLAG_LABELS;
  readonly badgeClass = flagClass;
  readonly fmt = fmt;
  readonly today = localDate();
  readonly contexts = (Object.keys(CONTEXT_LABELS) as MeasureContext[]).map((value) => ({
    value,
    label: CONTEXT_LABELS[value],
  }));
  readonly periods = (Object.keys(PERIOD_LABELS) as Period[]).map((value) => ({
    value,
    label: PERIOD_LABELS[value],
  }));

  period = signal<Period>('DAY');
  date = signal(localDate());
  stats = signal<Stats | null>(null);
  measurements = signal<Measurement[]>([]);
  patient = signal<Patient | null>(null);
  latest = signal<Measurement | null>(null);
  showForm = signal(false);
  showImport = signal(false);
  importFile: File | null = null;
  importBusy = false;
  importError = '';
  importResult = signal<ImportResult | null>(null);
  editingId = signal<number | null>(null);
  form: MeasurementForm = emptyForm();
  error = '';
  info = '';
  formError = '';
  busy = false;

  /** Share of low / in-target / high measurements of the selected period (for the colour bar). */
  readonly dist = computed(() => {
    const s = this.stats();
    if (!s || s.count === 0) {
      return null;
    }
    const low = Math.min(s.lowCount, s.count);
    const high = Math.min(s.highCount, s.count - low);
    const inTarget = s.count - low - high;
    const pct = (n: number) => Math.round((100 * n) / s.count);
    return { low, high, inTarget, lowPct: pct(low), highPct: pct(high), inTargetPct: pct(inTarget) };
  });

  readonly chartPoints = computed<ChartPoint[]>(() => {
    const s = this.stats();
    if (!s) {
      return [];
    }
    const daily = s.period !== 'DAY';
    return s.points.map((p) => ({
      date: daily ? p.at.slice(0, 10) : p.at,
      value: p.average,
      flag: flagFor(p.average, s.target),
    }));
  });

  readonly chartLines = computed<ChartLine[]>(() => {
    const t = this.stats()?.target;
    if (!t) {
      return [];
    }
    return [
      { value: t.highThreshold, label: `Seuil haut ${t.highThreshold}`, kind: 'warn' },
      { value: t.lowThreshold, label: `Seuil bas ${t.lowThreshold}`, kind: 'warn' },
      { value: t.criticalHigh, label: `Critique ${t.criticalHigh}`, kind: 'crit' },
      { value: t.criticalLow, label: `Critique ${t.criticalLow}`, kind: 'crit' },
    ];
  });

  ngOnInit(): void {
    this.patientService.me().subscribe({ next: (p) => this.patient.set(p), error: () => undefined });
    this.load();
  }

  /** Plain-language reading of a measurement for the patient (no alarming wording). */
  flagMessage(flag: GlucoseFlag): string {
    switch (flag) {
      case 'IN_TARGET':
        return 'Votre glycémie est dans la norme fixée pour vous.';
      case 'OUT_OF_TARGET':
        return "Légèrement en dehors de votre cible. Surveillez les prochaines mesures.";
      case 'LOW':
        return 'Votre glycémie est basse. Resucrez-vous si besoin et refaites une mesure plus tard.';
      case 'HIGH':
        return 'Votre glycémie est élevée. Buvez de l\'eau et refaites une mesure plus tard.';
      default:
        return "Valeur très éloignée de la norme. En cas de malaise, contactez le cabinet ou les urgences.";
    }
  }

  private loadLatest(): void {
    const from = new Date();
    from.setDate(from.getDate() - 90);
    this.glucose.measurements(localDate(from)).subscribe({
      next: (list) => this.latest.set(list.length > 0 ? list[0] : null),
      error: () => undefined,
    });
  }

  load(): void {
    this.loadLatest();
    this.glucose.stats(this.period(), this.date()).subscribe({
      next: (s) => {
        this.stats.set(s);
        this.glucose.measurements(s.from, s.to).subscribe({
          next: (list) => this.measurements.set(list),
          error: (err) => (this.error = serverMessage(err, 'Impossible de charger vos mesures.')),
        });
      },
      error: (err) => (this.error = serverMessage(err, 'Impossible de charger vos statistiques.')),
    });
  }

  setPeriod(period: Period): void {
    this.period.set(period);
    this.load();
  }

  setDate(date: string): void {
    if (!date) {
      return;
    }
    this.date.set(date);
    this.load();
  }

  toggleImport(): void {
    this.showImport.set(!this.showImport());
    this.importResult.set(null);
    this.importError = '';
  }

  onFile(event: Event): void {
    const input = event.target as HTMLInputElement;
    this.importFile = input.files && input.files.length > 0 ? input.files[0] : null;
    this.importResult.set(null);
    this.importError = '';
  }

  runImport(): void {
    if (!this.importFile) {
      return;
    }
    this.importBusy = true;
    this.importError = '';
    this.glucose.importCsv(this.importFile).subscribe({
      next: (r) => {
        this.importBusy = false;
        this.importResult.set(r);
        this.load();
      },
      error: (err) => {
        this.importBusy = false;
        this.importError = err.error?.message || "L'import a échoué. Vérifiez le fichier (CSV, 1 Mo maximum).";
      },
    });
  }

  /** A small example file the patient can fill in (opens in Excel). */
  downloadTemplate(): void {
    const csv =
      'Date;Heure;Glycémie (mg/dL);Moment;Remarque\r\n' +
      '13/11/2026;07:30;112;A jeun;\r\n' +
      '13/11/2026;12:15;128;Avant repas;\r\n' +
      '13/11/2026;14:10;165;Après repas;\r\n' +
      '13/11/2026;22:00;118;Au coucher;\r\n';
    const url = URL.createObjectURL(new Blob(['\uFEFF' + csv], { type: 'text/csv;charset=utf-8' }));
    const link = document.createElement('a');
    link.href = url;
    link.download = 'modele-mesures-glycemie.csv';
    link.click();
    URL.revokeObjectURL(url);
  }

  toggleForm(): void {
    if (this.showForm()) {
      this.closeForm();
    } else {
      this.form = emptyForm();
      this.editingId.set(null);
      this.formError = '';
      this.showForm.set(true);
    }
  }

  private closeForm(): void {
    this.showForm.set(false);
    this.editingId.set(null);
    this.form = emptyForm();
    this.formError = '';
  }

  edit(m: Measurement): void {
    this.form = {
      value: m.value,
      measuredAt: m.measuredAt.slice(0, 16),
      context: m.context,
      note: m.note ?? '',
    };
    this.editingId.set(m.id);
    this.formError = '';
    this.info = '';
    this.showForm.set(true);
    window.scrollTo({ top: 0, behavior: 'smooth' });
  }

  save(): void {
    const value = this.form.value;
    if (value === null || !Number.isFinite(value) || value < 20 || value > 800) {
      this.formError = 'La glycémie doit être comprise entre 20 et 800 mg/dL.';
      return;
    }
    if (!this.form.measuredAt) {
      this.formError = 'Indiquez la date et l\'heure de la mesure.';
      return;
    }
    const when = new Date(this.form.measuredAt);
    if (when.getTime() > Date.now() + 5 * 60_000) {
      this.formError = 'La date de la mesure ne peut pas être dans le futur.';
      return;
    }
    const request = {
      value,
      measuredAt: this.form.measuredAt.length === 16 ? `${this.form.measuredAt}:00` : this.form.measuredAt,
      context: this.form.context,
      note: this.form.note.trim() ? this.form.note.trim() : null,
    };
    const id = this.editingId();
    this.busy = true;
    this.formError = '';
    const call = id === null ? this.glucose.add(request) : this.glucose.update(id, request);
    call.subscribe({
      next: () => {
        this.busy = false;
        this.info = id === null ? 'Mesure enregistrée.' : 'Mesure modifiée.';
        // show the period that contains the measurement
        this.date.set(request.measuredAt.slice(0, 10));
        this.closeForm();
        this.load();
      },
      error: (err) => {
        this.busy = false;
        this.formError = serverMessage(err, "Enregistrement impossible. Vérifiez les champs.");
      },
    });
  }

  remove(m: Measurement): void {
    if (!confirm('Supprimer cette mesure ?')) {
      return;
    }
    this.glucose.delete(m.id).subscribe({
      next: () => {
        this.info = 'Mesure supprimée.';
        this.load();
      },
      error: (err) => (this.error = serverMessage(err, 'Suppression impossible.')),
    });
  }
}
