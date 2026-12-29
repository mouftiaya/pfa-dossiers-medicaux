import { DatePipe } from '@angular/common';
import { Component, HostListener, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';

import { AuthService } from '../auth/auth.service';
import {
  CONSULTATION_ACTION_LABELS,
  CONSULTATION_STATUS_LABELS,
  Consultation,
  ConsultationStatus,
  NEXT_STATUSES,
} from '../consultations/consultation.model';
import { ConsultationService } from '../consultations/consultation.service';
import { ConsultationOverview, DOCUMENT_TITLES, MedicalDocument } from '../consultations/clinical.model';
import { ClinicalService } from '../consultations/clinical.service';
import { PatientAlertsComponent } from '../alerts/patient-alerts.component';
import { GlucoseFollowupComponent } from '../glucose/glucose-followup.component';
import { ConsultationDocumentsComponent } from '../consultations/consultation-documents.component';
import { ConsultationEditorComponent } from '../consultations/consultation-editor.component';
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
import { IconComponent } from '../shared/icon.component';

type TabId = 'overview' | 'info' | 'medical' | 'glucose' | 'consultations' | 'documents';
const TAB_IDS: TabId[] = ['overview', 'info', 'medical', 'glucose', 'consultations', 'documents'];

@Component({
  selector: 'app-patient-detail',
  standalone: true,
  imports: [IconComponent, FormsModule, DatePipe, RouterLink, PatientAccountComponent, GlucoseFollowupComponent, PatientAlertsComponent, MeasurementsComponent, AllergySelectComponent, ConsultationEditorComponent, ConsultationDocumentsComponent],
  styles: [
    `
      .tabs { display: flex; gap: 4px; overflow-x: auto; border-bottom: 2px solid #e2e8f0; margin: 12px 0; scrollbar-width: thin; }
      .tabs button { background: none; color: #475569; border: 0; border-bottom: 3px solid transparent; border-radius: 0; padding: 10px 14px; white-space: nowrap; font-weight: 600; margin-bottom: -2px; }
      .tabs button:hover { color: #0f2a5c; background: #f1f5f9; }
      .tabs button.active { color: #0f2a5c; border-bottom-color: #0e7490; }
      .tabs .count { background: #e0f2fe; color: #075985; border-radius: 10px; padding: 0 7px; font-size: 12px; margin-left: 6px; }
      .consult { border: 1px solid #cbd5e1; border-radius: 10px; padding: 10px 14px; margin-bottom: 10px; background: #fff; }
      .consult.open { border-color: #0e7490; box-shadow: 0 0 0 2px #cffafe; }
      .consult .ref { font-weight: 700; color: #0f2a5c; }
      .consult .line { display: flex; flex-wrap: wrap; gap: 6px 16px; align-items: center; }
      .consult .meta { color: #475569; font-size: 14px; }
      .consult .details { border-top: 1px dashed #cbd5e1; margin-top: 10px; padding-top: 8px; }
      @media (max-width: 640px) { .tabs button { padding: 8px 10px; } }
    `,
  ],
  template: `
      <a class="back-link" routerLink="/patients" (click)="leave($event)">← Retour à la liste</a>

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
              <button class="secondary" (click)="startEdit(p)"><app-icon name="pencil" />Modifier</button>
              <button class="danger" (click)="removePatient(p)"><app-icon name="trash" />Supprimer le dossier</button>
            }
          </div>
        </div>

        <nav class="tabs" role="tablist" aria-label="Sections du dossier patient">
          @for (t of tabs(); track t.id) {
            <button type="button" role="tab" [class.active]="tab() === t.id" [attr.aria-selected]="tab() === t.id" (click)="select(t.id)">
              {{ t.label }}@if (t.id === 'consultations' && consultations().length) {<span class="count">{{ consultations().length }}</span>}
            </button>
          }
        </nav>

        @if (tab() === 'overview') {
          <div class="card">
            <h3 style="margin-top: 0">Vue d'ensemble</h3>
            <div class="info-grid">
              <div><span class="muted">Date de naissance</span><br />{{ p.dateOfBirth | date: 'dd/MM/yyyy' }}</div>
              <div><span class="muted">Sexe</span><br />{{ p.gender || '—' }}</div>
              <div><span class="muted">Téléphone</span><br />{{ p.phone || '—' }}</div>
              <div><span class="muted">Diabète</span><br />{{ p.diabetesType ? labels[p.diabetesType] : '—' }}</div>
              <div><span class="muted">Consultations</span><br />{{ consultations().length }}</div>
              <div>
                <span class="muted">Dernière consultation</span><br />
                @if (consultations()[0]; as last) {
                  {{ last.consultationDate | date: 'dd/MM/yyyy' }}
                } @else {
                  —
                }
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
          <app-patient-alerts [patientId]="p.id" />
        }

        @if (tab() === 'info') {
          <div class="card">
            <h3 style="margin-top: 0">Informations du patient</h3>
            <div class="info-grid">
              <div><span class="muted">Date de naissance</span><br />{{ p.dateOfBirth | date: 'dd/MM/yyyy' }}</div>
              <div><span class="muted">Sexe</span><br />{{ p.gender || '—' }}</div>
              <div><span class="muted">Téléphone</span><br />{{ p.phone || '—' }}</div>
              <div><span class="muted">E-mail</span><br />{{ p.email || '—' }}</div>
              <div><span class="muted">Diabète</span><br />{{ p.diabetesType ? labels[p.diabetesType] : '—' }}</div>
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
                <button type="submit" [disabled]="editForm.invalid"><app-icon name="save" />Enregistrer les modifications</button>
                <button type="button" class="secondary" (click)="editing.set(false)"><app-icon name="x" />Annuler</button>
              </div>
            </form>
          }

          @if (isAssistant) {
            <app-patient-account [patient]="p" />
          }
        }

        @if (tab() === 'medical' && isDoctor) {
          <app-measurements [patientId]="p.id" [consultations]="consultations()" />
        }

        @if (tab() === 'glucose') {
          <app-glucose-followup [patientId]="p.id" />
        }

        <!-- Consultations stay mounted (hidden) while another tab is shown: an unsaved form is never lost by switching tabs -->
        <div [hidden]="tab() !== 'consultations'">
          @if (!showForm() && !editTarget()) {
            <div class="toolbar">
              <h3 style="margin: 0">Consultations</h3>
              <span class="spacer"></span>
              @if (isDoctor) {
                <button (click)="openNew()"><app-icon name="plus" />Créer une nouvelle consultation</button>
              }
            </div>
          }
          @if (showForm()) {
            <app-consultation-editor [patient]="p" (saved)="onSaved()" (closed)="closeEditor()" (dirtyChange)="dirty = $event" />
          }
          @if (editTarget()) {
            <app-consultation-editor [patient]="p" [existing]="editTarget()" (saved)="onSaved()" (closed)="closeEditor()" (dirtyChange)="dirty = $event" />
          }

          @if (!showForm() && !editTarget()) {
            @for (c of consultations(); track c.id) {
              <div class="consult" [class.open]="openDocs() === c.id">
                <div class="line">
                  <span class="ref">{{ refOf(c) }}</span>
                  <span class="meta">
                    {{ c.consultationDate | date: 'dd/MM/yyyy' }}@if (c.appointmentTime) { — {{ c.appointmentTime.slice(0, 5) }} }
                  </span>
                  <span class="spacer"></span>
                  <span class="badge" [class.ok]="stateOf(c) === 'VALIDATED'" [class.warn]="stateOf(c) === 'DRAFT'" [class.danger]="stateOf(c) === 'CANCELLED'">
                    {{ stateLabel(c) }}
                  </span>
                </div>
                <div style="font-weight: 600; margin: 2px 0">{{ c.reason }}</div>
                <div class="line meta">
                  <span>Médecin : {{ c.createdBy }}</span>
                  @if (overviewOf(c)?.medicationCount) {
                    <span>{{ overviewOf(c)!.medicationCount }} médicament{{ overviewOf(c)!.medicationCount > 1 ? 's' : '' }}</span>
                  }
                  @if (overviewOf(c)?.testCount) {
                    <span>{{ overviewOf(c)!.testCount }} analyse{{ overviewOf(c)!.testCount > 1 ? 's' : '' }} demandée{{ overviewOf(c)!.testCount > 1 ? 's' : '' }}</span>
                  }
                  <span class="spacer"></span>
                  <button class="secondary" [attr.aria-expanded]="openDocs() === c.id" (click)="toggleDocs(c.id)"><app-icon name="eye" />
                    {{ openDocs() === c.id ? 'Masquer les détails' : 'Afficher les détails' }}
                  </button>
                </div>

                @if (openDocs() === c.id) {
                  <div class="details">
                    <div class="row-inline" style="margin-bottom: 6px">
                      @if (isDoctor && statusOf(c) !== 'CANCELLED') {
                        <button class="secondary" (click)="edit(c)"><app-icon name="pencil" />
                          {{ stateOf(c) === 'VALIDATED' ? 'Ouvrir la consultation (lecture seule, correction possible)' : 'Ouvrir / modifier' }}
                        </button>
                      }
                      @if (isDoctor) {
                        @for (next of nextStatuses(c); track next) {
                          <button class="secondary" [disabled]="statusBusy" (click)="changeStatus(c, next)">{{ actionLabels[next] }}</button>
                        }
                        <button class="danger" (click)="remove(c)"><app-icon name="trash" />Supprimer</button>
                      }
                    </div>
                    @if (c.symptoms) { <p><span class="muted">Symptômes :</span> {{ c.symptoms }}</p> }
                    @if (c.notes) { <p><span class="muted">Évaluation :</span> {{ c.notes }}</p> }
                    @if (c.observations) { <p><span class="muted">Observations :</span> {{ c.observations }}</p> }
                    @if (c.diagnosis) { <p><span class="muted">Diagnostic / conclusion :</span> {{ c.diagnosis }}</p> }
                    @if (c.treatment) { <p><span class="muted">Traitement :</span> {{ c.treatment }}</p> }
                    @if (c.recommendations) { <p><span class="muted">Recommandations :</span> {{ c.recommendations }}</p> }
                    @if (c.followUp || c.followUpDate) {
                      <p>
                        <span class="muted">Suivi :</span> {{ c.followUp }}@if (c.followUpDate) { (le {{ c.followUpDate | date: 'dd/MM/yyyy' }}) }
                      </p>
                    }
                    @if (c.completedAt) {
                      <p class="muted">Terminée par {{ c.completedBy }} le {{ c.completedAt | date: 'dd/MM/yyyy HH:mm' }}</p>
                    }
                    <app-consultation-documents [consultationId]="c.id" [patientId]="p.id" [role]="isDoctor ? 'DOCTOR' : 'ASSISTANT'" [refresh]="docsTick()" />
                  </div>
                }
              </div>
            } @empty {
              <p class="muted">Aucune consultation enregistrée pour ce patient.</p>
            }
          }
        </div>

        @if (tab() === 'documents') {
          <div class="card">
            <h3 style="margin-top: 0">Documents</h3>
            @if (docsError()) {
              <p class="error">{{ docsError() }}</p>
            }
            @for (d of patientDocs(); track d.id) {
              <div class="row-inline" style="padding: 6px 0; border-bottom: 1px solid #e2e8f0">
                <strong>{{ docTitles[d.type] }}</strong>
                <span class="muted">{{ refById(d.consultationId) }} · version {{ d.version }} · {{ d.createdAt | date: 'dd/MM/yyyy HH:mm' }}</span>
                <span class="spacer"></span>
                <button class="secondary" (click)="openConsultation(d.consultationId)"><app-icon name="pencil" />Ouvrir la consultation</button>
              </div>
            } @empty {
              @if (!docsError()) {
                <p class="muted">Aucun document validé pour ce patient.</p>
              }
            }
          </div>
        }
      }
  `,
})
export class PatientDetailComponent implements OnInit {
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private auth = inject(AuthService);
  private patientService = inject(PatientService);
  private consultationService = inject(ConsultationService);
  private clinical = inject(ClinicalService);

  readonly docTitles = DOCUMENT_TITLES;
  /** Selected section; kept in the URL (?tab=) so a refresh or a shared link opens the same section. */
  tab = signal<TabId>(this.initialTab());
  overview = signal<ConsultationOverview[]>([]);
  patientDocs = signal<MedicalDocument[]>([]);
  docsError = signal('');
  /** true while the consultation form holds unsaved changes. */
  dirty = false;

  tabs = computed<{ id: TabId; label: string }[]>(() => {
    const t: { id: TabId; label: string }[] = [
      { id: 'overview', label: "Vue d'ensemble" },
      { id: 'info', label: 'Informations du patient' },
    ];
    if (this.isDoctor) {
      t.push({ id: 'medical', label: 'Dossier médical' });
    }
    t.push({ id: 'glucose', label: 'Suivi glycémique' }, { id: 'consultations', label: 'Consultations' }, { id: 'documents', label: 'Documents' });
    return t;
  });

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
  editTarget = signal<Consultation | null>(null);
  openDocs = signal<number | null>(null);
  docsTick = signal(0);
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
  error = '';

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
    if (this.tab() === 'documents') {
      this.loadPatientDocs();
    }
  }

  loadConsultations(): void {
    this.consultationService.listForPatient(this.patientId).subscribe({
      next: (list) => this.consultations.set(list),
      error: (err) => (this.error = `Impossible de charger l'historique des consultations (GET /api/consultations?patientId=${this.patientId} → HTTP ${err.status}).`),
    });
    // counts and references for the compact cards; the history still works if this call fails
    this.clinical.overview(this.patientId).subscribe({ next: (o) => this.overview.set(o), error: () => this.overview.set([]) });
  }

  private initialTab(): TabId {
    const t = this.route.snapshot.queryParamMap.get('tab') as TabId | null;
    return t && TAB_IDS.includes(t) ? t : 'overview';
  }

  select(id: TabId): void {
    this.tab.set(id);
    void this.router.navigate([], { relativeTo: this.route, queryParams: { tab: id }, queryParamsHandling: 'merge', replaceUrl: true });
    if (id === 'documents') {
      this.loadPatientDocs();
    }
  }

  private loadPatientDocs(): void {
    this.docsError.set('');
    this.clinical.documentsOfPatient(this.patientId).subscribe({
      next: (docs) => this.patientDocs.set(docs.filter((d) => d.current && d.status === 'VALIDATED')),
      error: (err) => this.docsError.set(`Impossible de charger les documents (GET /api/documents?patientId=${this.patientId} → HTTP ${err.status}).`),
    });
  }

  overviewOf(c: Consultation): ConsultationOverview | undefined {
    return this.overview().find((o) => o.consultationId === c.id);
  }

  refOf(c: Consultation): string {
    return this.overviewOf(c)?.reference ?? `CS-${new Date(c.consultationDate).getFullYear()}-${String(c.id).padStart(6, '0')}`;
  }

  refById(id: number | null): string {
    const c = this.consultations().find((x) => x.id === id);
    return c ? this.refOf(c) : `Consultation ${id}`;
  }

  /** VALIDATED / DRAFT from the clinical record; CANCELLED from the visit workflow. */
  stateOf(c: Consultation): 'VALIDATED' | 'DRAFT' | 'CANCELLED' {
    if (this.statusOf(c) === 'CANCELLED') {
      return 'CANCELLED';
    }
    return this.overviewOf(c)?.recordStatus === 'VALIDATED' ? 'VALIDATED' : 'DRAFT';
  }

  stateLabel(c: Consultation): string {
    const s = this.stateOf(c);
    return s === 'VALIDATED' ? 'Validée' : s === 'CANCELLED' ? 'Annulée' : 'Brouillon';
  }

  openNew(): void {
    this.editTarget.set(null);
    this.openDocs.set(null);
    this.showForm.set(true);
  }

  /** Back to the compact history (the form is closed, never saved or deleted by this). */
  closeEditor(): void {
    this.showForm.set(false);
    this.editTarget.set(null);
    this.dirty = false;
    this.loadConsultations();
    this.docsTick.update((n) => n + 1);
  }

  onSaved(): void {
    this.loadConsultations();
  }

  openConsultation(id: number | null): void {
    if (id === null) {
      return;
    }
    this.select('consultations');
    this.openDocs.set(id);
    this.docsTick.update((n) => n + 1);
  }

  /** Leaving the patient page with unsaved consultation content asks first. */
  leave(event: Event): void {
    if (this.dirty && !confirm('Des modifications de consultation ne sont pas enregistrées. Quitter ce dossier ?')) {
      event.preventDefault();
    }
  }

  @HostListener('window:beforeunload', ['$event'])
  onBeforeUnload(event: BeforeUnloadEvent): void {
    if (this.dirty) {
      event.preventDefault();
    }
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

  toggleDocs(id: number): void {
    this.openDocs.update((v) => (v === id ? null : id));
    this.docsTick.update((n) => n + 1);
  }

  edit(c: Consultation): void {
    this.showForm.set(false);
    this.editTarget.set(null); // re-create the editor so it reloads the saved content
    setTimeout(() => this.editTarget.set(c));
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
