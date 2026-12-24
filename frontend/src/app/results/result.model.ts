export type ValueFlag = 'NORMAL' | 'LOW' | 'HIGH' | 'CRITICAL_LOW' | 'CRITICAL_HIGH' | 'INVALID';
export type ReviewStatus = 'PENDING_REVIEW' | 'VALIDATED';
export type EntryMode = 'MANUAL' | 'AI_EXTRACTED';

export interface AnalysisParameter {
  id: number;
  code: string;
  label: string;
  unit: string;
  refMin: number | null;
  refMax: number | null;
  /** Physiological limits and critical thresholds; null when the API does not provide them. */
  validMin?: number | null;
  validMax?: number | null;
  criticalLow?: number | null;
  criticalHigh?: number | null;
  /** Where the possible-range and critical limits come from. */
  limitsSource?: string | null;
  /** The catalogue unit first, then the other accepted units (converted by the server). */
  supportedUnits?: string[];
}

/** Same names as the backend enum ResultStatus: one vocabulary everywhere. */
export type ResultStatus =
  | 'WITHIN_REFERENCE_RANGE'
  | 'OUTSIDE_REFERENCE_RANGE'
  | 'WITHIN_CLINICAL_TARGET'
  | 'OUTSIDE_CLINICAL_TARGET'
  | 'CRITICAL_VALUE'
  | 'REQUIRES_VERIFICATION'
  | 'INVALID_FORMAT'
  | 'UNIT_MISMATCH'
  | 'NO_APPLICABLE_TARGET';

export type Side = 'LOW' | 'HIGH';

/** An interval with where it comes from: LAB_REPORT, CATALOGUE, GUIDELINE, INDIVIDUAL... */
export interface Interval {
  min: number | null;
  max: number | null;
  origin: string;
  label: string | null;
  source: string | null;
  version: string | null;
  clinicianReviewed: boolean;
}

/** The four notions kept apart: laboratory reference, therapeutic target, critical limits, technical validity. */
export interface Interpretation {
  status: ResultStatus;
  technicalStatus: ResultStatus | null;
  referenceStatus: ResultStatus | null;
  referenceSide: Side | null;
  targetStatus: ResultStatus | null;
  targetSide: Side | null;
  critical: boolean;
  criticalSide: Side | null;
  requiresVerification: boolean;
  messages: string[];
  reference: Interval | null;
  target: Interval | null;
  criticalLimits: Interval | null;
  flag: ValueFlag;
}

export interface PatientContext {
  age: number | null;
  sex: string | null;
  diabetesType: string | null;
  pregnant: boolean | null;
  available: boolean;
}

export interface LabValue {
  id: number;
  parameter: AnalysisParameter;
  value: number;
  /** Compatibility flag (graphs, AI): follows the therapeutic target when there is one, else the reference interval. */
  flag: ValueFlag;
  interpretation: Interpretation | null;
  /** What was written on the paper, before conversion to the catalogue unit. */
  enteredValue?: number | null;
  enteredUnit?: string | null;
  labRefText?: string | null;
  extracted?: boolean;
}

export interface LabResult {
  id: number;
  patientId: number;
  consultationId: number | null;
  resultDate: string; // yyyy-MM-dd
  fileName: string | null;
  hasFile: boolean;
  entryMode: EntryMode;
  status: ReviewStatus;
  reviewNote: string | null;
  uploadedBy: string;
  uploadedAt: string;
  validatedBy: string | null;
  validatedAt: string | null;
  values: LabValue[];
  patientContext?: PatientContext | null;
}

export interface UploadResponse {
  result: LabResult;
  extracted: boolean;
  recognizedCount: number;
  message: string;
}

export interface ValueInput {
  parameterId: number;
  value: number;
  /** Unit written on the paper (optional, converted by the server). */
  unit?: string | null;
  /** The laboratory's own reference interval, kept as printed (same unit as the value). */
  labRefMin?: number | null;
  labRefMax?: number | null;
  labRefText?: string | null;
}

export interface ManualResultRequest {
  patientId: number;
  consultationId: number | null;
  resultDate: string;
  values: ValueInput[];
}

export interface EvolutionPoint {
  resultId: number;
  date: string;
  value: number;
  flag: ValueFlag;
  interpretation?: Interpretation | null;
}

export interface EvolutionResponse {
  parameter: AnalysisParameter;
  points: EvolutionPoint[];
}

export interface ComparisonRow {
  parameter: AnalysisParameter;
  points: EvolutionPoint[];
  change: number | null;
}

export const FLAG_LABELS: Record<ValueFlag, string> = {
  NORMAL: 'Normal',
  LOW: 'Bas',
  HIGH: 'Élevé',
  CRITICAL_LOW: 'Critique bas',
  CRITICAL_HIGH: 'Critique élevé',
  INVALID: 'Valeur impossible',
};

/** Critical and invalid values get a strong red style. */
export function isCriticalFlag(flag: ValueFlag): boolean {
  return flag === 'CRITICAL_LOW' || flag === 'CRITICAL_HIGH' || flag === 'INVALID';
}

/** Anything that is not NORMAL is abnormal. */
export function isAbnormal(flag: ValueFlag): boolean {
  return flag !== 'NORMAL';
}

/** "0,5 – 60" style text for the critical limits of a parameter, or '' when none is known. */
export function criticalText(p: AnalysisParameter): string {
  const fmt = (n: number) => String(n).replace('.', ',');
  const parts: string[] = [];
  if (p.criticalLow != null) {
    parts.push(`critique bas ≤ ${fmt(p.criticalLow)}`);
  }
  if (p.criticalHigh != null) {
    parts.push(`critique élevé ≥ ${fmt(p.criticalHigh)}`);
  }
  if (p.validMin != null && p.validMax != null) {
    parts.push(`plage plausible ${fmt(p.validMin)} – ${fmt(p.validMax)}`);
  }
  return parts.join(' ; ');
}

/**
 * Message when a typed value is outside the possible range of its parameter (e.g. 1000 g/L of glucose),
 * or '' when the value is acceptable (or not typed yet).
 */
export function valueRangeError(catalogue: AnalysisParameter[], parameterId: number | null, value: number | null): string {
  if (parameterId === null || value === null) {
    return '';
  }
  const p = catalogue.find((c) => c.id === parameterId);
  if (!p) {
    return '';
  }
  const fmt = (n: number) => String(n).replace('.', ',');
  const low = p.validMin != null && value < p.validMin;
  const high = p.validMax != null && value > p.validMax;
  return low || high
    ? `Valeur impossible pour ${p.label} : elle doit être comprise entre ${fmt(p.validMin ?? 0)} et ${fmt(p.validMax ?? Infinity)} ${p.unit}.`
    : '';
}

export const STATUS_LABELS: Record<ReviewStatus, string> = {
  PENDING_REVIEW: 'À valider',
  VALIDATED: 'Validé',
};

export const MODE_LABELS: Record<EntryMode, string> = {
  MANUAL: 'Saisie manuelle',
  AI_EXTRACTED: 'Extraction automatique',
};

/** "0,70 – 1,10 g/L", "≤ 5,6 %" or "—" depending on the reference range of the parameter. */
export function rangeText(p: AnalysisParameter): string {
  const fmt = (n: number) => String(n).replace('.', ',');
  if (p.refMin !== null && p.refMax !== null) {
    return `${fmt(p.refMin)} – ${fmt(p.refMax)} ${p.unit}`;
  }
  if (p.refMax !== null) {
    return `≤ ${fmt(p.refMax)} ${p.unit}`;
  }
  if (p.refMin !== null) {
    return `≥ ${fmt(p.refMin)} ${p.unit}`;
  }
  return '—';
}

/** Readable message for an error answer of the API. */
export function errorText(err: { status?: number; error?: { message?: string } | null }, fallback: string): string {
  switch (err.status) {
    case 400:
      // The server explains what is wrong (impossible value, unknown unit...) when it can
      return err.error?.message ? err.error.message : 'Données invalides. Vérifiez les champs.';
    case 403:
      return "Vous n'avez pas le droit d'effectuer cette action.";
    case 404:
      return 'Élément introuvable.';
    case 409:
      return "Action impossible dans l'état actuel (résultat déjà validé, ou non validé).";
    case 0:
      return 'Impossible de joindre le serveur.';
    default:
      return fallback;
  }
}

// ---------- context-aware interpretation (laboratory reference <> therapeutic target <> critical <> technical) ----------

export const RESULT_STATUS_LABELS: Record<ResultStatus, string> = {
  WITHIN_REFERENCE_RANGE: 'Normal selon la référence du laboratoire',
  OUTSIDE_REFERENCE_RANGE: 'Hors référence du laboratoire',
  WITHIN_CLINICAL_TARGET: 'Dans la cible thérapeutique',
  OUTSIDE_CLINICAL_TARGET: 'Hors cible thérapeutique',
  CRITICAL_VALUE: 'Valeur critique',
  REQUIRES_VERIFICATION: 'À vérifier',
  INVALID_FORMAT: 'Valeur impossible ou illisible',
  UNIT_MISMATCH: 'Unité non reconnue',
  NO_APPLICABLE_TARGET: 'Pas de cible thérapeutique applicable',
};

/** Badge colour of a status. Being outside the healthy reference is never shown as an error on its own. */
export function statusBadge(status: ResultStatus, withinTarget = false): 'ok' | 'info' | 'warn' | 'danger' | 'critical' {
  switch (status) {
    case 'WITHIN_REFERENCE_RANGE':
    case 'WITHIN_CLINICAL_TARGET':
      return 'ok';
    case 'OUTSIDE_REFERENCE_RANGE':
      return withinTarget ? 'info' : 'warn';
    case 'OUTSIDE_CLINICAL_TARGET':
    case 'REQUIRES_VERIFICATION':
      return 'warn';
    case 'CRITICAL_VALUE':
      return 'critical';
    case 'INVALID_FORMAT':
    case 'UNIT_MISMATCH':
      return 'danger';
    default:
      return 'info';
  }
}

export function fmtNumber(n: number): string {
  return String(Math.round(n * 1000) / 1000).replace('.', ',');
}

/** "0,80 – 1,30 g/L", "< 7 %", "≥ 0,4 g/L" or "—". */
export function intervalText(iv: { min: number | null; max: number | null } | null | undefined, unit: string): string {
  if (!iv || (iv.min === null && iv.max === null)) {
    return '—';
  }
  if (iv.min !== null && iv.max !== null) {
    return `${fmtNumber(iv.min)} – ${fmtNumber(iv.max)} ${unit}`;
  }
  return iv.max !== null ? `≤ ${fmtNumber(iv.max)} ${unit}` : `≥ ${fmtNumber(iv.min as number)} ${unit}`;
}

/** Where an interval comes from, in words. */
export function originText(origin: string): string {
  switch (origin) {
    case 'LAB_REPORT':
      return 'imprimé sur le compte rendu du laboratoire';
    case 'INDIVIDUAL':
      return 'défini par le diabétologue pour ce patient';
    case 'GUIDELINE':
      return 'recommandation générale';
    case 'MIXED':
      return 'sources mixtes';
    default:
      return 'référence du catalogue';
  }
}

/** A technical problem (impossible value, unknown unit) blocks the validation; nothing else does. */
export function hasTechnicalProblem(v: LabValue): boolean {
  return v.interpretation ? v.interpretation.technicalStatus !== null : v.flag === 'INVALID';
}

/** Needs a person's attention: critical, to verify, outside the target (or the reference when there is no target). */
export function needsAttention(v: LabValue): boolean {
  const i = v.interpretation;
  if (!i) {
    return v.flag !== 'NORMAL';
  }
  return i.technicalStatus !== null || i.critical || i.requiresVerification
    || i.targetStatus === 'OUTSIDE_CLINICAL_TARGET'
    || (i.targetStatus === 'NO_APPLICABLE_TARGET' && i.referenceStatus === 'OUTSIDE_REFERENCE_RANGE');
}

// ---------- individual targets set by the diabetologist ----------

export interface IndividualTarget {
  id: number;
  targetMin: number | null;
  targetMax: number | null;
  criticalLow: number | null;
  criticalHigh: number | null;
  note: string;
  setBy: string;
  setAt: string;
  effectiveFrom: string | null;
}

export interface GeneralTarget {
  targetMin: number | null;
  targetMax: number | null;
  source: string;
  version: string | null;
  clinicianReviewed: boolean;
  note: string | null;
}

export interface TargetRow {
  parameter: AnalysisParameter;
  /** INDIVIDUAL (the doctor's target), GUIDELINE (general rule) or NONE (reference interval only). */
  effective: 'INDIVIDUAL' | 'GUIDELINE' | 'NONE';
  individual: IndividualTarget | null;
  general: GeneralTarget | null;
  explanation: string | null;
}

export interface TargetOverview {
  context: PatientContext;
  rows: TargetRow[];
}

export interface IndividualTargetRequest {
  targetMin: number | null;
  targetMax: number | null;
  criticalLow: number | null;
  criticalHigh: number | null;
  note: string;
  effectiveFrom: string | null;
}

export interface ReferenceIntervalInfo {
  parameterCode: string;
  parameterLabel: string;
  unit: string;
  sex: string | null;
  ageMin: number | null;
  ageMax: number | null;
  pregnant: boolean | null;
  refMin: number | null;
  refMax: number | null;
  population: string;
  source: string;
  version: string;
  clinicianReviewed: boolean;
}

export interface ClinicalTargetInfo {
  parameterCode: string;
  parameterLabel: string;
  unit: string;
  diabetesType: string | null;
  ageMin: number | null;
  ageMax: number | null;
  sex: string | null;
  pregnant: boolean | null;
  targetMin: number | null;
  targetMax: number | null;
  criticalLow: number | null;
  criticalHigh: number | null;
  source: string;
  version: string;
  clinicianReviewed: boolean;
  note: string | null;
}

export interface ReferenceData {
  referenceIntervals: ReferenceIntervalInfo[];
  clinicalTargets: ClinicalTargetInfo[];
}
