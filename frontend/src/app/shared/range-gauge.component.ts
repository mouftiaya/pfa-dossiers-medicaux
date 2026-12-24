import { Component, Input } from '@angular/core';

import { fmtNumber } from '../results/result.model';

export type GaugeState = 'ok' | 'warn' | 'critical';

/**
 * A horizontal gauge: the green zone is the interval that applies (therapeutic target or laboratory reference), the
 * marker shows where the value is. Green = acceptable, yellow = to examine, red = critical or impossible.
 */
@Component({
  selector: 'app-range-gauge',
  standalone: true,
  template: `
    @if (geo(); as g) {
      <div class="gauge" role="img" [attr.aria-label]="ariaLabel()">
        <div class="gauge-badge-wrap" [style.left.%]="g.marker">
          <span [class]="'gauge-badge ' + state">{{ text(value) }}<small>{{ unit }}</small></span>
        </div>
        <div class="gauge-track" [style.background]="g.gradient">
          <span [class]="'gauge-dot ' + state" [style.left.%]="g.marker"></span>
        </div>
        <div class="gauge-scale">
          @if (min !== null) {
            <span [style.left.%]="g.minPos">{{ text(min) }}</span>
          }
          @if (max !== null) {
            <span [style.left.%]="g.maxPos">{{ text(max) }}</span>
          }
        </div>
      </div>
    }
  `,
})
export class RangeGaugeComponent {
  @Input() value = 0;
  @Input() min: number | null = null;
  @Input() max: number | null = null;
  @Input() unit = '';
  @Input() state: GaugeState = 'ok';

  text = fmtNumber;

  ariaLabel(): string {
    const zone =
      this.min !== null && this.max !== null
        ? `entre ${fmtNumber(this.min)} et ${fmtNumber(this.max)}`
        : this.max !== null
          ? `jusqu'à ${fmtNumber(this.max)}`
          : `à partir de ${fmtNumber(this.min as number)}`;
    return `Valeur ${fmtNumber(this.value)} ${this.unit}, zone acceptable ${zone} ${this.unit}`;
  }

  geo(): { marker: number; minPos: number; maxPos: number; gradient: string } | null {
    const { min, max, value } = this;
    let lo: number;
    let hi: number;
    if (min !== null && max !== null) {
      const span = max - min;
      lo = Math.max(0, min - span * 0.6);
      hi = max + span * 0.6;
    } else if (max !== null) {
      lo = 0;
      hi = max * 1.6;
    } else if (min !== null) {
      lo = Math.max(0, min * 0.4);
      hi = min * 1.6;
    } else {
      return null;
    }
    // the scale always contains the value, so the marker is never stuck on the border
    lo = Math.min(lo, value * 0.9);
    hi = Math.max(hi, value * 1.08);
    const pos = (v: number) => Math.min(100, Math.max(0, ((v - lo) / (hi - lo)) * 100));
    const a = min !== null ? pos(min) : 0;
    const b = max !== null ? pos(max) : 100;
    return {
      marker: Math.min(97, Math.max(3, pos(value))),
      minPos: a,
      maxPos: b,
      gradient: `linear-gradient(90deg, var(--gauge-edge) 0 ${a}%, var(--gauge-ok) ${a}% ${b}%, var(--gauge-edge) ${b}% 100%)`,
    };
  }
}
