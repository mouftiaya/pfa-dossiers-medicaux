import { DatePipe } from '@angular/common';
import { Component, Input, OnInit, computed, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';

import { Patient } from '../patients/patient.model';
import { PatientService } from '../patients/patient.service';
import { RangeGaugeComponent, GaugeState } from '../shared/range-gauge.component';
import { InterpretationComponent } from './interpretation.component';
import {
  AnalysisParameter,
  Interpretation,
  LabResult,
  LabValue,
  ValueFlag,
  errorText,
  intervalText,
  needsAttention,
} from './result.model';
import { ResultService } from './result.service';
import { IconComponent } from '../shared/icon.component';

interface Point {
  date: string;
  value: number;
  flag: ValueFlag;
  interpretation: Interpretation | null;
  attention: boolean;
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
  /** The zone drawn green on the gauge: the target when there is one, else the laboratory reference. */
  gauge: { min: number | null; max: number | null; state: GaugeState; kind: string };
}

const SPARK_W = 130;
const SPARK_H = 38;

/** Doctor: results dashboard of one patient (validated results only for the values, pending ones listed apart). */
@Component({
  selector: 'app-results-dashboard',
  standalone: true,
  imports: [IconComponent, DatePipe, RouterLink, InterpretationComponent, RangeGaugeComponent],
  template: `
    @if (!embedded) {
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
        <a [routerLink]="['/patients', patientId, 'targets']">Objectifs individuels</a>
      </div>
    }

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
        <div class="label">Valeurs à examiner (dernier bilan)</div>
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

    <div class="search-bar">
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><circle cx="11" cy="11" r="7" /><path d="M20 20l-3.5-3.5" /></svg>
      <input type="search" placeholder="Rechercher un résultat (glycémie, HbA1c, créatinine…)" aria-label="Rechercher un résultat" [value]="query()" (input)="query.set($any($event.target).value)" />
      <div class="seg-switch" role="tablist" aria-label="Filtre">
        <button type="button" [class.active]="!onlyAttention()" (click)="onlyAttention.set(false)">Tout</button>
        <button type="button" [class.active]="onlyAttention()" (click)="onlyAttention.set(true)">À examiner</button>
      </div>
    </div>

    @if (metrics().length === 0) {
      <div class="card empty">Aucun résultat validé pour le moment : le tableau de bord se remplira après validation.</div>
    } @else if (shown().length === 0) {
      <div class="card empty">Aucun résultat ne correspond à la recherche.</div>
    } @else {
      <div class="dash-grid">
        @for (m of shown(); track m.parameter.id) {
          <div class="metric" [class.abn]="m.latest.attention">
            <div class="metric-head">
              <span class="metric-name">{{ m.parameter.label }}</span>
              <span class="muted metric-date">{{ m.latest.date | date: 'dd/MM/yy' }}</span>
            </div>
            <div class="metric-range muted">{{ m.gauge.kind === 'cible thérapeutique' ? 'Cible' : 'Référence' }} : {{ gaugeText(m) }}</div>
            <app-range-gauge [value]="m.latest.value" [min]="m.gauge.min" [max]="m.gauge.max" [unit]="m.parameter.unit" [state]="m.gauge.state" />
            <app-interpretation [value]="m.latest.interpretation" [flag]="m.latest.flag" [showMessages]="false" />
            <div class="metric-ref muted">
              Référence du laboratoire : {{ refText(m) }}<br />
              Cible thérapeutique : {{ targetText(m) }}
            </div>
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
            <th>À examiner</th>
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
              <td class="actions"><a class="btn secondary sm" [routerLink]="['/results', r.id]"><app-icon name="eye" />Ouvrir</a></td>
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

  readonly w = SPARK_W;
  readonly h = SPARK_H;

  /** true when the component is shown inside the page of the two dashboards (no own title). */
  @Input() embedded = false;

  patientId = Number(this.route.snapshot.paramMap.get('id'));
  patient = signal<Patient | null>(null);
  query = signal('');
  onlyAttention = signal(false);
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
        entry.points.push({
          date: r.resultDate,
          value: v.value,
          flag: v.flag,
          interpretation: v.interpretation,
          attention: needsAttention(v),
        });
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
        trend: previous ? this.trendOf(latest.interpretation, previous.value, latest.value) : 'neutral',
        spark: spark.polyline,
        sparkLast: spark.last,
        count: points.length,
        gauge: this.gaugeOf(parameter, latest),
      });
    }
    // HbA1c and fasting glucose first, then alphabetical
    const rank = (m: Metric) => (/hba1c/i.test(m.parameter.label) ? 0 : /glyc/i.test(m.parameter.label) ? 1 : 2);
    return list.sort((a, b) => rank(a) - rank(b) || a.parameter.label.localeCompare(b.parameter.label));
  });

  /** The cards that match the search box and the filter. */
  readonly shown = computed(() => {
    const q = this.query().trim().toLowerCase();
    return this.metrics().filter(
      (m) => (!q || m.parameter.label.toLowerCase().includes(q)) && (!this.onlyAttention() || m.latest.attention),
    );
  });

  ngOnInit(): void {
    this.patientService.get(this.patientId).subscribe({ next: (p) => this.patient.set(p), error: () => undefined });
    this.resultService.list(this.patientId).subscribe({
      next: (list) => this.results.set(list),
      error: (err) => (this.error = errorText(err, 'Impossible de charger les résultats.')),
    });
  }

  abnormalIn(r: LabResult): number {
    return r.values.filter((v: LabValue) => needsAttention(v)).length;
  }

  refText(m: Metric): string {
    const iv = m.latest.interpretation?.reference;
    return iv ? intervalText(iv, m.parameter.unit) : 'non disponible';
  }

  targetText(m: Metric): string {
    const iv = m.latest.interpretation?.target;
    return iv ? intervalText(iv, m.parameter.unit) : 'aucune (comparé à la référence)';
  }

  gaugeText(m: Metric): string {
    return intervalText({ min: m.gauge.min, max: m.gauge.max }, m.parameter.unit);
  }

  /** Green = acceptable (inside the target, or the reference when there is no target), yellow = to examine, red = critical. */
  private gaugeOf(p: AnalysisParameter, pt: Point): Metric['gauge'] {
    const i = pt.interpretation;
    const iv = i?.target ?? i?.reference ?? { min: p.refMin, max: p.refMax };
    let state: GaugeState = 'ok';
    if (i) {
      state = i.technicalStatus || i.critical ? 'critical' : pt.attention ? 'warn' : 'ok';
    } else if (pt.flag !== 'NORMAL') {
      state = pt.flag === 'INVALID' || pt.flag.startsWith('CRITICAL') ? 'critical' : 'warn';
    }
    return { min: iv.min, max: iv.max, state, kind: i?.target ? 'cible thérapeutique' : 'référence du laboratoire' };
  }

  abs(n: number): number {
    return Math.abs(n);
  }

  fmt(n: number): string {
    return String(Math.round(n * 100) / 100).replace('.', ',');
  }

  /**
   * Moving toward the therapeutic target (or, when the parameter has none, the reference interval) is good, moving
   * away is bad. No judgement without an interval.
   */
  private trendOf(i: Interpretation | null, before: number, after: number): 'good' | 'bad' | 'neutral' {
    const iv = i?.target ?? i?.reference;
    if (!iv || (iv.min === null && iv.max === null)) {
      return 'neutral';
    }
    const distance = (v: number) =>
      iv.max !== null && v > iv.max ? v - iv.max : iv.min !== null && v < iv.min ? iv.min - v : 0;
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
