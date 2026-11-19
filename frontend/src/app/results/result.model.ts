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
}

export interface LabValue {
  id: number;
  parameter: AnalysisParameter;
  value: number;
  flag: ValueFlag;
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
  INVALID: 'Invalide',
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
export function errorText(err: { status?: number }, fallback: string): string {
  switch (err.status) {
    case 400:
      return 'Données invalides. Vérifiez les champs.';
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
