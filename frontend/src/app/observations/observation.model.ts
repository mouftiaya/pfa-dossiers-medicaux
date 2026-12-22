export interface ObservationValue {
  parameter: string;
  label: string;
  unit: string;
  value: number | null;
}

export interface Observation {
  id: number;
  patientId: number;
  consultationId: number | null;
  recordedAt: string;
  recordedBy: string;
  validated: boolean;
  weightKg: number | null;
  heightCm: number | null;
  bmi: number | null;
  systolic: number | null;
  diastolic: number | null;
  bloodPressure: string | null;
  heartRate: number | null;
  glucoseMgDl: number | null;
  values: ObservationValue[];
}

export interface ComparisonRow {
  parameter: string;
  label: string;
  unit: string;
  previous: number | null;
  current: number | null;
  change: number | null;
}

export interface Comparison {
  previous: Observation | null;
  current: Observation | null;
  rows: ComparisonRow[];
}

/** The only clinical data the patient dashboard receives. */
export interface PatientMeasurementSummary {
  hasData: boolean;
  weightKg: number | null;
  heightCm: number | null;
  bmi: number | null;
  lastMeasurementDate: string | null;
}

/** Measurements typed by the doctor during a consultation (the BMI is computed by the server). */
export interface MeasurementForm {
  weightKg: number | null;
  heightCm: number | null;
  systolic: number | null;
  diastolic: number | null;
  heartRate: number | null;
  glucoseMgDl: number | null;
}
