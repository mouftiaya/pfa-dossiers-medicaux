import { Component, Input } from '@angular/core';

import {
  FLAG_LABELS,
  Interpretation,
  Interval,
  RESULT_STATUS_LABELS,
  ValueFlag,
  intervalText,
  originText,
  statusBadge,
} from './result.model';

/**
 * Classification of one value. The notions are shown side by side and never mixed: a value outside the healthy
 * reference interval can be inside the therapeutic target of a patient with diabetes (and then is NOT an error),
 * a critical value is a medical alert (not a typing error), an impossible value is a technical problem.
 * The doctor reads this and decides.
 */
@Component({
  selector: 'app-interpretation',
  standalone: true,
  template: `
    @if (value; as i) {
      <div class="interp">
        @if (i.technicalStatus; as t) {
          <span class="badge danger">{{ labels[t] }}</span>
        } @else {
          @if (i.critical) {
            <span class="badge critical">
              {{ labels.CRITICAL_VALUE }} ({{ i.criticalSide === 'LOW' ? 'basse' : 'haute' }})
            </span>
          }
          @if (i.requiresVerification && !i.critical) {
            <span class="badge warn">{{ labels.REQUIRES_VERIFICATION }}</span>
          }
          @if (i.targetStatus && i.targetStatus !== 'NO_APPLICABLE_TARGET') {
            <span class="badge" [class]="'badge ' + badge(i.targetStatus)">
              {{ labels[i.targetStatus] }}{{ side(i.targetSide) }}
            </span>
          }
          @if (i.referenceStatus; as r) {
            <span class="badge" [class]="'badge ' + badge(r, i.targetStatus === 'WITHIN_CLINICAL_TARGET')">
              {{ labels[r] }}{{ side(i.referenceSide) }}
            </span>
          }
          @if (!i.referenceStatus && i.targetStatus === 'NO_APPLICABLE_TARGET') {
            <span class="badge info">{{ labels.NO_APPLICABLE_TARGET }}</span>
          }
        }
        @if (showMessages) {
          @for (m of i.messages; track m) {
            <small class="interp-note">{{ m }}</small>
          }
        }
      </div>
    } @else {
      <span [class]="'badge ' + (flag === 'NORMAL' ? 'ok' : flag === 'INVALID' || flag.startsWith('CRITICAL') ? 'critical' : 'warn')">
        {{ flagLabels[flag] }}
      </span>
    }
  `,
})
export class InterpretationComponent {
  @Input() value: Interpretation | null | undefined = null;
  /** Used only for an answer of the API that has no interpretation (old server). */
  @Input() flag: ValueFlag = 'NORMAL';
  @Input() showMessages = true;

  readonly labels = RESULT_STATUS_LABELS;
  readonly flagLabels = FLAG_LABELS;

  badge = statusBadge;

  side(side: 'LOW' | 'HIGH' | null): string {
    return side === 'LOW' ? ' (bas)' : side === 'HIGH' ? ' (élevé)' : '';
  }
}

/** One interval (laboratory reference or therapeutic target) with its source, to show it is traceable. */
@Component({
  selector: 'app-interval',
  standalone: true,
  template: `
    @if (interval; as iv) {
      <strong>{{ text(iv) }}</strong>
      <small class="interval-src">
        {{ origin(iv.origin) }}
        @if (iv.origin === 'GUIDELINE' || iv.origin === 'CATALOGUE') {
          @if (iv.label) { · {{ iv.label }} }
          @if (iv.source) { · {{ iv.source }} }
          @if (iv.version) { ({{ iv.version }}) }
          @if (!iv.clinicianReviewed) { <span class="badge warn small">à valider par le médecin</span> }
        } @else if (iv.origin === 'INDIVIDUAL' && iv.label) {
          · « {{ iv.label }} »
        }
      </small>
    } @else {
      <span class="muted">{{ empty }}</span>
    }
  `,
})
export class IntervalComponent {
  @Input() interval: Interval | null | undefined = null;
  @Input() unit = '';
  @Input() empty = '—';

  origin = originText;

  text(iv: Interval): string {
    return intervalText(iv, this.unit);
  }
}
