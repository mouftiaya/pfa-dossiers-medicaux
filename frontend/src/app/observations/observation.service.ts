import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, switchMap } from 'rxjs';

import { API_URL } from '../config';
import { Comparison, MeasurementForm, Observation, PatientMeasurementSummary } from './observation.model';

@Injectable({ providedIn: 'root' })
export class ObservationService {
  private http = inject(HttpClient);
  private url = `${API_URL}/api/observations`;

  /** Complete history of a patient, oldest first (doctor). */
  history(patientId: number): Observable<Observation[]> {
    return this.http.get<Observation[]>(this.url, { params: new HttpParams().set('patientId', patientId) });
  }

  /** Latest vs previous observation (or two chosen ones). */
  compare(patientId: number, previousId?: number, currentId?: number): Observable<Comparison> {
    let params = new HttpParams().set('patientId', patientId);
    if (previousId && currentId) {
      params = params.set('previousId', previousId).set('currentId', currentId);
    }
    return this.http.get<Comparison>(`${this.url}/compare`, { params });
  }

  /** The logged-in patient's own summary (PATIENT role). */
  mine(): Observable<PatientMeasurementSummary> {
    return this.http.get<PatientMeasurementSummary>(`${this.url}/mine/summary`);
  }

  /**
   * Records the measurements of one consultation. The clinical endpoint replaces the whole clinical record, so the
   * current record is read first and only the measurement fields are changed.
   */
  saveForConsultation(consultationId: number, m: MeasurementForm): Observable<unknown> {
    const clinicalUrl = `${API_URL}/api/consultations/${consultationId}/clinical`;
    return this.http.get<Record<string, unknown>>(clinicalUrl).pipe(
      switchMap((current) => {
        const body: Record<string, unknown> = { ...current };
        for (const key of ['consultationId', 'status', 'version', 'consultationNumber', 'doctor', 'bmi', 'validatedBy', 'validatedAt', 'updatedAt']) {
          delete body[key]; // read-only fields of the response
        }
        body['weightKg'] = m.weightKg;
        body['heightCm'] = m.heightCm;
        body['heartRate'] = m.heartRate;
        body['capillaryGlucoseMgDl'] = m.glucoseMgDl;
        body['bloodPressure'] = m.systolic && m.diastolic ? `${m.systolic}/${m.diastolic}` : null;
        return this.http.put(clinicalUrl, body);
      }),
    );
  }
}
