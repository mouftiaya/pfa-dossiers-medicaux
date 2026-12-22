import { DatePipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';

import { AuthService } from '../auth/auth.service';
import {
  CONSULTATION_ACTION_LABELS,
  CONSULTATION_STATUS_LABELS,
  Consultation,
  ConsultationForm,
  ConsultationStatus,
  NEXT_STATUSES,
} from '../consultations/consultation.model';
import { ConsultationService } from '../consultations/consultation.service';
import { PatientAlertsComponent } from '../alerts/patient-alerts.component';
import { GlucoseFollowupComponent } from '../glucose/glucose-followup.component';
import { MeasurementsComponent } from '../observations/measurements.component';
import { AllergySelectComponent } from './allergy-select.component';
import { PatientAccountComponent } from './patient-account.component';
import {
  ALLERGY_SEVERITY_LABELS,
  ALLERGY_STATUS_LABELS,
  DIABETES_LABELS,
  DiabetesType,
  DuplicateConflict,
  Patient,
  PatientForm,
} from './patient.model';
import { PatientService } from './patient.service';

function emptyForm(): ConsultationForm {
  return {
    consultationDate: new Date().toISOString().slice(0, 10),
    reason: '',
    notes: '',
    prescribedAnalyses: '',
    diagnosis: '',
    status: 'COMPLETED',
    appointmentTime: '',
    symptoms: '',
    observations: '',
    treatment: '',
    recommendations: '',
    followUp: '',
    followUpDate: '',
  };
}

/** Empty optional text/date/time fields are sent as null (the server rejects "" for dates and times). */
function cleanForm(f: ConsultationForm): ConsultationForm {
  const out: Record<string, unknown> = { ...f };
  for (const k of Object.keys(out)) {
    if (out[k] === '') {
      out[k] = null;
    }
  }
  if (typeof out['appointmentTime'] === 'string' && (out['appointmentTime'] as string).length === 5) {
    out['appointmentTime'] = out['appointmentTime'] + ':00';
  }
  return out as unknown as ConsultationForm;
}

@Component({
  selector: 'app-patient-detail',
  standalone: true,
  imports: [FormsModule, DatePipe, RouterLink, PatientAccountComponent, GlucoseFollowupComponent, PatientAlertsComponent, MeasurementsComponent, AllergySelectComponent],
  template: `
      <a class="back-link" routerLink="/patients">← Retour à la liste</a>

      @if (error) {
        <p class="error">{{ error }}</p>
      }

      @if (patient(); as p) {
        <div class="card">
          <div class="person">
            <span class="avatar">{{ p.firstName.charAt(0) }}{{ p.lastName.charAt(0) }}</span>
            <div>
              <h2>{{ p.firstName }} {{ p.lastName }}</h2>
              @if (p.diabetesType) {
                <span class="badge">{{ labels[p.diabetesType] }}</span>
              }
            </div>
            @if (isAssistant) {
              <span class="spacer"></span>
              <button class="secondary" (click)="startEdit(p)">Modifier</button>
              <button class="danger" (click)="removePatient(p)">Supprimer le dossier</button>
            }
          </div>
          <div class="info-grid">
            <div><span class="muted">Date de naissance</span><br />{{ p.dateOfBirth | date: 'dd/MM/yyyy' }}</div>
            <div><span class="muted">Sexe</span><br />{{ p.gender || '—' }}</div>
            <div><span class="muted">Téléphone</span><br />{{ p.phone || '—' }}</div>
            <div><span class="muted">E-mail</span><br />{{ p.email || '—' }}</div>
            <div>
              <span class="muted">Diabète</span><br />{{ p.diabetesType ? labels[p.diabetesType] : '—' }}
            </div>
            @if (p.gender === 'F') {
              <div>
                <span class="muted">Grossesse</span><br />{{ p.pregnant === true ? 'Oui' : p.pregnant === false ? 'Non' : 'Non renseignée' }}
              </div>
            }
            <div class="full">
              <span class="muted">Allergies</span><br />
              @if (p.allergyEntries?.length) {
                @for (a of p.allergyEntries; track a.id) {
                  <span class="badge" style="margin-right: 4px">
                    {{ a.name }}@if (a.severity) { · {{ severityLabels[a.severity] }} }@if (a.reaction) { · {{ a.reaction }} }
                  </span>
                }
              } @else if (p.allergyStatus && p.allergyStatus !== 'UNKNOWN') {
                {{ allergyStatusLabels[p.allergyStatus] }}
              } @else {
                {{ p.allergies || 'Non renseigné' }}
              }
            </div>
            @if (p.cin) {
              <div><span class="muted">CIN</span><br />{{ p.cin }}</div>
            }
            @if (p.medicalConditions) {
              <div class="full"><span class="muted">Autres pathologies</span><br />{{ p.medicalConditions }}</div>
            }
            <div class="full">
              <span class="muted">Contact d'urgence</span><br />
              @if (p.emergencyContactName || p.emergencyContactPhone) {
                {{ p.emergencyContactName || '—' }}
                @if (p.emergencyContactRelation) {
                  ({{ p.emergencyContactRelation }})
                }
                @if (p.emergencyContactPhone) {
                  · {{ p.emergencyContactPhone }}
                }
              } @else {
                Non renseigné
              }
            </div>
            <div class="full">
              <span class="muted">Antécédents médicaux</span><br />{{ p.medicalHistory || '—' }}
            </div>
          </div>
          <p class="links">
            @if (isDoctor) {
              <a [routerLink]="['/patients', p.id, 'dashboard']">Tableaux de bord (analyses et glycémie)</a>
              <a [routerLink]="['/patients', p.id, 'targets']">Objectifs thérapeutiques</a>
            }
            <a [routerLink]="['/patients', p.id, 'results']">Résultats d'analyses</a>
            <a [routerLink]="['/patients', p.id, 'evolution']">Évolution (HbA1c, glycémie…)</a>
          </p>
        </div>

        @if (editing()) {
          <form class="card form-grid" (ngSubmit)="saveEdit()" #editForm="ngForm">
            <h2 class="full">Modifier les informations du patient</h2>
            <div>
              <label for="efirstName">Prénom</label>
              <input id="efirstName" name="firstName" [(ngModel)]="editData.firstName" required />
            </div>
            <div>
              <label for="elastName">Nom</label>
              <input id="elastName" name="lastName" [(ngModel)]="editData.lastName" required />
            </div>
            <div>
              <label for="edateOfBirth">Date de naissance</label>
              <input id="edateOfBirth" name="dateOfBirth" type="date" [(ngModel)]="editData.dateOfBirth" required />
            </div>
            <div>
              <label for="egender">Sexe</label>
              <select id="egender" name="gender" [(ngModel)]="editData.gender">
                <option value="F">Femme</option>
                <option value="M">Homme</option>
              </select>
            </div>
            @if (editData.gender === 'F') {
              <div>
                <label for="epregnant">Grossesse en cours</label>
                <select id="epregnant" name="pregnant" [(ngModel)]="editData.pregnant">
                  <option [ngValue]="null">Non renseigné</option>
                  <option [ngValue]="true">Oui</option>
                  <option [ngValue]="false">Non</option>
                </select>
              </div>
            }
            <div>
              <label for="ephone">Téléphone</label>
              <input id="ephone" name="phone" [(ngModel)]="editData.phone" />
            </div>
            <div>
              <label for="eemail">E-mail (facultatif)</label>
              <input id="eemail" name="email" type="email" [(ngModel)]="editData.email" />
            </div>
            <div>
              <label for="ediabetesType">Type de diabète</label>
              <select id="ediabetesType" name="diabetesType" [(ngModel)]="editData.diabetesType">
                @for (type of diabetesTypes; track type) {
                  <option [value]="type">{{ labels[type] }}</option>
                }
              </select>
            </div>
            <div>
              <label for="ecin">CIN</label>
              <input id="ecin" name="cin" [(ngModel)]="editData.cin" maxlength="30" />
            </div>
            <div class="full">
              <label>Allergies</label>
              <app-allergy-select [(entries)]="editData.allergyEntries" [(status)]="editData.allergyStatus" />
            </div>
            <div class="full">
              <label for="emedicalHistory">Antécédents médicaux</label>
              <textarea id="emedicalHistory" name="medicalHistory" rows="3" [(ngModel)]="editData.medicalHistory"></textarea>
            </div>
            <div class="full">
              <label for="emedicalConditions">Autres pathologies</label>
              <input id="emedicalConditions" name="medicalConditions" [(ngModel)]="editData.medicalConditions" />
            </div>
            <div>
              <label for="eecName">Contact d'urgence : nom</label>
              <input id="eecName" name="emergencyContactName" [(ngModel)]="editData.emergencyContactName" />
            </div>
            <div>
              <label for="eecPhone">Contact d'urgence : téléphone</label>
              <input id="eecPhone" name="emergencyContactPhone" [(ngModel)]="editData.emergencyContactPhone" />
            </div>
            <div>
              <label for="eecRel">Lien avec le patient</label>
              <input id="eecRel" name="emergencyContactRelation" [(ngModel)]="editData.emergencyContactRelation" />
            </div>
            @if (editError) {
              <p class="error full">{{ editError }}</p>
            }
            <div class="full row-inline">
              <button type="submit" [disabled]="editForm.invalid">Enregistrer les modifications</button>
              <button type="button" class="secondary" (click)="editing.set(false)">Annuler</button>
            </div>
          </form>
        }

        @if (isAssistant) {
          <app-patient-account [patient]="p" />
        }
        @if (isDoctor) {
          <app-measurements [patientId]="p.id" [consultations]="consultations()" />
        }
        <app-glucose-followup [patientId]="p.id" />
        <app-patient-alerts [patientId]="p.id" />
      }

      <div class="toolbar">
        <h2>Historique des consultations</h2>
        <span class="spacer"></span>
        @if (isDoctor) {
          <button (click)="toggleForm()">{{ showForm() ? 'Annuler' : 'Nouvelle consultation' }}</button>
        }
      </div>

      @if (showForm()) {
        <form class="card form-grid" (ngSubmit)="save()" #consultationForm="ngForm">
          <div>
            <label for="consultationDate">Date</label>
            <input
              id="consultationDate"
              name="consultationDate"
              type="date"
              [(ngModel)]="form.consultationDate"
              required
            />
          </div>
          <div>
            <label for="reason">Motif</label>
            <input id="reason" name="reason" [(ngModel)]="form.reason" required />
          </div>
          <div>
            <label for="status">Statut</label>
            <select id="status" name="status" [(ngModel)]="form.status">
              <option value="COMPLETED">Terminée (déjà réalisée)</option>
              <option value="SCHEDULED">Planifiée (rendez-vous à venir)</option>
              <option value="IN_PROGRESS">En cours</option>
            </select>
          </div>
          <div>
            <label for="appointmentTime">Heure du rendez-vous</label>
            <input id="appointmentTime" name="appointmentTime" type="time" [(ngModel)]="form.appointmentTime" />
          </div>
          <p class="muted full">
            Une consultation « planifiée » doit avoir une date d'aujourd'hui ou à venir ; les autres statuts ne peuvent pas
            être datés dans le futur.
          </p>
          <div class="full">
            <label for="symptoms">Symptômes</label>
            <textarea id="symptoms" name="symptoms" rows="2" [(ngModel)]="form.symptoms"></textarea>
          </div>
          <div class="full">
            <label for="notes">Notes de consultation</label>
            <textarea id="notes" name="notes" rows="3" [(ngModel)]="form.notes"></textarea>
          </div>
          <div class="full">
            <label for="prescribedAnalyses">Analyses prescrites</label>
            <textarea
              id="prescribedAnalyses"
              name="prescribedAnalyses"
              rows="2"
              [(ngModel)]="form.prescribedAnalyses"
            ></textarea>
          </div>
          <div class="full">
            <label for="diagnosis">Diagnostic</label>
            <textarea id="diagnosis" name="diagnosis" rows="2" [(ngModel)]="form.diagnosis"></textarea>
          </div>
          <div class="full">
            <label for="observations">Observations cliniques</label>
            <textarea id="observations" name="observations" rows="2" [(ngModel)]="form.observations"></textarea>
          </div>
          <div class="full">
            <label for="treatment">Traitement</label>
            <textarea id="treatment" name="treatment" rows="2" [(ngModel)]="form.treatment"></textarea>
          </div>
          <div class="full">
            <label for="recommendations">Recommandations</label>
            <textarea id="recommendations" name="recommendations" rows="2" [(ngModel)]="form.recommendations"></textarea>
          </div>
          <div>
            <label for="followUp">Suivi à prévoir</label>
            <input id="followUp" name="followUp" [(ngModel)]="form.followUp" />
          </div>
          <div>
            <label for="followUpDate">Date du prochain suivi</label>
            <input id="followUpDate" name="followUpDate" type="date" [(ngModel)]="form.followUpDate" />
          </div>
          @if (formError) {
            <p class="error full">{{ formError }}</p>
          }
          <div class="full">
            <button type="submit" [disabled]="consultationForm.invalid">Enregistrer</button>
          </div>
        </form>
      }

      @for (c of consultations(); track c.id) {
        <div class="card">
          <div class="consultation-head">
            <strong>{{ c.consultationDate | date: 'dd/MM/yyyy' }}</strong>
            @if (c.appointmentTime) {
              <span class="muted">{{ c.appointmentTime.slice(0, 5) }}</span>
            }
            <span>{{ c.reason }}</span>
            <span
              class="badge"
              [class.warn]="statusOf(c) === 'SCHEDULED' || statusOf(c) === 'IN_PROGRESS'"
              [class.ok]="statusOf(c) === 'COMPLETED'"
              [class.danger]="statusOf(c) === 'CANCELLED'"
              >{{ statusLabels[statusOf(c)] }}</span
            >
            <span class="spacer"></span>
            <span class="muted">par {{ c.createdBy }}</span>
            @if (isDoctor) {
              @for (next of nextStatuses(c); track next) {
                <button class="secondary" [disabled]="statusBusy" (click)="changeStatus(c, next)">
                  {{ actionLabels[next] }}
                </button>
              }
              <button class="danger" (click)="remove(c)">Supprimer</button>
            }
          </div>
          @if (c.symptoms) {
            <p><span class="muted">Symptômes :</span> {{ c.symptoms }}</p>
          }
          @if (c.notes) {
            <p><span class="muted">Notes :</span> {{ c.notes }}</p>
          }
          @if (c.observations) {
            <p><span class="muted">Observations :</span> {{ c.observations }}</p>
          }
          @if (c.prescribedAnalyses) {
            <p><span class="muted">Analyses prescrites :</span> {{ c.prescribedAnalyses }}</p>
          }
          @if (c.diagnosis) {
            <p><span class="muted">Diagnostic :</span> {{ c.diagnosis }}</p>
          }
          @if (c.treatment) {
            <p><span class="muted">Traitement :</span> {{ c.treatment }}</p>
          }
          @if (c.recommendations) {
            <p><span class="muted">Recommandations :</span> {{ c.recommendations }}</p>
          }
          @if (c.followUp || c.followUpDate) {
            <p>
              <span class="muted">Suivi :</span> {{ c.followUp }}
              @if (c.followUpDate) {
                (le {{ c.followUpDate | date: 'dd/MM/yyyy' }})
              }
            </p>
          }
          @if (c.completedAt) {
            <p class="muted">Terminée par {{ c.completedBy }} le {{ c.completedAt | date: 'dd/MM/yyyy HH:mm' }}</p>
          }
        </div>
      } @empty {
        <p class="muted">Aucune consultation enregistrée pour ce patient.</p>
      }
  `,
})
export class PatientDetailComponent implements OnInit {
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private auth = inject(AuthService);
  private patientService = inject(PatientService);
  private consultationService = inject(ConsultationService);

  readonly labels = DIABETES_LABELS;
  readonly severityLabels = ALLERGY_SEVERITY_LABELS;
  readonly allergyStatusLabels = ALLERGY_STATUS_LABELS;
  readonly statusLabels = CONSULTATION_STATUS_LABELS;
  readonly actionLabels = CONSULTATION_ACTION_LABELS;
  statusBusy = false;
  readonly diabetesTypes = Object.keys(DIABETES_LABELS) as DiabetesType[];
  readonly patientId = Number(this.route.snapshot.paramMap.get('id'));

  patient = signal<Patient | null>(null);
  consultations = signal<Consultation[]>([]);
  showForm = signal(false);
  editing = signal(false);
  editData: PatientForm = {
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
  editError = '';
  form: ConsultationForm = emptyForm();
  error = '';
  formError = '';

  get isDoctor(): boolean {
    return this.auth.session?.role === 'DOCTOR';
  }

  get isAssistant(): boolean {
    return this.auth.session?.role === 'ASSISTANT';
  }

  ngOnInit(): void {
    this.patientService.get(this.patientId).subscribe({
      next: (patient) => this.patient.set(patient),
      error: () => (this.error = 'Patient introuvable.'),
    });
    this.loadConsultations();
  }

  loadConsultations(): void {
    this.consultationService.listForPatient(this.patientId).subscribe({
      next: (list) => this.consultations.set(list),
      error: () => (this.error = "Impossible de charger l'historique des consultations."),
    });
  }

  /** Assistants only: opens the form pre-filled with the current information. */
  startEdit(p: Patient): void {
    this.editData = {
      firstName: p.firstName,
      lastName: p.lastName,
      dateOfBirth: p.dateOfBirth,
      gender: p.gender ?? 'F',
      phone: p.phone ?? '',
      email: p.email ?? '',
      diabetesType: p.diabetesType ?? 'TYPE_2',
      pregnant: p.gender === 'F' ? p.pregnant ?? null : null,
      allergies: p.allergies ?? '',
      cin: p.cin ?? '',
      allergyStatus: p.allergyStatus ?? 'UNKNOWN',
      allergyEntries: (p.allergyEntries ?? []).map((a) => ({ ...a, name: a.name })),
      medicalHistory: p.medicalHistory ?? '',
      medicalConditions: p.medicalConditions ?? '',
      emergencyContactName: p.emergencyContactName ?? '',
      emergencyContactPhone: p.emergencyContactPhone ?? '',
      emergencyContactRelation: p.emergencyContactRelation ?? '',
    };
    this.editError = '';
    this.editing.set(true);
  }

  saveEdit(): void {
    this.patientService.update(this.patientId, { ...this.editData, cin: this.editData.cin?.trim() || null }).subscribe({
      next: (p) => {
        this.patient.set(p);
        this.editing.set(false);
      },
      error: (err) =>
        (this.editError =
          err.status === 403
            ? "Seule l'assistante peut modifier un dossier."
            : err.status === 409 && err.error?.message
              ? (err.error as DuplicateConflict).message
              : err.error?.message || 'Modification impossible. Vérifiez les champs.'),
    });
  }

  removePatient(p: Patient): void {
    if (!confirm(`Supprimer définitivement le dossier de ${p.firstName} ${p.lastName} ?`)) {
      return;
    }
    this.patientService.delete(p.id).subscribe({
      next: () => this.router.navigate(['/patients']),
      error: () => (this.error = 'Suppression impossible.'),
    });
  }

  toggleForm(): void {
    this.showForm.update((open) => !open);
    this.form = emptyForm();
    this.formError = '';
  }

  statusOf(c: Consultation): ConsultationStatus {
    return c.status ?? 'COMPLETED';
  }

  nextStatuses(c: Consultation): ConsultationStatus[] {
    return NEXT_STATUSES[this.statusOf(c)];
  }

  changeStatus(c: Consultation, status: ConsultationStatus): void {
    if (status === 'CANCELLED' && !confirm('Annuler cette consultation ?')) {
      return;
    }
    this.statusBusy = true;
    this.error = '';
    this.consultationService.changeStatus(c.id, status).subscribe({
      next: () => {
        this.statusBusy = false;
        this.loadConsultations();
      },
      error: (err) => {
        this.statusBusy = false;
        this.error =
          err.error?.message || err.error?.detail || 'Changement de statut refusé (vérifiez la date de la consultation).';
      },
    });
  }

  save(): void {
    this.consultationService.create(this.patientId, cleanForm(this.form)).subscribe({
      next: () => {
        this.showForm.set(false);
        this.form = emptyForm();
        this.formError = '';
        this.loadConsultations();
      },
      error: (err) =>
        (this.formError =
          err.error?.message || err.error?.detail || "Erreur lors de l'enregistrement. Vérifiez les champs (date et statut)."),
    });
  }

  remove(consultation: Consultation): void {
    if (!confirm('Supprimer cette consultation ?')) {
      return;
    }
    this.consultationService.delete(consultation.id).subscribe({
      next: () => this.loadConsultations(),
      error: () => (this.error = 'Suppression impossible.'),
    });
  }
}
