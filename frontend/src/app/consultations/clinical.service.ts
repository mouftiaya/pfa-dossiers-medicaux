import { HttpClient, HttpErrorResponse, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, catchError, of } from 'rxjs';

import { API_URL } from '../config';
import {
  ClinicalPayload,
  ClinicalRecord,
  ConsultationOverview,
  DocumentSummary,
  DocumentType,
  LabPriority,
  LabRequestRecord,
  LabTest,
  MedicalDocument,
  MedicationLine,
  PrescriptionRecord,
  ValidationResult,
} from './clinical.model';

/** Calls of the doctor's consultation workflow (all through the API gateway). */
@Injectable({ providedIn: 'root' })
export class ClinicalService {
  private http = inject(HttpClient);
  private base = `${API_URL}/api/consultations`;

  getClinical(id: number): Observable<ClinicalRecord> {
    return this.http.get<ClinicalRecord>(`${this.base}/${id}/clinical`);
  }

  saveClinical(id: number, body: ClinicalPayload): Observable<ClinicalRecord> {
    return this.http.put<ClinicalRecord>(`${this.base}/${id}/clinical`, body);
  }

  /** null when the consultation has no prescription (the server answers 404). */
  getPrescription(id: number): Observable<PrescriptionRecord | null> {
    return this.http.get<PrescriptionRecord>(`${this.base}/${id}/prescription`).pipe(catchError((e) => this.none<PrescriptionRecord>(e)));
  }

  savePrescription(
    id: number,
    items: MedicationLine[],
    additionalInstructions: string | null,
    nextAppointment: string | null,
  ): Observable<PrescriptionRecord> {
    return this.http.put<PrescriptionRecord>(`${this.base}/${id}/prescription`, { items, additionalInstructions, nextAppointment });
  }

  deletePrescription(id: number): Observable<void> {
    return this.http.delete<void>(`${this.base}/${id}/prescription`);
  }

  getLabRequest(id: number): Observable<LabRequestRecord | null> {
    return this.http.get<LabRequestRecord>(`${this.base}/${id}/lab-request`).pipe(catchError((e) => this.none<LabRequestRecord>(e)));
  }

  saveLabRequest(
    id: number,
    testCodes: string[],
    priority: LabPriority,
    clinicalIndication: string | null,
    additionalInstructions: string | null,
  ): Observable<LabRequestRecord> {
    return this.http.put<LabRequestRecord>(`${this.base}/${id}/lab-request`, {
      testCodes,
      priority,
      clinicalIndication,
      additionalInstructions,
    });
  }

  deleteLabRequest(id: number): Observable<void> {
    return this.http.delete<void>(`${this.base}/${id}/lab-request`);
  }

  /** Validates the consultation: the server generates and stores the PDFs. */
  validate(id: number): Observable<ValidationResult> {
    return this.http.post<ValidationResult>(`${this.base}/${id}/validate`, {});
  }

  /** Controlled correction of a validated consultation (the reason is kept in the audit history). */
  amend(id: number, reason: string): Observable<ClinicalRecord> {
    return this.http.post<ClinicalRecord>(`${this.base}/${id}/amend`, { reason });
  }

  catalogue(): Observable<LabTest[]> {
    return this.http.get<LabTest[]>(`${API_URL}/api/lab-catalogue`);
  }

  /** Everything the document section needs, in one call. */
  summary(id: number): Observable<DocumentSummary> {
    return this.http.get<DocumentSummary>(`${this.base}/${id}/documents/summary`);
  }

  /** Safe, idempotent recovery of the missing official documents of a validated consultation. */
  recover(id: number): Observable<MedicalDocument[]> {
    return this.http.post<MedicalDocument[]>(`${this.base}/${id}/documents/recover`, {});
  }

  /** Compact history lines of a patient (reference, status, counts). */
  overview(patientId: number): Observable<ConsultationOverview[]> {
    return this.http.get<ConsultationOverview[]>(`${this.base}/overview`, { params: new HttpParams().set('patientId', patientId) });
  }

  /** Doctor: every version of the documents of one consultation. */
  documentsOfConsultation(id: number): Observable<MedicalDocument[]> {
    return this.http.get<MedicalDocument[]>(`${this.base}/${id}/documents`);
  }

  /** Doctor and assistant: the documents of a patient (the assistant only gets the validated, current ones). */
  documentsOfPatient(patientId: number): Observable<MedicalDocument[]> {
    return this.http.get<MedicalDocument[]>(`${API_URL}/api/documents`, { params: new HttpParams().set('patientId', patientId) });
  }

  /** Stored PDF (validated documents). The token is added by the HTTP interceptor, so it is fetched as a Blob. */
  downloadBlob(documentId: number): Observable<Blob> {
    return this.http.get(`${API_URL}/api/documents/${documentId}/download`, { responseType: 'blob' });
  }

  /** Watermarked draft preview generated from the saved (not yet validated) content. */
  previewBlob(consultationId: number, type: DocumentType): Observable<Blob> {
    return this.http.get(`${this.base}/${consultationId}/documents/${type}/preview`, { responseType: 'blob' });
  }

  private none<T>(error: HttpErrorResponse): Observable<T | null> {
    if (error.status === 404) {
      return of(null);
    }
    throw error;
  }
}
