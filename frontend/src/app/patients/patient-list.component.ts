import { DatePipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';

import { AuthService } from '../auth/auth.service';
import { AllergySelectComponent } from './allergy-select.component';
import { DIABETES_LABELS, DiabetesType, DuplicateConflict, Patient, PatientForm } from './patient.model';
import { PatientService } from './patient.service';
import { IconComponent } from '../shared/icon.component';

function emptyForm(): PatientForm {
  return {
    firstName: '',
    lastName: '',
    dateOfBirth: '',
    gender: 'F',
    phone: '',
    email: '',
    diabetesType: 'TYPE_2',
    pregnant: null,
    allergies: '',
    cin: '',
    allergyStatus: 'UNKNOWN',
    allergyEntries: [],
    medicalHistory: '',
    medicalConditions: '',
    emergencyContactName: '',
    emergencyContactPhone: '',
    emergencyContactRelation: '',
  };
}

@Component({
  selector: 'app-patient-list',
  standalone: true,
  imports: [IconComponent, FormsModule, DatePipe, RouterLink, AllergySelectComponent],
  template: `
      <div class="toolbar">
        <h2>Patients</h2>
        <input
          class="search"
          placeholder="Rechercher par nom ou prénom…"
          [ngModel]="search"
          (ngModelChange)="onSearch($event)"
          name="search"
        />
        <select class="search" name="typeFilter" [ngModel]="typeFilter" (ngModelChange)="typeFilter = $event; page = 0">
          <option value="">Tous les types</option>
          @for (type of diabetesTypes; track type) {
            <option [value]="type">{{ labels[type] }}</option>
          }
        </select>
        <button (click)="toggleForm()">
          @if (!showForm()) {
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round"><path d="M12 5v14 M5 12h14" /></svg>
          }
          {{ showForm() ? 'Annuler' : 'Nouveau patient' }}
        </button>
      </div>

      @if (showForm()) {
        <form class="card form-grid" (ngSubmit)="save()" #patientForm="ngForm">
          <div>
            <label for="firstName">Prénom</label>
            <input id="firstName" name="firstName" [(ngModel)]="form.firstName" required />
          </div>
          <div>
            <label for="lastName">Nom</label>
            <input id="lastName" name="lastName" [(ngModel)]="form.lastName" required />
          </div>
          <div>
            <label for="dateOfBirth">Date de naissance</label>
            <input id="dateOfBirth" name="dateOfBirth" type="date" [(ngModel)]="form.dateOfBirth" required />
          </div>
          <div>
            <label for="gender">Sexe</label>
            <select id="gender" name="gender" [(ngModel)]="form.gender">
              <option value="F">Femme</option>
              <option value="M">Homme</option>
            </select>
          </div>
          @if (form.gender === 'F') {
            <div>
              <label for="pregnant">Grossesse en cours</label>
              <select id="pregnant" name="pregnant" [(ngModel)]="form.pregnant">
                <option [ngValue]="null">Non renseigné</option>
                <option [ngValue]="true">Oui</option>
                <option [ngValue]="false">Non</option>
              </select>
            </div>
          }
          <div>
            <label for="phone">Téléphone</label>
            <input id="phone" name="phone" [(ngModel)]="form.phone" />
          </div>
          <div>
            <label for="email">E-mail (facultatif)</label>
            <input id="email" name="email" type="email" [(ngModel)]="form.email" />
          </div>
          <div>
            <label for="cin">CIN (facultatif)</label>
            <input id="cin" name="cin" [(ngModel)]="form.cin" maxlength="30" />
          </div>
          <div>
            <label for="diabetesType">Type de diabète</label>
            <select id="diabetesType" name="diabetesType" [(ngModel)]="form.diabetesType">
              @for (type of diabetesTypes; track type) {
                <option [value]="type">{{ labels[type] }}</option>
              }
            </select>
          </div>
          <div class="full">
            <label>Allergies (facultatif)</label>
            <app-allergy-select [(entries)]="form.allergyEntries" [(status)]="form.allergyStatus" />
          </div>
          <div class="full">
            <label for="medicalHistory">Antécédents médicaux</label>
            <textarea id="medicalHistory" name="medicalHistory" rows="3" [(ngModel)]="form.medicalHistory"></textarea>
          </div>
          <div class="full">
            <label for="medicalConditions">Autres pathologies</label>
            <input id="medicalConditions" name="medicalConditions" [(ngModel)]="form.medicalConditions" />
          </div>
          <div>
            <label for="ecName">Contact d'urgence : nom</label>
            <input id="ecName" name="emergencyContactName" [(ngModel)]="form.emergencyContactName" />
          </div>
          <div>
            <label for="ecPhone">Contact d'urgence : téléphone</label>
            <input id="ecPhone" name="emergencyContactPhone" [(ngModel)]="form.emergencyContactPhone" />
          </div>
          <div>
            <label for="ecRel">Lien avec le patient</label>
            <input id="ecRel" name="emergencyContactRelation" [(ngModel)]="form.emergencyContactRelation" />
          </div>
          @if (conflict(); as c) {
            <div class="full card" [class.error]="c.code === 'DUPLICATE_PATIENT'" style="border-left: 4px solid #d97706">
              <strong>{{ c.code === 'DUPLICATE_PATIENT' ? 'Patient déjà enregistré' : 'Doublon possible' }}</strong>
              <p style="margin: 4px 0">{{ c.message }}</p>
              @for (e of c.existingPatients; track e.id) {
                <div>
                  <a [routerLink]="['/patients', e.id]">{{ e.firstName }} {{ e.lastName }}</a>
                  · né(e) le {{ e.dateOfBirth | date: 'dd/MM/yyyy' }}
                </div>
              }
              @if (c.code === 'POSSIBLE_DUPLICATE') {
                <p class="muted" style="margin: 6px 0">
                  Vérifiez le dossier existant. Si c'est bien une autre personne, vous pouvez enregistrer quand même.
                </p>
                <button type="button" class="secondary" (click)="save(true)">C'est une autre personne : enregistrer</button>
              }
            </div>
          }
          @if (formError) {
            <p class="error full">{{ formError }}</p>
          }
          <div class="full">
            <button type="submit" [disabled]="patientForm.invalid"><app-icon name="save" />Enregistrer</button>
          </div>
        </form>
      }

      @if (error) {
        <p class="error">{{ error }}</p>
      }

      <div class="card">
        <table>
          <thead>
            <tr>
              <th>Nom</th>
              <th>Date de naissance</th>
              <th>Téléphone</th>
              <th>Diabète</th>
              <th></th>
            </tr>
          </thead>
          <tbody>
            @for (patient of pageItems(); track patient.id) {
              <tr>
                <td>
                  <a class="person-link" [routerLink]="['/patients', patient.id]">
                    <span class="avatar sm">{{ patient.firstName.charAt(0) }}{{ patient.lastName.charAt(0) }}</span>
                    {{ patient.lastName }} {{ patient.firstName }}
                  </a>
                </td>
                <td>{{ patient.dateOfBirth | date: 'dd/MM/yyyy' }}</td>
                <td>{{ patient.phone }}</td>
                <td>
                  @if (patient.diabetesType) {
                    <span class="badge">{{ labels[patient.diabetesType] }}</span>
                  } @else {
                    —
                  }
                </td>
                <td class="actions">
                  @if (isAssistant) {
                    <button class="danger sm" (click)="remove(patient)"><app-icon name="trash" />Supprimer</button>
                  }
                </td>
              </tr>
            } @empty {
              <tr>
                <td colspan="5" class="empty">Aucun patient trouvé.</td>
              </tr>
            }
          </tbody>
        </table>
        @if (filtered().length > pageSize) {
          <div class="row-inline pager">
            <button class="secondary" type="button" [disabled]="page === 0" (click)="page = page - 1"><app-icon name="chevron-left" />Précédent</button>
            <span class="muted">Page {{ page + 1 }} / {{ pageCount() }} · {{ filtered().length }} patients</span>
            <button class="secondary" type="button" [disabled]="page + 1 >= pageCount()" (click)="page = page + 1">Suivant<app-icon name="chevron-right" /></button>
          </div>
        }
      </div>
  `,
})
export class PatientListComponent implements OnInit {
  private auth = inject(AuthService);
  private patientService = inject(PatientService);

  readonly labels = DIABETES_LABELS;
  readonly diabetesTypes = Object.keys(DIABETES_LABELS) as DiabetesType[];

  patients = signal<Patient[]>([]);
  showForm = signal(false);
  search = '';
  typeFilter = '';
  page = 0;
  readonly pageSize = 10;
  form: PatientForm = emptyForm();
  error = '';
  formError = '';
  conflict = signal<DuplicateConflict | null>(null);

  filtered(): Patient[] {
    return this.patients().filter((p) => !this.typeFilter || p.diabetesType === this.typeFilter);
  }

  pageCount(): number {
    return Math.max(1, Math.ceil(this.filtered().length / this.pageSize));
  }

  pageItems(): Patient[] {
    const start = Math.min(this.page, this.pageCount() - 1) * this.pageSize;
    return this.filtered().slice(start, start + this.pageSize);
  }

  /** Only assistants delete a patient file. */
  get isAssistant(): boolean {
    return this.auth.session?.role === 'ASSISTANT';
  }

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.patientService.list(this.search).subscribe({
      next: (patients) => {
        this.error = '';
        this.patients.set(patients);
      },
      error: (err) => {
        this.error =
          err.status === 403
            ? "Vous n'avez pas le droit de consulter les patients."
            : 'Impossible de charger les patients.';
      },
    });
  }

  onSearch(value: string): void {
    this.search = value;
    this.page = 0;
    this.load();
  }

  toggleForm(): void {
    this.showForm.update((open) => !open);
    this.form = emptyForm();
    this.formError = '';
    this.conflict.set(null);
  }

  save(confirmPossibleDuplicate = false): void {
    this.conflict.set(null);
    this.patientService
      .create({
        ...this.form,
        email: this.form.email?.trim() || null,
        cin: this.form.cin?.trim() || null,
        confirmPossibleDuplicate,
      })
      .subscribe({
      next: () => {
        this.showForm.set(false);
        this.form = emptyForm();
        this.formError = '';
        this.load();
      },
      error: (err) => {
        if (err.status === 409 && err.error?.code) {
          // the backend detected an existing record: show it instead of a generic error
          this.formError = '';
          this.conflict.set(err.error as DuplicateConflict);
        } else {
          this.formError = err.error?.message || "Erreur lors de l'enregistrement. Vérifiez les champs.";
        }
      },
    });
  }

  remove(patient: Patient): void {
    if (!confirm(`Supprimer le dossier de ${patient.firstName} ${patient.lastName} ?`)) {
      return;
    }
    this.patientService.delete(patient.id).subscribe({
      next: () => this.load(),
      error: () => (this.error = 'Suppression impossible.'),
    });
  }
}
