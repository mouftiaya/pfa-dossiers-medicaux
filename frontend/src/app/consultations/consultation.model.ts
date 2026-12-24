export type ConsultationStatus = 'SCHEDULED' | 'IN_PROGRESS' | 'COMPLETED' | 'CANCELLED';

export interface Consultation {
  id: number;
  patientId: number;
  consultationDate: string; // yyyy-MM-dd
  reason: string;
  notes: string | null;
  prescribedAnalyses: string | null;
  diagnosis: string | null;
  createdBy: string;
  createdAt: string;
  /** Always present with the V8 backend (older records are COMPLETED). */
  status?: ConsultationStatus;
  appointmentTime?: string | null; // HH:mm:ss
  symptoms?: string | null;
  observations?: string | null;
  treatment?: string | null;
  recommendations?: string | null;
  followUp?: string | null;
  followUpDate?: string | null;
  completedBy?: string | null;
  completedAt?: string | null;
  updatedAt?: string | null;
}

export type ConsultationForm = Omit<
  Consultation,
  'id' | 'patientId' | 'createdBy' | 'createdAt' | 'completedBy' | 'completedAt' | 'updatedAt'
>;

export const CONSULTATION_STATUS_LABELS: Record<ConsultationStatus, string> = {
  SCHEDULED: 'Planifiée',
  IN_PROGRESS: 'En cours',
  COMPLETED: 'Terminée',
  CANCELLED: 'Annulée',
};

/** Next states allowed by the backend workflow. */
export const NEXT_STATUSES: Record<ConsultationStatus, ConsultationStatus[]> = {
  SCHEDULED: ['IN_PROGRESS', 'CANCELLED'],
  IN_PROGRESS: ['COMPLETED', 'CANCELLED'],
  COMPLETED: [],
  CANCELLED: [],
};

export const CONSULTATION_ACTION_LABELS: Record<ConsultationStatus, string> = {
  SCHEDULED: 'Replanifier',
  IN_PROGRESS: 'Démarrer',
  COMPLETED: 'Terminer',
  CANCELLED: 'Annuler',
};

/** Body of POST/PUT /api/consultations (patientId included). */
export interface ConsultationRequestBody {
  patientId: number;
  consultationDate: string;
  reason: string;
  notes: string | null;
  prescribedAnalyses: string | null;
  diagnosis: string | null;
  status: ConsultationStatus;
  appointmentTime: string | null;
  symptoms: string | null;
  observations: string | null;
  treatment: string | null;
  recommendations: string | null;
  followUp: string | null;
  followUpDate: string | null;
}
