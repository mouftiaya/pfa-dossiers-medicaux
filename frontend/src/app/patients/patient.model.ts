export type DiabetesType = 'TYPE_1' | 'TYPE_2' | 'GESTATIONAL' | 'OTHER';

export type AllergyStatus = 'UNKNOWN' | 'NONE_KNOWN' | 'KNOWN';
export type AllergySeverity = 'MILD' | 'MODERATE' | 'SEVERE';

export const ALLERGY_STATUS_LABELS: Record<AllergyStatus, string> = {
  UNKNOWN: 'Non renseigné',
  NONE_KNOWN: 'Aucune allergie connue',
  KNOWN: 'Allergies connues',
};
export const ALLERGY_SEVERITY_LABELS: Record<AllergySeverity, string> = {
  MILD: 'Légère',
  MODERATE: 'Modérée',
  SEVERE: 'Sévère',
};
export const ALLERGY_CATEGORY_LABELS: Record<string, string> = {
  MEDICAMENTS: 'Médicaments',
  ALIMENTS: 'Aliments',
  ENVIRONNEMENT: 'Environnement',
  AUTRES: 'Autres',
};

/** One allergy of a patient (sent and received). code = null for a free-text allergy. */
export interface AllergyEntry {
  id?: number;
  code: string | null;
  name: string;
  category?: string;
  reaction: string | null;
  severity: AllergySeverity | null;
  /** false = reported by the patient, true = confirmed by the medical staff. */
  confirmed: boolean;
}

export interface AllergyCatalogueEntry {
  code: string;
  label: string;
  category: string;
  other: boolean;
}

/** Body of the 409 answer when a possible or confirmed duplicate is detected. */
export interface DuplicateConflict {
  code: 'DUPLICATE_PATIENT' | 'POSSIBLE_DUPLICATE';
  message: string;
  existingPatients: { id: number; firstName: string; lastName: string; dateOfBirth: string }[];
}

export interface Patient {
  id: number;
  firstName: string;
  lastName: string;
  dateOfBirth: string; // yyyy-MM-dd
  gender: string | null;
  phone: string | null;
  email: string | null;
  diabetesType: DiabetesType | null;
  /** Women only; null = not recorded (no pregnancy-dependent target is then applied). */
  pregnant: boolean | null;
  allergies: string | null;
  medicalHistory: string | null;
  /** Other conditions (hypertension, kidney disease...). */
  medicalConditions?: string | null;
  emergencyContactName?: string | null;
  emergencyContactPhone?: string | null;
  emergencyContactRelation?: string | null;
  createdAt: string;
  cin?: string | null;
  allergyStatus?: AllergyStatus;
  allergyEntries?: AllergyEntry[];
}

export type PatientForm = Omit<Patient, 'id' | 'createdAt' | 'cin' | 'allergyStatus' | 'allergyEntries'> & {
  cin: string | null;
  allergyStatus: AllergyStatus;
  allergyEntries: AllergyEntry[];
  /** Set to true after the user checked a possible duplicate and chose to register anyway. */
  confirmPossibleDuplicate?: boolean;
};

export const DIABETES_LABELS: Record<DiabetesType, string> = {
  TYPE_1: 'Type 1',
  TYPE_2: 'Type 2',
  GESTATIONAL: 'Gestationnel',
  OTHER: 'Autre',
};
