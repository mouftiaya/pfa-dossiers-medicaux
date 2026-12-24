import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { API_URL } from '../config';
import { Consultation, ConsultationForm, ConsultationRequestBody, ConsultationStatus } from './consultation.model';

@Injectable({ providedIn: 'root' })
export class ConsultationService {
  private http = inject(HttpClient);
  private url = `${API_URL}/api/consultations`;

  listForPatient(patientId: number): Observable<Consultation[]> {
    return this.http.get<Consultation[]>(this.url, {
      params: new HttpParams().set('patientId', patientId),
    });
  }

  create(patientId: number, form: ConsultationForm): Observable<Consultation> {
    return this.http.post<Consultation>(this.url, { patientId, ...form });
  }

  createRaw(body: ConsultationRequestBody): Observable<Consultation> {
    return this.http.post<Consultation>(this.url, body);
  }

  updateRaw(id: number, body: ConsultationRequestBody): Observable<Consultation> {
    return this.http.put<Consultation>(`${this.url}/${id}`, body);
  }

  /** Moves the consultation along its workflow (the server refuses forbidden transitions). */
  changeStatus(id: number, status: ConsultationStatus): Observable<Consultation> {
    return this.http.patch<Consultation>(`${this.url}/${id}/status`, { status });
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(`${this.url}/${id}`);
  }
}
