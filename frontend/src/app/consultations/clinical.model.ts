export type DocumentStatus = 'DRAFT' | 'VALIDATED' | 'CANCELLED';
export type DocumentType = 'CONSULTATION_REPORT' | 'PRESCRIPTION' | 'LAB_REQUEST';
export type LabPriority = 'ROUTINE' | 'URGENT';

export const DOCUMENT_TITLES: Record<DocumentType, string> = {
  CONSULTATION_REPORT: 'Compte rendu de consultation',
  PRESCRIPTION: 'Ordonnance médicale',
  LAB_REQUEST: "Demande d'analyses médicales",
};

/** Clinical content of a consultation (answer of GET /clinical). */
export interface ClinicalRecord {
  consultationId: number;
  status: DocumentStatus;
  version: number;
  consultationNumber: string | null;
  doctor: string | null;
  mainComplaint: string | null;
  diabetesType: string | null;
  diabetesDuration: string | null;
  personalHistory: string | null;
  familyHistory: string | null;
  allergies: string | null;
  currentTreatment: string | null;
  weightKg: number | null;
  heightCm: number | null;
  bmi: number | null;
  bloodPressure: string | null;
  heartRate: number | null;
  capillaryGlucoseMgDl: number | null;
  clinicalObservations: string | null;
  glycemicAssessment: string | null;
  hypoHyperHistory: string | null;
  assessment: string | null;
  conclusion: string | null;
  recommendations: string | null;
  treatmentInstructions: string | null;
  followUp: string | null;
  nextAppointment: string | null;
  additionalNotes: string | null;
  validatedBy: string | null;
  validatedAt: string | null;
}

/** Body of PUT /clinical: every field optional, the BMI is computed by the server. */
export type ClinicalPayload = Omit<
  ClinicalRecord,
  'consultationId' | 'status' | 'version' | 'consultationNumber' | 'doctor' | 'bmi' | 'validatedBy' | 'validatedAt'
>;

export interface MedicationLine {
  medicationName: string;
  dosage: string;
  pharmaceuticalForm: string;
  route: string;
  frequency: string;
  duration: string;
  quantity: string;
  instructions: string;
  notes: string;
}

export interface PrescriptionRecord {
  id: number;
  number: string | null;
  status: DocumentStatus;
  additionalInstructions: string | null;
  nextAppointment: string | null;
  items: (Partial<MedicationLine> & { medicationName: string })[];
}

export interface LabTest {
  id: number;
  code: string;
  label: string;
  category: string;
  categoryOrder: number;
  testOrder: number;
  active: boolean;
}

export interface LabRequestRecord {
  id: number;
  number: string | null;
  status: DocumentStatus;
  priority: LabPriority;
  clinicalIndication: string | null;
  additionalInstructions: string | null;
  tests: LabTest[];
}

export interface MedicalDocument {
  id: number;
  patientId: number;
  consultationId: number | null;
  type: DocumentType;
  fileName: string;
  version: number;
  status: DocumentStatus;
  sizeBytes: number;
  createdBy: string;
  createdAt: string;
  current: boolean;
}

export interface ValidationResult {
  consultationId: number;
  status: DocumentStatus;
  version: number;
  documents: MedicalDocument[];
}

/** One-call view of a consultation's documents (GET /api/consultations/{id}/documents/summary). */
export interface DocumentSummary {
  consultationId: number;
  reference: string | null;
  recordStatus: DocumentStatus;
  consultationStatus: string;
  version: number;
  medicationCount: number;
  testCount: number;
  documents: MedicalDocument[];
  /** Official documents that should exist for this validated consultation but are missing (recoverable). */
  missing: DocumentType[];
}

/** Line of the compact consultation history (GET /api/consultations/overview). */
export interface ConsultationOverview {
  consultationId: number;
  reference: string;
  recordStatus: DocumentStatus;
  medicationCount: number;
  testCount: number;
  documentCount: number;
}
