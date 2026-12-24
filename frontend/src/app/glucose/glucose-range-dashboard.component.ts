import { DatePipe } from '@angular/common';
import { Component, Input, OnInit, inject, signal } from '@angular/core';

import { RangeBucket, RangePeriod, RangeReport, serverMessage } from './glucose.model';
import { GlucoseService } from './glucose.service';

const PERIODS: { key: RangePeriod; label: string; count: number; unit: string }[] = [
  { key: 'MONTH', label: 'Par mois', count: 6, unit: '6 derniers mois' },
  { key: 'FORTNIGHT', label: 'Par quinzaine', count: 8, unit: '8 dernières quinzaines' },
  { key: 'WEEK', label: 'Par semaine', count: 12, unit: '12 dernières semaines' },
];

function parseDay(iso: string): Date {
  const [y, m, d] = iso.split('-').map(Number);
  return new Date(y, m - 1, d);
}

/**
 * Doctor: how the glycemia of the patient was, period by period, as shares of measurements:
 * below the target (orange), in the target (green), above the target (red).
 * PRIVACY: no glucose value, average, minimum or maximum is ever shown (cahier des charges); a period with too few
 * measurements is shown as "not enough data" because a percentage of two readings would reveal them.
 */
@Component({
  selector: 'app-glucose-range-dashboard',
  standalone: true,
  imports: [DatePipe],
  template: `
    <div class="range-toolbar">
      <div class="seg-switch" role="tablist" aria-label="Découpage des périodes">
        @for (p of periods; track p.key) {
          <button type="button" role="tab" [class.active]="period() === p.key" [attr.aria-selected]="period() === p.key" (click)="select(p.key)">
            {{ p.label }}
          </button>
        }
      </div>
      <span class="muted">{{ current().unit }}</span>
    </div>

    @if (error) {
      <p class="error">{{ error }}</p>
    }

    @if (report(); as r) {
      <div class="range-legend">
        <span><i class="dot low"></i> Sous la cible</span>
        <span><i class="dot ok"></i> Dans la cible</span>
        <span><i class="dot high"></i> Au-dessus de la cible</span>
        <span class="muted">· Cible du patient : {{ r.targetMin }} – {{ r.targetMax }} mg/dL</span>
      </div>

      <div class="range-hero">
        <div class="range-hero-main">
          <div class="label">Sur toute la période affichée</div>
          @if (r.overall.sufficient) {
            <div class="rbar big" role="img" [attr.aria-label]="ariaOf(r.overall)">
              @if (r.overall.percentBelow) {
                <span class="seg low" [style.width.%]="r.overall.percentBelow">{{ r.overall.percentBelow >= 9 ? r.overall.percentBelow + ' %' : '' }}</span>
              }
              @if (r.overall.percentInRange) {
                <span class="seg ok" [style.width.%]="r.overall.percentInRange">{{ r.overall.percentInRange >= 9 ? r.overall.percentInRange + ' %' : '' }}</span>
              }
              @if (r.overall.percentAbove) {
                <span class="seg high" [style.width.%]="r.overall.percentAbove">{{ r.overall.percentAbove >= 9 ? r.overall.percentAbove + ' %' : '' }}</span>
              }
            </div>
            <div class="range-figures">
              <div class="fig low"><strong>{{ r.overall.percentBelow }} %</strong><span>sous la cible</span></div>
              <div class="fig ok"><strong>{{ r.overall.percentInRange }} %</strong><span>dans la cible</span></div>
              <div class="fig high"><strong>{{ r.overall.percentAbove }} %</strong><span>au-dessus</span></div>
            </div>
          } @else {
            <p class="muted">
              Pas assez de mesures sur la période affichée
              ({{ r.overall.count }}, minimum {{ r.minReadings }}) : aucun pourcentage n'est affiché.
            </p>
          }
        </div>
        <div class="range-hero-side">
          @if (change(); as c) {
            <div class="label">Dans la cible, par rapport à la période précédente</div>
            <div [class]="'change ' + (c.points > 0 ? 'up' : c.points < 0 ? 'down' : 'flat')">
              {{ c.points > 0 ? '▲ +' : c.points < 0 ? '▼ ' : '= ' }}{{ c.points }} points
            </div>
          }
          <div class="label" style="margin-top: 10px">Dernière mesure du patient</div>
          <div>
            @if (r.lastMeasurementAt) {
              {{ r.lastMeasurementAt | date: 'dd/MM/yyyy' }}
            } @else {
              aucune
            }
          </div>
        </div>
      </div>

      <div class="range-rows">
        @for (b of newestFirst(r); track b.from; let first = $first) {
          <div class="range-row">
            <div class="range-name">
              <strong>{{ label(r.period, b) }}</strong>
              @if (first) {
                <span class="badge info small">en cours</span>
              }
            </div>
            @if (b.sufficient) {
              <div class="rbar" role="img" [attr.aria-label]="ariaOf(b)">
                @if (b.percentBelow) {
                  <span class="seg low" [style.width.%]="b.percentBelow">{{ b.percentBelow >= 9 ? b.percentBelow + ' %' : '' }}</span>
                }
                @if (b.percentInRange) {
                  <span class="seg ok" [style.width.%]="b.percentInRange">{{ b.percentInRange >= 9 ? b.percentInRange + ' %' : '' }}</span>
                }
                @if (b.percentAbove) {
                  <span class="seg high" [style.width.%]="b.percentAbove">{{ b.percentAbove >= 9 ? b.percentAbove + ' %' : '' }}</span>
                }
              </div>
            } @else {
              <div class="rbar empty">
                {{ b.count === 0 ? 'Aucune mesure' : 'Données insuffisantes (' + b.count + ' mesure' + (b.count > 1 ? 's' : '') + ')' }}
              </div>
            }
            <div class="range-meta">
              @if (b.sufficient) {
                <span class="muted">{{ b.count }} mesures · {{ b.daysWithData }} jours</span>
              }
              @if (b.severeLow) {
                <span class="badge warn small">Hypoglycémie sévère</span>
              }
              @if (b.severeHigh) {
                <span class="badge danger small">Hyperglycémie sévère</span>
              }
            </div>
          </div>
        }
      </div>

      <p class="muted range-note">
        Seuls des pourcentages sont affichés : les valeurs mesurées par le patient restent dans son espace. Une période de
        moins de {{ r.minReadings }} mesures n'est pas détaillée. Ce tableau est un indicateur : la décision médicale reste la vôtre.
      </p>
    } @else if (!error) {
      <p class="muted">Chargement…</p>
    }
  `,
})
export class GlucoseRangeDashboardComponent implements OnInit {
  private glucose = inject(GlucoseService);

  @Input({ required: true }) patientId!: number;

  readonly periods = PERIODS;
  period = signal<RangePeriod>('MONTH');
  report = signal<RangeReport | null>(null);
  error = '';

  current(): { key: RangePeriod; label: string; count: number; unit: string } {
    return PERIODS.find((p) => p.key === this.period()) ?? PERIODS[0];
  }

  ngOnInit(): void {
    this.load();
  }

  select(period: RangePeriod): void {
    if (period !== this.period()) {
      this.period.set(period);
      this.load();
    }
  }

  load(): void {
    this.error = '';
    this.report.set(null);
    this.glucose.rangeReport(this.patientId, this.period(), this.current().count).subscribe({
      next: (r) => this.report.set(r),
      error: (err) => (this.error = serverMessage(err, 'Impossible de charger le suivi glycémique.')),
    });
  }

  newestFirst(r: RangeReport): RangeBucket[] {
    return [...r.buckets].reverse();
  }

  /** "novembre 2026" for a month, "03/11 – 16/11" for a fortnight or a week. */
  label(period: RangePeriod, b: RangeBucket): string {
    const from = parseDay(b.from);
    if (period === 'MONTH') {
      const name = from.toLocaleDateString('fr-FR', { month: 'long', year: 'numeric' });
      return name.charAt(0).toUpperCase() + name.slice(1);
    }
    const f = (d: Date) => d.toLocaleDateString('fr-FR', { day: '2-digit', month: '2-digit' });
    return `${f(from)} – ${f(parseDay(b.to))}`;
  }

  ariaOf(b: RangeBucket): string {
    return `${b.percentBelow} % sous la cible, ${b.percentInRange} % dans la cible, ${b.percentAbove} % au-dessus de la cible`;
  }

  /** Change of the share "in target" between the two latest periods that have enough data. */
  change(): { points: number } | null {
    const r = this.report();
    if (!r) {
      return null;
    }
    const ok = r.buckets.filter((b) => b.sufficient && b.percentInRange !== null);
    if (ok.length < 2) {
      return null;
    }
    const last = ok[ok.length - 1].percentInRange as number;
    const before = ok[ok.length - 2].percentInRange as number;
    return { points: last - before };
  }
}
