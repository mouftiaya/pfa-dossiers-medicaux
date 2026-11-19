import { DatePipe } from '@angular/common';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';

import { Patient } from '../patients/patient.model';
import { PatientService } from '../patients/patient.service';
import { AnalysisParameter, FLAG_LABELS, LabResult, ValueFlag, errorText, isAbnormal, rangeText } from './result.model';
import { ResultService } from './result.service';

interface Point {
  date: string;
  value: number;
  flag: ValueFlag;
}

/** One card of the dashboard: the latest value of a parameter, its trend and a small curve. */
interface Metric {
  parameter: AnalysisParameter;
  latest: Point;
  delta: number | null;
  trend: 'good' | 'bad' | 'neutral';
  spark: string;
  sparkLast: { x: number; y: number };
  count: number;
}

const SPARK_W = 130;
const SPARK_H = 38;

/** Doctor: results dashboard of one patient (validated results only for the values, pending ones listed apart). */
@Component({
  selector: 'app-results-dashboard',
  standalone: true,
  imports: [DatePipe, RouterLink],
  template: `
    <a class="back-link" [routerLink]="['/patients', patientId]">← Dossier du patient</a>

    <div class="toolbar">
      <div>
        <h2>Tableau de bord des analyses</h2>
        @if (patient(); as p) {
          <p class="muted" style="margin: 2px 0 0">{{ p.firstName }} {{ p.lastName }}</p>
        }
      </div>
      <span class="spacer"></span>
      <a [routerLink]="['/patients', patientId, 'results']">Tous les résultats</a>
      <a [routerLink]="['/patients', patientId, 'evolution']">Courbes détaillées</a>
    </div>

    @if (error) {
      <p class="error">{{ error }}</p>
    }

    <div class="stats">
      <div class="stat">
        <div class="label">Bilans validés</div>
        <div class="num">{{ validated().length }}</div>
      </div>
      <div class="stat">
        <div class="label">À valider</div>
        <div class="num">{{ pending().length }}</div>
      </div>
      <div class="stat">
        <div class="label">Dernier bilan</div>
        <div class="num" style="font-size: 20px">
          {{ lastResult() ? (lastResult()!.resultDate | date: 'dd/MM/yyyy') : '—' }}
        </div>
      </div>
      <div class="stat">
        <div class="label">Valeurs anormales (dernier bilan)</div>
        <div class="num">{{ abnormalCount() }}</div>
      </div>
    </div>

    @if (pending().length > 0) {
      <div class="alert warn">
        {{ pending().length }} résultat(s) en attente de validation :
        @for (r of pending(); track r.id; let last = $last) {
          <a [routerLink]="['/results', r.id]">{{ r.resultDate | date: 'dd/MM/yyyy' }}</a>{{ last ? '' : ', ' }}
        }
      </div>
    }

    <h2 class="section-title">Dernières valeurs</h2>
    @if (metrics().length === 0) {
      <div class="card empty">Aucun résultat validé pour le moment : le tableau de bord se remplira après validation.</div>
    } @else {
      <div class="dash-grid">
        @for (m of metrics(); track m.parameter.id) {
          <div class="metric" [class.abn]="isAbn(m.latest.flag)">
            <div class="metric-head">
              <span class="metric-name">{{ m.parameter.label }}</span>
              <span class="badge" [class.ok]="m.latest.flag === 'NORMAL'" [class.warn]="m.latest.flag === 'LOW' || m.latest.flag === 'HIGH'" [class.critical]="m.latest.flag.startsWith('CRITICAL') || m.latest.flag === 'INVALID'">
                {{ flagLabels[m.latest.flag] }}
              </span>
            </div>
            <div class="metric-value">{{ fmt(m.latest.value) }} <small>{{ m.parameter.unit }}</small></div>
            <div class="metric-ref muted">Référence : {{ range(m.parameter) }}</div>
            <div class="metric-foot">
              <svg class="spark" [attr.viewBox]="'0 0 ' + w + ' ' + h" [attr.width]="w" [attr.height]="h" role="img" aria-label="Évolution">
                @if (m.count > 1) {
                  <polyline [attr.points]="m.spark" />
                }
                <circle [attr.cx]="m.sparkLast.x" [attr.cy]="m.sparkLast.y" r="3.2" />
              </svg>
              <div class="metric-trend">
                @if (m.delta !== null) {
                  <span class="trend" [class]="'trend ' + m.trend">
                    {{ m.delta > 0 ? '▲' : m.delta < 0 ? '▼' : '=' }} {{ fmt(abs(m.delta)) }}
                  </span>
                } @else {
                  <span class="muted">1 seul bilan</span>
                }
                <span class="muted">{{ m.latest.date | date: 'dd/MM/yy' }}</span>
              </div>
            </div>
          </div>
        }
      </div>
    }

    <h2 class="section-title">Historique des bilans</h2>
    <div class="card">
      <table>
        <thead>
          <tr>
            <th>Date</th>
            <th>Statut</th>
            <th>Valeurs</th>
            <th>Anormales</th>
            <th></th>
          </tr>
        </thead>
        <tbody>
          @for (r of sorted(); track r.id) {
            <tr>
              <td>{{ r.resultDate | date: 'dd/MM/yyyy' }}</td>
              <td>
                <span class="badge" [class.ok]="r.status === 'VALIDATED'" [class.warn]="r.status !== 'VALIDATED'">
                  {{ r.status === 'VALIDATED' ? 'Validé' : 'À valider' }}
                </span>
              </td>
              <td>{{ r.values.length }}</td>
              <td>{{ abnormalIn(r) }}</td>
              <td class="actions"><a [routerLink]="['/results', r.id]">Ouvrir</a></td>
            </tr>
          } @empty {
            <tr>
              <td colspan="5" class="empty">Aucun résultat pour ce patient.</td>
            </tr>
          }
        </tbody>
      </table>
    </div>
  `,
})
export class ResultsDashboardComponent implements OnInit {
  private route = inject(ActivatedRoute);
  private resultService = inject(ResultService);
  private patientService = inject(PatientService);

  readonly flagLabels = FLAG_LABELS;
  readonly w = SPARK_W;
  readonly h = SPARK_H;

  patientId = Number(this.route.snapshot.paramMap.get('id'));
  patient = signal<Patient | null>(null);
  results = signal<LabResult[]>([]);
  error = '';

  /** Newest first. */
  readonly sorted = computed(() =>
    [...this.results()].sort((a, b) => b.resultDate.localeCompare(a.resultDate) || b.id - a.id),
  );
  readonly validated = computed(() => this.sorted().filter((r) => r.status === 'VALIDATED'));
  readonly pending = computed(() => this.sorted().filter((r) => r.status !== 'VALIDATED'));
  readonly lastResult = computed(() => this.validated()[0] ?? null);
  readonly abnormalCount = computed(() => {
    const last = this.lastResult();
    return last ? this.abnormalIn(last) : 0;
  });

  readonly metrics = computed<Metric[]>(() => {
    const byParam = new Map<number, { parameter: AnalysisParameter; points: Point[] }>();
    // oldest first so that the curve reads left to right
    for (const r of [...this.validated()].reverse()) {
      for (const v of r.values) {
        const entry = byParam.get(v.parameter.id) ?? { parameter: v.parameter, points: [] };
        entry.points.push({ date: r.resultDate, value: v.value, flag: v.flag });
        byParam.set(v.parameter.id, entry);
      }
    }
    const list: Metric[] = [];
    for (const { parameter, points } of byParam.values()) {
      const latest = points[points.length - 1];
      const previous = points.length > 1 ? points[points.length - 2] : null;
      const delta = previous ? Math.round((latest.value - previous.value) * 100) / 100 : null;
      const spark = this.sparkPoints(points.slice(-8));
      list.push({
        parameter,
        latest,
        delta,
        trend: previous ? this.trendOf(parameter, previous.value, latest.value) : 'neutral',
        spark: spark.polyline,
        sparkLast: spark.last,
        count: points.length,
      });
    }
    // HbA1c and fasting glucose first, then alphabetical
    const rank = (m: Metric) => (/hba1c/i.test(m.parameter.label) ? 0 : /glyc/i.test(m.parameter.label) ? 1 : 2);
    return list.sort((a, b) => rank(a) - rank(b) || a.parameter.label.localeCompare(b.parameter.label));
  });

  ngOnInit(): void {
    this.patientService.get(this.patientId).subscribe({ next: (p) => this.patient.set(p), error: () => undefined });
    this.resultService.list(this.patientId).subscribe({
      next: (list) => this.results.set(list),
      error: (err) => (this.error = errorText(err, 'Impossible de charger les résultats.')),
    });
  }

  isAbn(flag: ValueFlag): boolean {
    return isAbnormal(flag);
  }

  abnormalIn(r: LabResult): number {
    return r.values.filter((v) => isAbnormal(v.flag)).length;
  }

  range(p: AnalysisParameter): string {
    return rangeText(p);
  }

  abs(n: number): number {
    return Math.abs(n);
  }

  fmt(n: number): string {
    return String(Math.round(n * 100) / 100).replace('.', ',');
  }

  /** Moving toward the reference range is good, moving away is bad (no judgement without a range). */
  private trendOf(p: AnalysisParameter, before: number, after: number): 'good' | 'bad' | 'neutral' {
    if (p.refMin === null && p.refMax === null) {
      return 'neutral';
    }
    const distance = (v: number) =>
      p.refMax !== null && v > p.refMax ? v - p.refMax : p.refMin !== null && v < p.refMin ? p.refMin - v : 0;
    const d0 = distance(before);
    const d1 = distance(after);
    return d1 < d0 ? 'good' : d1 > d0 ? 'bad' : 'neutral';
  }

  private sparkPoints(points: Point[]): { polyline: string; last: { x: number; y: number } } {
    const pad = 5;
    const values = points.map((p) => p.value);
    const min = Math.min(...values);
    const max = Math.max(...values);
    const span = max - min || 1;
    const coords = points.map((p, i) => ({
      x: points.length === 1 ? SPARK_W / 2 : pad + (i * (SPARK_W - 2 * pad)) / (points.length - 1),
      y: SPARK_H - pad - ((p.value - min) / span) * (SPARK_H - 2 * pad),
    }));
    return { polyline: coords.map((c) => `${c.x.toFixed(1)},${c.y.toFixed(1)}`).join(' '), last: coords[coords.length - 1] };
  }
}
