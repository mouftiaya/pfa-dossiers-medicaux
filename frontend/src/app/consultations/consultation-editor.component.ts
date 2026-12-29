import { Component, EventEmitter, Input, OnInit, Output, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Observable, concat, defer, last, of, switchMap } from 'rxjs';

import { Patient } from '../patients/patient.model';
import { ConsultationDocumentsComponent } from './consultation-documents.component';
import { ClinicalPayload, ClinicalRecord, LabPriority, LabTest, MedicationLine } from './clinical.model';
import { ClinicalService } from './clinical.service';
import { Consultation, ConsultationRequestBody } from './consultation.model';
import { ConsultationService } from './consultation.service';
import { IconComponent } from '../shared/icon.component';

function emptyMedication(): MedicationLine {
  return { medicationName: '', dosage: '', pharmaceuticalForm: '', route: '', frequency: '', duration: '', quantity: '', instructions: '', notes: '' };
}

const text = (v: string | null | undefined): string => v ?? '';
const orNull = (v: string): string | null => (v.trim() === '' ? null : v.trim());

interface Step {
  label: string;
  run: () => Observable<unknown>;
}

/**
 * Complete consultation form. The doctor enters everything once: clinical content, medications and laboratory tests.
 * "Enregistrer la consultation" saves every part, validates the consultation and shows the generated documents.
 * The consultation is created only once: if a step fails, the same button retries from the start without duplicates
 * (every save replaces the content of the same consultation, prescription and laboratory request).
 */
@Component({
  selector: 'app-consultation-editor',
  standalone: true,
  imports: [IconComponent, FormsModule, ConsultationDocumentsComponent],
  styles: [
    `
      fieldset { border: 0; padding: 0; margin: 0; min-width: 0; }
      h3.section { margin: 18px 0 6px; padding-bottom: 4px; border-bottom: 2px solid #0e7490; color: #0f2a5c; }
      .grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(210px, 1fr)); gap: 10px; }
      .full { grid-column: 1 / -1; }
      .med { border: 1px solid #cbd5e1; border-radius: 8px; padding: 10px; margin-bottom: 8px; background: #f8fbff; }
      .tests { display: grid; grid-template-columns: repeat(auto-fit, minmax(240px, 1fr)); gap: 10px; }
      .cat { border: 1px solid #cbd5e1; border-radius: 8px; padding: 8px 10px; }
      .cat h4 { margin: 0 0 4px; color: #0f2a5c; font-size: 13px; }
      .cat label { display: flex; gap: 6px; align-items: center; margin: 2px 0; font-weight: 400; }
      .banner { border-radius: 8px; padding: 8px 12px; margin: 8px 0; }
      .banner.ok { background: #ecfdf5; border: 1px solid #10b981; }
      .banner.warn { background: #fffbeb; border: 1px solid #f59e0b; }
    `,
  ],
  template: `
    <div class="card">
      <div class="toolbar">
        <h3 style="margin: 0">{{ consultationId() ? 'Consultation' + (number() ? ' ' + number() : '') : 'Nouvelle consultation' }}</h3>
        <span class="spacer"></span>
        <button type="button" class="secondary" (click)="requestClose()"><app-icon name="x" />Fermer</button>
      </div>

      @if (loadFailed()) {
        <p class="error">{{ loadFailed() }} L'enregistrement est désactivé pour ne pas écraser le contenu existant ; rechargez la page.</p>
      }

      @if (validated()) {
        <div class="banner ok">
          Consultation <strong>validée</strong>. Son contenu est figé ; pour corriger une erreur, utilisez la correction contrôlée
          (le motif est conservé dans l'historique).
          <button type="button" class="secondary" (click)="amend()" [disabled]="busy()"><app-icon name="pencil" />Corriger cette consultation</button>
        </div>
      }

      @if (validated() && consultationId(); as id) {
        <!-- right after saving, the generated documents are at the top: no scrolling to find them -->
        <app-consultation-documents [consultationId]="id" [patientId]="patient.id" role="DOCTOR" [refresh]="refreshTick()" />
      }

      <form (ngSubmit)="saveAndGenerate()" #f="ngForm" (input)="markDirty()" (change)="markDirty()">
        <fieldset [disabled]="validated() || busy()">
          <h3 class="section">A. Consultation</h3>
          <div class="grid">
            <div><label for="cDate">Date</label><input id="cDate" name="date" type="date" [(ngModel)]="date" required /></div>
            <div><label for="cTime">Heure</label><input id="cTime" name="time" type="time" [(ngModel)]="time" /></div>
            <div class="full"><label for="cReason">Motif de consultation</label><input id="cReason" name="reason" [(ngModel)]="reason" required maxlength="500" /></div>
            <div class="full"><label for="cMain">Plainte principale</label><textarea id="cMain" name="mainComplaint" rows="2" [(ngModel)]="c.mainComplaint"></textarea></div>
            <div class="full"><label for="cSym">Symptômes</label><textarea id="cSym" name="symptoms" rows="2" [(ngModel)]="symptoms"></textarea></div>
          </div>

          <h3 class="section">B. Antécédents</h3>
          <div class="grid">
            <div><label for="bType">Type de diabète / pathologie</label><input id="bType" name="diabetesType" [(ngModel)]="c.diabetesType" /></div>
            <div><label for="bDur">Durée d'évolution</label><input id="bDur" name="diabetesDuration" [(ngModel)]="c.diabetesDuration" placeholder="ex. 5 ans" /></div>
            <div class="full"><label for="bPers">Antécédents personnels</label><textarea id="bPers" name="personalHistory" rows="2" [(ngModel)]="c.personalHistory"></textarea></div>
            <div class="full"><label for="bFam">Antécédents familiaux</label><textarea id="bFam" name="familyHistory" rows="2" [(ngModel)]="c.familyHistory"></textarea></div>
            <div><label for="bAll">Allergies</label><input id="bAll" name="allergies" [(ngModel)]="c.allergies" /></div>
            <div><label for="bTrt">Traitement en cours</label><input id="bTrt" name="currentTreatment" [(ngModel)]="c.currentTreatment" /></div>
          </div>

          <h3 class="section">C. Examen clinique</h3>
          <div class="grid">
            <div><label for="xW">Poids (kg)</label><input id="xW" name="w" type="number" step="0.1" [(ngModel)]="c.weightKg" /></div>
            <div><label for="xH">Taille (cm)</label><input id="xH" name="h" type="number" step="0.1" [(ngModel)]="c.heightCm" /></div>
            <div><label>IMC (calculé)</label><input [value]="bmiPreview() ?? ''" disabled placeholder="auto" /></div>
            <div><label for="xS">Tension systolique</label><input id="xS" name="sys" type="number" [(ngModel)]="systolic" /></div>
            <div><label for="xD">Tension diastolique</label><input id="xD" name="dia" type="number" [(ngModel)]="diastolic" /></div>
            <div><label for="xP">Fréquence cardiaque (bpm)</label><input id="xP" name="hr" type="number" [(ngModel)]="c.heartRate" /></div>
            <div><label for="xG">Glycémie capillaire (mg/dL)</label><input id="xG" name="gly" type="number" [(ngModel)]="c.capillaryGlucoseMgDl" /></div>
            <div class="full"><label for="xO">Observations cliniques</label><textarea id="xO" name="clinicalObservations" rows="2" [(ngModel)]="c.clinicalObservations"></textarea></div>
          </div>

          <h3 class="section">D. Bilan biologique</h3>
          <p class="muted" style="margin: 0">
            Les résultats d'analyses déjà enregistrés et validés pour ce patient (HbA1c, glycémie, créatinine, lipides…) sont
            repris automatiquement dans le compte rendu avec leur unité, la référence du laboratoire et la date. Aucune valeur
            absente n'est inventée.
          </p>

          <h3 class="section">E. Évaluation médicale</h3>
          <div class="grid">
            <div class="full"><label for="eG">Équilibre glycémique</label><textarea id="eG" name="glycemicAssessment" rows="2" [(ngModel)]="c.glycemicAssessment"></textarea></div>
            <div class="full"><label for="eH">Hypo / hyperglycémies (si rapportées)</label><textarea id="eH" name="hypoHyper" rows="2" [(ngModel)]="c.hypoHyperHistory"></textarea></div>
            <div class="full"><label for="eA">Évaluation du médecin</label><textarea id="eA" name="assessment" rows="3" [(ngModel)]="c.assessment"></textarea></div>
            <div class="full"><label for="eC">Diagnostic / conclusion</label><textarea id="eC" name="conclusion" rows="2" [(ngModel)]="c.conclusion"></textarea></div>
          </div>

          <h3 class="section">F. Conduite à tenir</h3>
          <div class="grid">
            <div class="full"><label for="fR">Recommandations</label><textarea id="fR" name="recommendations" rows="2" [(ngModel)]="c.recommendations"></textarea></div>
            <div class="full"><label for="fT">Traitement</label><textarea id="fT" name="treatmentInstructions" rows="2" [(ngModel)]="c.treatmentInstructions"></textarea></div>
            <div><label for="fF">Suivi</label><input id="fF" name="followUp" [(ngModel)]="c.followUp" /></div>
            <div><label for="fN">Prochain rendez-vous</label><input id="fN" name="nextAppointment" type="date" [(ngModel)]="c.nextAppointment" /></div>
            <div class="full"><label for="fA">Instructions complémentaires</label><textarea id="fA" name="additionalNotes" rows="2" [(ngModel)]="c.additionalNotes"></textarea></div>
          </div>

          <h3 class="section">G. Ordonnance (médicaments)</h3>
          <p class="muted" style="margin: 0 0 6px">Sans médicament, aucune ordonnance n'est générée.</p>
          @for (m of meds(); track m; let i = $index) {
            <div class="med">
              <div class="grid">
                <div><label>Médicament</label><input [name]="'mn' + i" [attr.aria-label]="'Médicament ' + (i + 1)" [(ngModel)]="m.medicationName" /></div>
                <div><label>Dosage</label><input [name]="'md' + i" [attr.aria-label]="'Dosage ' + (i + 1)" [(ngModel)]="m.dosage" placeholder="ex. 850 mg" /></div>
                <div><label>Forme</label><input [name]="'mf' + i" [attr.aria-label]="'Forme ' + (i + 1)" [(ngModel)]="m.pharmaceuticalForm" placeholder="ex. Comprimé" /></div>
                <div><label>Voie</label><input [name]="'mr' + i" [attr.aria-label]="'Voie ' + (i + 1)" [(ngModel)]="m.route" placeholder="ex. Orale" /></div>
                <div><label>Posologie</label><input [name]="'mq' + i" [attr.aria-label]="'Posologie ' + (i + 1)" [(ngModel)]="m.frequency" /></div>
                <div><label>Durée</label><input [name]="'mu' + i" [attr.aria-label]="'Durée ' + (i + 1)" [(ngModel)]="m.duration" /></div>
                <div><label>Quantité</label><input [name]="'mc' + i" [attr.aria-label]="'Quantité ' + (i + 1)" [(ngModel)]="m.quantity" /></div>
                <div class="full"><label>Instructions</label><input [name]="'mi' + i" [attr.aria-label]="'Instructions ' + (i + 1)" [(ngModel)]="m.instructions" /></div>
              </div>
              <button type="button" class="secondary" (click)="removeMed(i)"><app-icon name="trash" />Retirer ce médicament</button>
            </div>
          }
          <button type="button" class="secondary" (click)="addMed()"><app-icon name="plus" />Ajouter un médicament</button>
          @if (meds().length > 0) {
            <div style="margin-top: 8px">
              <label for="gI">Instructions complémentaires de l'ordonnance</label>
              <textarea id="gI" name="rxInstructions" rows="2" [(ngModel)]="rxInstructions"></textarea>
            </div>
          }

          <h3 class="section">H. Demande d'analyses</h3>
          <p class="muted" style="margin: 0 0 6px">Cochez les analyses à demander. Sans analyse cochée, aucune demande n'est générée.</p>
          <div class="tests">
            @for (cat of categories(); track cat.name) {
              <div class="cat">
                <h4>{{ cat.name }}</h4>
                @for (t of cat.tests; track t.code) {
                  <label>
                    <input type="checkbox" [name]="'t_' + t.code" [checked]="selected().has(t.code)" (change)="toggleTest(t.code)" />
                    {{ t.label }}
                  </label>
                }
              </div>
            }
          </div>
          @if (selected().size > 0) {
            <div class="grid" style="margin-top: 8px">
              <div>
                <label for="hP">Priorité</label>
                <select id="hP" name="priority" [(ngModel)]="priority">
                  <option value="ROUTINE">Routine</option>
                  <option value="URGENT">Urgent</option>
                </select>
              </div>
              <div class="full"><label for="hI">Indication clinique</label><input id="hI" name="indication" [(ngModel)]="indication" /></div>
              <div class="full"><label for="hN">Instructions de prélèvement (ex. à jeun)</label><input id="hN" name="labInstructions" [(ngModel)]="labInstructions" /></div>
            </div>
          }
        </fieldset>

        @if (error()) {
          <div class="banner warn">
            <strong>{{ error() }}</strong>
            <div class="muted">Rien n'est dupliqué : vous pouvez simplement réessayer.</div>
          </div>
        }
        @if (progress()) {
          <p class="muted">{{ progress() }}</p>
        }
        @if (!validated()) {
          <div class="row-inline" style="margin-top: 12px">
            <button type="submit" [disabled]="f.invalid || busy() || loadFailed()"><app-icon name="save" />Enregistrer la consultation et générer les documents</button>
            <button type="button" class="secondary" [disabled]="busy() || f.invalid || loadFailed()" (click)="saveDraftOnly()"><app-icon name="save" />Enregistrer en brouillon</button>
          </div>
        }
      </form>

      @if (!validated() && consultationId(); as id) {
        <app-consultation-documents [consultationId]="id" [patientId]="patient.id" role="DOCTOR" [refresh]="refreshTick()" />
      }
    </div>
  `,
})
export class ConsultationEditorComponent implements OnInit {
  private clinical = inject(ClinicalService);
  private consultations = inject(ConsultationService);

  @Input({ required: true }) patient!: Patient;
  /** Existing consultation to open; null/undefined = new consultation. */
  @Input() existing: Consultation | null = null;
  @Output() saved = new EventEmitter<void>();
  @Output() closed = new EventEmitter<void>();
  /** true while the form holds changes that were not saved yet. */
  @Output() dirtyChange = new EventEmitter<boolean>();

  consultationId = signal<number | null>(null);
  number = signal<string | null>(null);
  validated = signal(false);
  busy = signal(false);
  /** Non-empty when the saved content could not be loaded: saving is blocked so nothing is overwritten with blanks. */
  loadFailed = signal('');
  private dirty = false;
  error = signal('');
  progress = signal('');
  refreshTick = signal(0);

  // legacy consultation fields
  date = new Date().toISOString().slice(0, 10);
  time = '';
  reason = '';
  symptoms = '';

  c: ClinicalPayloadForm = emptyClinical();
  systolic: number | null = null;
  diastolic: number | null = null;
  meds = signal<MedicationLine[]>([]);
  rxInstructions = '';
  catalogue = signal<LabTest[]>([]);
  selected = signal<Set<string>>(new Set());
  priority: LabPriority = 'ROUTINE';
  indication = '';
  labInstructions = '';

  categories = computed(() => {
    const map = new Map<string, { name: string; order: number; tests: LabTest[] }>();
    for (const t of this.catalogue()) {
      const entry = map.get(t.category) ?? { name: t.category, order: t.categoryOrder, tests: [] };
      entry.tests.push(t);
      map.set(t.category, entry);
    }
    return [...map.values()].sort((a, b) => a.order - b.order).map((e) => ({ ...e, tests: e.tests.sort((a, b) => a.testOrder - b.testOrder) }));
  });

  ngOnInit(): void {
    this.clinical.catalogue().subscribe({ next: (t) => this.catalogue.set(t), error: () => this.error.set("Le catalogue d'analyses n'a pas pu être chargé.") });
    if (this.existing) {
      this.loadExisting(this.existing);
    } else {
      // prefill with what the patient file already says (real data only, editable)
      this.c.allergies = text(this.patient.allergies);
      this.c.diabetesType = this.patient.diabetesType ? this.diabetesLabel(this.patient.diabetesType) : '';
    }
  }

  markDirty(): void {
    if (!this.dirty && !this.busy()) {
      this.dirty = true;
      this.dirtyChange.emit(true);
    }
  }

  private clean(): void {
    if (this.dirty) {
      this.dirty = false;
      this.dirtyChange.emit(false);
    }
  }

  /** "Fermer": asks before throwing away unsaved changes; the consultation itself is never modified by closing. */
  requestClose(): void {
    if (this.dirty && !confirm('Des modifications ne sont pas enregistrées. Quitter sans enregistrer ?')) {
      return;
    }
    this.clean();
    this.closed.emit();
  }

  /** BMI shown while typing (the server recomputes and stores its own value). */
  bmiPreview(): number | null {
    const w = this.c.weightKg;
    const h = this.c.heightCm;
    return w && h && w > 0 && h > 0 ? Math.round((w / ((h / 100) * (h / 100))) * 10) / 10 : null;
  }

  private diabetesLabel(type: string): string {
    return ({ TYPE_1: 'Type 1', TYPE_2: 'Type 2', GESTATIONAL: 'Gestationnel', OTHER: 'Autre' } as Record<string, string>)[type] ?? type;
  }

  private loadExisting(e: Consultation): void {
    this.consultationId.set(e.id);
    this.date = e.consultationDate;
    this.time = (e.appointmentTime ?? '').slice(0, 5);
    this.reason = e.reason;
    this.symptoms = text(e.symptoms);
    this.clinical.getClinical(e.id).subscribe({
      next: (r) => this.applyRecord(r),
      error: (err) => this.loadFailed.set(this.failure('GET', `/api/consultations/${e.id}/clinical`, err)),
    });
    this.clinical.getPrescription(e.id).subscribe({
      next: (rx) => {
        this.meds.set((rx?.items ?? []).map((i) => ({ ...emptyMedication(), ...stripNulls(i) })));
        this.rxInstructions = text(rx?.additionalInstructions);
      },
      error: (err) => this.loadFailed.set(this.failure('GET', `/api/consultations/${e.id}/prescription`, err)),
    });
    this.clinical.getLabRequest(e.id).subscribe({
      next: (lab) => {
        this.selected.set(new Set((lab?.tests ?? []).map((t) => t.code)));
        this.priority = lab?.priority ?? 'ROUTINE';
        this.indication = text(lab?.clinicalIndication);
        this.labInstructions = text(lab?.additionalInstructions);
      },
      error: (err) => this.loadFailed.set(this.failure('GET', `/api/consultations/${e.id}/lab-request`, err)),
    });
  }

  private failure(method: string, path: string, err: { status?: number }): string {
    return `Impossible de charger le contenu enregistré (${method} ${path} → ${err.status === 0 ? 'serveur injoignable' : 'HTTP ' + err.status}).`;
  }

  private applyRecord(r: ClinicalRecord): void {
    this.number.set(r.consultationNumber);
    this.validated.set(r.status === 'VALIDATED');
    const [sys, dia] = (r.bloodPressure ?? '').split('/').map((v) => Number(v.trim()));
    this.systolic = sys || null;
    this.diastolic = dia || null;
    this.c = {
      mainComplaint: text(r.mainComplaint), diabetesType: text(r.diabetesType), diabetesDuration: text(r.diabetesDuration),
      personalHistory: text(r.personalHistory), familyHistory: text(r.familyHistory), allergies: text(r.allergies),
      currentTreatment: text(r.currentTreatment), weightKg: r.weightKg, heightCm: r.heightCm, heartRate: r.heartRate,
      capillaryGlucoseMgDl: r.capillaryGlucoseMgDl, clinicalObservations: text(r.clinicalObservations),
      glycemicAssessment: text(r.glycemicAssessment), hypoHyperHistory: text(r.hypoHyperHistory), assessment: text(r.assessment),
      conclusion: text(r.conclusion), recommendations: text(r.recommendations), treatmentInstructions: text(r.treatmentInstructions),
      followUp: text(r.followUp), nextAppointment: r.nextAppointment ?? '', additionalNotes: text(r.additionalNotes),
    };
  }

  addMed(): void {
    this.meds.update((l) => [...l, emptyMedication()]);
  }

  removeMed(i: number): void {
    this.meds.update((l) => l.filter((_, idx) => idx !== i));
  }

  toggleTest(code: string): void {
    this.selected.update((s) => {
      const next = new Set(s);
      if (!next.delete(code)) {
        next.add(code);
      }
      return next;
    });
  }

  saveDraftOnly(): void {
    this.run(false);
  }

  saveAndGenerate(): void {
    this.run(true);
  }

  /** Doctor-confirmed correction of a validated consultation: back to draft, then validated again by "Enregistrer". */
  amend(): void {
    const id = this.consultationId();
    const reason = id ? prompt('Motif de la correction (conservé dans l\'historique) :')?.trim() : null;
    if (!id || !reason) {
      return;
    }
    this.busy.set(true);
    this.clinical.amend(id, reason).subscribe({
      next: (r) => {
        this.busy.set(false);
        this.applyRecord(r);
        this.refreshTick.update((n) => n + 1);
      },
      error: (err) => {
        this.busy.set(false);
        this.error.set(err.error?.message || err.error?.detail || 'Correction impossible.');
      },
    });
  }

  private clinicalBody(): ClinicalPayload {
    const c = this.c;
    return {
      mainComplaint: orNull(c.mainComplaint), diabetesType: orNull(c.diabetesType), diabetesDuration: orNull(c.diabetesDuration),
      personalHistory: orNull(c.personalHistory), familyHistory: orNull(c.familyHistory), allergies: orNull(c.allergies),
      currentTreatment: orNull(c.currentTreatment), weightKg: c.weightKg || null, heightCm: c.heightCm || null,
      bloodPressure: this.systolic && this.diastolic ? `${this.systolic}/${this.diastolic}` : null,
      heartRate: c.heartRate || null, capillaryGlucoseMgDl: c.capillaryGlucoseMgDl || null,
      clinicalObservations: orNull(c.clinicalObservations), glycemicAssessment: orNull(c.glycemicAssessment),
      hypoHyperHistory: orNull(c.hypoHyperHistory), assessment: orNull(c.assessment), conclusion: orNull(c.conclusion),
      recommendations: orNull(c.recommendations), treatmentInstructions: orNull(c.treatmentInstructions),
      followUp: orNull(c.followUp), nextAppointment: c.nextAppointment || null, additionalNotes: orNull(c.additionalNotes),
    };
  }

  /** Legacy consultation row (visit history): kept in step with the clinical content. */
  private consultationBody(status: 'IN_PROGRESS' | 'COMPLETED'): ConsultationRequestBody {
    const c = this.c;
    return {
      patientId: this.patient.id,
      consultationDate: this.date,
      reason: this.reason.trim(),
      notes: orNull(c.assessment),
      prescribedAnalyses: this.selected().size ? `${this.selected().size} analyse(s) demandée(s)` : null,
      diagnosis: orNull(c.conclusion),
      status,
      appointmentTime: this.time ? this.time + ':00' : null,
      symptoms: orNull(this.symptoms),
      observations: orNull(c.clinicalObservations),
      treatment: orNull(c.treatmentInstructions),
      recommendations: orNull(c.recommendations),
      followUp: orNull(c.followUp),
      followUpDate: c.nextAppointment || null,
    };
  }

  private run(generate: boolean): void {
    if (this.busy() || this.loadFailed()) {
      return;
    }
    this.busy.set(true);
    this.error.set('');
    const steps: Step[] = [
      {
        label: 'Enregistrement de la consultation',
        run: () => {
          const id = this.consultationId();
          if (id === null) {
            // created ONCE: the id is kept immediately so that a retry reuses it
            return this.consultations.createRaw(this.consultationBody(generate ? 'COMPLETED' : 'IN_PROGRESS')).pipe(
              switchMap((created) => {
                this.consultationId.set(created.id);
                return of(created);
              }),
            );
          }
          return this.consultations.updateRaw(id, this.consultationBody('COMPLETED'));
        },
      },
      { label: 'Contenu clinique', run: () => this.clinical.saveClinical(this.consultationId()!, this.clinicalBody()) },
      {
        label: 'Ordonnance',
        run: () => {
          const id = this.consultationId()!;
          const items = this.meds().filter((m) => m.medicationName.trim() !== '');
          return items.length
            ? this.clinical.savePrescription(id, items.map(cleanMed), orNull(this.rxInstructions), this.c.nextAppointment || null)
            : this.clinical.deletePrescription(id);
        },
      },
      {
        label: "Demande d'analyses",
        run: () => {
          const id = this.consultationId()!;
          const codes = [...this.selected()];
          return codes.length
            ? this.clinical.saveLabRequest(id, codes, this.priority, orNull(this.indication), orNull(this.labInstructions))
            : this.clinical.deleteLabRequest(id);
        },
      },
    ];
    if (generate) {
      steps.push({ label: 'Génération des documents', run: () => this.clinical.validate(this.consultationId()!) });
    }
    let current = '';
    concat(...steps.map((s) => defer(() => { current = s.label; this.progress.set(s.label + '…'); return s.run(); })))
      .pipe(last())
      .subscribe({
        next: () => {
          this.busy.set(false);
          this.progress.set('');
          this.clean();
          if (generate) {
            this.validated.set(true);
          }
          this.refreshTick.update((n) => n + 1);
          this.saved.emit();
          this.reloadNumber();
        },
        error: (err) => {
          this.busy.set(false);
          this.progress.set('');
          if (generate && err.status === 409 && current === 'Génération des documents') {
            // already validated (e.g. a previous attempt succeeded but the answer was lost): just show the documents
            this.validated.set(true);
            this.refreshTick.update((n) => n + 1);
            this.saved.emit();
            return;
          }
          const detail = err.error?.message || err.error?.detail || '';
          this.error.set(`Échec de l'étape « ${current} » ${detail ? ': ' + detail : ''}. Les documents n'ont pas été générés.`);
          if (this.consultationId() !== null) {
            this.saved.emit(); // the consultation row exists: refresh the history behind
          }
        },
      });
  }

  private reloadNumber(): void {
    const id = this.consultationId();
    if (id) {
      this.clinical.getClinical(id).subscribe({ next: (r) => this.number.set(r.consultationNumber), error: () => undefined });
    }
  }
}

type ClinicalPayloadForm = {
  mainComplaint: string; diabetesType: string; diabetesDuration: string; personalHistory: string; familyHistory: string;
  allergies: string; currentTreatment: string; weightKg: number | null; heightCm: number | null; heartRate: number | null;
  capillaryGlucoseMgDl: number | null; clinicalObservations: string; glycemicAssessment: string; hypoHyperHistory: string;
  assessment: string; conclusion: string; recommendations: string; treatmentInstructions: string; followUp: string;
  nextAppointment: string; additionalNotes: string;
};

function emptyClinical(): ClinicalPayloadForm {
  return {
    mainComplaint: '', diabetesType: '', diabetesDuration: '', personalHistory: '', familyHistory: '', allergies: '',
    currentTreatment: '', weightKg: null, heightCm: null, heartRate: null, capillaryGlucoseMgDl: null,
    clinicalObservations: '', glycemicAssessment: '', hypoHyperHistory: '', assessment: '', conclusion: '',
    recommendations: '', treatmentInstructions: '', followUp: '', nextAppointment: '', additionalNotes: '',
  };
}

function stripNulls<T extends object>(o: T): Partial<T> {
  return Object.fromEntries(Object.entries(o).filter(([, v]) => v !== null && v !== undefined)) as Partial<T>;
}

/** Empty strings are sent as null so the server stores nothing for them. */
function cleanMed(m: MedicationLine): MedicationLine {
  const out = { ...m } as Record<string, string | null>;
  for (const k of Object.keys(out)) {
    if (k !== 'medicationName' && (out[k] ?? '').trim() === '') {
      out[k] = null;
    }
  }
  return out as unknown as MedicationLine;
}
