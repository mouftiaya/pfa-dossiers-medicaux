export type SuggestionStatus = 'PENDING' | 'APPROVED' | 'MODIFIED' | 'REJECTED';
export type Decision = 'APPROVE' | 'MODIFY' | 'REJECT';

export interface AiSuggestion {
  id: number;
  patientId: number;
  labResultId: number;
  consultationId: number | null;
  suggestedDiagnosis: string;
  confidence: number; // 0..1 : share of the key parameters available, not a probability
  status: SuggestionStatus;
  finalDiagnosis: string | null;
  requestedBy: string;
  createdAt: string;
  decidedBy: string | null;
  decidedAt: string | null;
  /** JSON text of a StructuredSuggestion (V8 backend); null for older suggestions. */
  structuredJson?: string | null;
}

export interface AnalysisResponse {
  suggestionId: number;
  labResultId: number;
  suggestedDiagnosis: string;
  confidence: number;
  status: SuggestionStatus;
}

export const SUGGESTION_LABELS: Record<SuggestionStatus, string> = {
  PENDING: 'En attente de décision',
  APPROVED: 'Validée par le médecin',
  MODIFIED: 'Modifiée par le médecin',
  REJECTED: 'Rejetée par le médecin',
};

export interface AbnormalValue {
  code: string;
  label: string;
  value: number;
  unit: string | null;
  flag: string | null;
}

export interface StructuredSuggestion {
  summary: string;
  findings: string[];
  abnormalValues: AbnormalValue[];
  clinicalSignificance: string[];
  trends: string[];
  questionsForDoctor: string[];
  followUpTopics: string[];
  warnings: string[];
  limitations: string[];
  missingInformation: string[];
}

/** Reads the structured part of a suggestion; returns null when absent or unreadable. */
export function parseStructured(s: AiSuggestion): StructuredSuggestion | null {
  if (!s.structuredJson) {
    return null;
  }
  try {
    const raw = JSON.parse(s.structuredJson) as Partial<StructuredSuggestion>;
    const list = (v: string[] | undefined): string[] => (Array.isArray(v) ? v : []);
    return {
      summary: raw.summary ?? '',
      findings: list(raw.findings),
      abnormalValues: Array.isArray(raw.abnormalValues) ? raw.abnormalValues : [],
      clinicalSignificance: list(raw.clinicalSignificance),
      trends: list(raw.trends),
      questionsForDoctor: list(raw.questionsForDoctor),
      followUpTopics: list(raw.followUpTopics),
      warnings: list(raw.warnings),
      limitations: list(raw.limitations),
      missingInformation: list(raw.missingInformation),
    };
  } catch {
    return null;
  }
}
