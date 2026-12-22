import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { API_URL } from '../config';
import { AllergyCatalogueEntry, Patient, PatientForm } from './patient.model';

@Injectable({ providedIn: 'root' })
export class PatientService {
  private http = inject(HttpClient);
  private url = `${API_URL}/api/patients`;

  list(search?: string): Observable<Patient[]> {
    let params = new HttpParams();
    if (search && search.trim()) {
      params = params.set('search', search.trim());
    }
    return this.http.get<Patient[]>(this.url, { params });
  }

  get(id: number): Observable<Patient> {
    return this.http.get<Patient>(`${this.url}/${id}`);
  }

  allergyCatalogue(): Observable<AllergyCatalogueEntry[]> {
    return this.http.get<AllergyCatalogueEntry[]>(`${this.url}/allergy-catalogue`);
  }

  /** The record of the logged-in patient (PATIENT role only). */
  me(): Observable<Patient> {
    return this.http.get<Patient>(`${this.url}/me`);
  }

  create(form: PatientForm): Observable<Patient> {
    return this.http.post<Patient>(this.url, form);
  }

  /** Assistants only: updates the information of a patient file. */
  update(id: number, form: PatientForm): Observable<Patient> {
    return this.http.put<Patient>(`${this.url}/${id}`, form);
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(`${this.url}/${id}`);
  }
}
