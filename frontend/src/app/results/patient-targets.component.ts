import { DatePipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';

import { AuthService } from '../auth/auth.service';
import { DIABETES_LABELS, DiabetesType, Patient } from '../patients/patient.model';
import { PatientService } from '../patients/patient.service';
import {
  ReferenceData,
  TargetOverview,
  TargetRow,
  errorText,
  fmtNumber,
  intervalText,
} from './result.model';
import { ResultService } from './result.service';
import { IconComponent } from '../shared/icon.component';

interface TargetForm {
  targetMin: number | null;
  targetMax: number | null;
  criticalLow: number | null;
  criticalHigh: number | null;
  effectiveFrom: string;
  note: string;
}

/**
 * Therapeutic targets of ONE patient. The general targets come from documented guidelines (with their source) and
 * exist only for glycemia and HbA1c; every other parameter is compared with the laboratory reference interval.
 * The diabetologist can set an individual target, which always takes precedence. Assistants can read, not change.
 */
@Component({
  selector: 'app-patient-targets',
  standalone: true,
  imports: [IconComponent, FormsModule, DatePipe, RouterLink],
  template: `
    <a class="back-link" [routerLink]="['/patients', patientId]">← Dossier du patient</a>
    <div class="toolbar">
      <div>
        <h2>Objectifs thérapeutiques</h2>
        @if (patient(); as p) {
          <p class="muted" style="margin: 2px 0 0">{{ p.firstName }} {{ p.lastName }}</p>
        }
      </div>
    </div>

    @if (error) {
      <p class="error">{{ error }}</p>
    }

    @if (overview(); as o) {
      <div class="card context-bar">
        <strong>Dossier utilisé :</strong>
        @if (o.context.available) {
          <span>Âge {{ o.context.age !== null ? o.context.age + ' ans' : 'inconnu' }}</span>
          <span>· Diabète : {{ o.context.diabetesType ? diabetesLabel(o.context.diabetesType) : 'non renseigné' }}</span>
          @if (o.context.sex === 'F') {
            <span>· Grossesse : {{ o.context.pregnant === true ? 'oui' : o.context.pregnant === false ? 'non' : 'non renseignée' }}</span>
          }
        } @else {
          <span class="muted">dossier patient indisponible : aucune cible n'est appliquée.</span>
        }
      </div>
      <p class="alert info">
        La référence du laboratoire (population de référence) et l'objectif thérapeutique d'un patient avec diabète sont
        deux notions différentes : une valeur hors référence peut être dans la cible. Une cible individuelle définie ici
        remplace la recommandation générale. Le médecin reste responsable de l'interprétation.
      </p>

      @for (row of o.rows; track row.parameter.id) {
        <div class="card">
          <div class="toolbar">
            <h3 style="margin: 0">{{ row.parameter.label }} <span class="muted">({{ row.parameter.unit }})</span></h3>
            <span class="spacer"></span>
            @if (row.effective === 'INDIVIDUAL') {
              <span class="badge ok">Objectif du diabétologue</span>
            } @else if (row.effective === 'GUIDELINE') {
              <span class="badge info">Recommandation générale</span>
            } @else {
              <span class="badge">Référence du laboratoire seulement</span>
            }
          </div>

          @if (row.individual; as ind) {
            <p>
              <strong>{{ text(ind, row) }}</strong>
              @if (critText(ind, row); as c) {
                <span class="muted"> · seuils critiques {{ c }}</span>
              }
              <small class="interval-src">
                « {{ ind.note }} » · {{ ind.setBy }} le {{ ind.setAt | date: 'dd/MM/yyyy' }}
                @if (ind.effectiveFrom) { · en vigueur depuis le {{ ind.effectiveFrom | date: 'dd/MM/yyyy' }} }
              </small>
            </p>
          }
          @if (row.general; as g) {
            <p [class.muted]="row.effective === 'INDIVIDUAL'">
              Recommandation générale applicable : <strong>{{ genText(g, row) }}</strong>
              <small class="interval-src">
                {{ g.source }}@if (g.version) { ({{ g.version }}) }
                @if (!g.clinicianReviewed) { <span class="badge warn small">à valider par le médecin</span> }
                @if (g.note) { <br />{{ g.note }} }
              </small>
            </p>
          } @else if (row.explanation) {
            <p class="muted">{{ row.explanation }}</p>
          }

          @if (isDoctor) {
            @if (editing() === row.parameter.code) {
              <form class="target-form" #f="ngForm" (ngSubmit)="save(row)">
                <div>
                  <label [for]="'min' + row.parameter.code">Cible minimum ({{ row.parameter.unit }})</label>
                  <input [id]="'min' + row.parameter.code" name="min" type="number" step="any" min="0" [(ngModel)]="form.targetMin" />
                </div>
                <div>
                  <label [for]="'max' + row.parameter.code">Cible maximum ({{ row.parameter.unit }})</label>
                  <input [id]="'max' + row.parameter.code" name="max" type="number" step="any" min="0" [(ngModel)]="form.targetMax" />
                </div>
                <div>
                  <label [for]="'cl' + row.parameter.code">Critique bas</label>
                  <input [id]="'cl' + row.parameter.code" name="cl" type="number" step="any" min="0" [(ngModel)]="form.criticalLow" />
                </div>
                <div>
                  <label [for]="'ch' + row.parameter.code">Critique élevé</label>
                  <input [id]="'ch' + row.parameter.code" name="ch" type="number" step="any" min="0" [(ngModel)]="form.criticalHigh" />
                </div>
                <div>
                  <label [for]="'from' + row.parameter.code">En vigueur depuis</label>
                  <input [id]="'from' + row.parameter.code" name="from" type="date" [(ngModel)]="form.effectiveFrom" />
                </div>
                <div style="grid-column: 1 / -1">
                  <label [for]="'note' + row.parameter.code">Justification clinique (obligatoire)</label>
                  <input [id]="'note' + row.parameter.code" name="note" minlength="5" maxlength="500" required [(ngModel)]="form.note"
                         placeholder="Ex. : objectif assoupli, hypoglycémies sévères récentes" />
                </div>
                @if (formError) {
                  <p class="error" style="grid-column: 1 / -1">{{ formError }}</p>
                }
                <div class="row-inline" style="grid-column: 1 / -1">
                  <button type="submit" [disabled]="busy || f.invalid"><app-icon name="save" />Enregistrer l'objectif</button>
                  <button type="button" class="secondary" (click)="editing.set('')"><app-icon name="x" />Annuler</button>
                </div>
              </form>
            } @else {
              <p class="row-inline">
                <button class="secondary" (click)="startEdit(row)"><app-icon name="pencil" />
                  {{ row.individual ? "Modifier l'objectif" : "Définir un objectif individuel" }}
                </button>
                @if (row.individual) {
                  <button class="danger" (click)="clear(row)" [disabled]="busy"><app-icon name="trash" />Retirer l'objectif individuel</button>
                }
              </p>
            }
          }
        </div>
      }
    }

    <div class="card">
      <div class="toolbar">
        <h3 style="margin: 0">Sources des valeurs configurées</h3>
        <span class="spacer"></span>
        <button class="secondary" (click)="toggleReference()"><app-icon name="eye" />{{ showReference() ? 'Masquer' : 'Afficher' }}</button>
      </div>
      <p class="muted">
        Chaque intervalle porte sa source et sa version. « À valider » signifie qu'aucun médecin du cabinet ne l'a encore
        confirmé. L'intervalle imprimé sur le compte rendu du laboratoire prime toujours sur le catalogue.
      </p>
      @if (showReference() && reference(); as ref) {
        <h4>Intervalles de référence biologiques</h4>
        <table>
          <thead><tr><th>Paramètre</th><th>Population</th><th>Intervalle</th><th>Source</th></tr></thead>
          <tbody>
            @for (r of ref.referenceIntervals; track $index) {
              <tr>
                <td>{{ r.parameterLabel }}</td>
                <td>{{ r.population }}</td>
                <td>{{ interval(r.refMin, r.refMax, r.unit) }}</td>
                <td>
                  {{ r.source }} ({{ r.version }})
                  @if (!r.clinicianReviewed) { <span class="badge warn small">à valider</span> }
                </td>
              </tr>
            }
          </tbody>
        </table>
        <h4>Recommandations thérapeutiques générales (diabète)</h4>
        <table>
          <thead><tr><th>Paramètre</th><th>Contexte</th><th>Cible</th><th>Source</th></tr></thead>
          <tbody>
            @for (t of ref.clinicalTargets; track $index) {
              <tr>
                <td>{{ t.parameterLabel }}</td>
                <td>{{ context(t) }}</td>
                <td>{{ interval(t.targetMin, t.targetMax, t.unit) }}</td>
                <td>
                  {{ t.source }} ({{ t.version }})
                  @if (!t.clinicianReviewed) { <span class="badge warn small">à valider</span> }
                </td>
              </tr>
            }
          </tbody>
        </table>
      }
    </div>
  `,
})
export class PatientTargetsComponent implements OnInit {
  private route = inject(ActivatedRoute);
  private auth = inject(AuthService);
  private patientService = inject(PatientService);
  private resultService = inject(ResultService);

  readonly patientId = Number(this.route.snapshot.paramMap.get('id'));

  patient = signal<Patient | null>(null);
  overview = signal<TargetOverview | null>(null);
  reference = signal<ReferenceData | null>(null);
  showReference = signal(false);
  editing = signal('');
  form: TargetForm = this.emptyForm();
  busy = false;
  error = '';
  formError = '';

  get isDoctor(): boolean {
    return this.auth.session?.role === 'DOCTOR';
  }

  ngOnInit(): void {
    this.patientService.get(this.patientId).subscribe({ next: (p) => this.patient.set(p), error: () => undefined });
    this.load();
  }

  load(): void {
    this.resultService.targets(this.patientId).subscribe({
      next: (o) => this.overview.set(o),
      error: (err) => (this.error = errorText(err, 'Impossible de charger les objectifs.')),
    });
  }

  toggleReference(): void {
    this.showReference.update((v) => !v);
    if (this.showReference() && !this.reference()) {
      this.resultService.referenceData().subscribe({ next: (d) => this.reference.set(d), error: () => undefined });
    }
  }

  diabetesLabel(type: string): string {
    return DIABETES_LABELS[type as DiabetesType] ?? type;
  }

  text(t: { targetMin: number | null; targetMax: number | null }, row: TargetRow): string {
    return intervalText({ min: t.targetMin, max: t.targetMax }, row.parameter.unit);
  }

  genText(g: { targetMin: number | null; targetMax: number | null }, row: TargetRow): string {
    return this.text(g, row);
  }

  critText(t: { criticalLow: number | null; criticalHigh: number | null }, row: TargetRow): string {
    const parts: string[] = [];
    if (t.criticalLow !== null) {
      parts.push(`≤ ${fmtNumber(t.criticalLow)} ${row.parameter.unit}`);
    }
    if (t.criticalHigh !== null) {
      parts.push(`≥ ${fmtNumber(t.criticalHigh)} ${row.parameter.unit}`);
    }
    return parts.join(' ou ');
  }

  interval(min: number | null, max: number | null, unit: string): string {
    return intervalText({ min, max }, unit);
  }

  context(t: { diabetesType: string | null; ageMin: number | null; ageMax: number | null; pregnant: boolean | null }): string {
    const parts: string[] = [];
    parts.push(t.diabetesType && t.diabetesType !== 'ANY_DIABETES' ? this.diabetesLabel(t.diabetesType) : 'Diabète (tout type renseigné)');
    if (t.ageMin !== null || t.ageMax !== null) {
      parts.push(t.ageMax === null ? `≥ ${t.ageMin} ans` : t.ageMin === null ? `≤ ${t.ageMax} ans` : `${t.ageMin}–${t.ageMax} ans`);
    }
    if (t.pregnant !== null) {
      parts.push(t.pregnant ? 'grossesse' : 'hors grossesse');
    }
    return parts.join(', ');
  }

  startEdit(row: TargetRow): void {
    const ind = row.individual;
    const base = ind ?? (row.general ? { ...row.general, criticalLow: null, criticalHigh: null } : null);
    this.form = {
      targetMin: base?.targetMin ?? null,
      targetMax: base?.targetMax ?? null,
      criticalLow: ind?.criticalLow ?? null,
      criticalHigh: ind?.criticalHigh ?? null,
      effectiveFrom: ind?.effectiveFrom ?? new Date().toISOString().slice(0, 10),
      note: '',
    };
    this.formError = '';
    this.editing.set(row.parameter.code);
  }

  save(row: TargetRow): void {
    const f = this.form;
    if (f.targetMin === null && f.targetMax === null) {
      this.formError = 'Indiquez au moins une limite (minimum et/ou maximum).';
      return;
    }
    if (f.targetMin !== null && f.targetMax !== null && f.targetMin >= f.targetMax) {
      this.formError = 'Le minimum doit être inférieur au maximum.';
      return;
    }
    this.busy = true;
    this.formError = '';
    this.resultService
      .setTarget(this.patientId, row.parameter.code, {
        targetMin: f.targetMin,
        targetMax: f.targetMax,
        criticalLow: f.criticalLow,
        criticalHigh: f.criticalHigh,
        note: f.note.trim(),
        effectiveFrom: f.effectiveFrom || null,
      })
      .subscribe({
        next: () => {
          this.busy = false;
          this.editing.set('');
          this.load();
        },
        error: (err) => {
          this.busy = false;
          this.formError = errorText(err, "Enregistrement impossible.");
        },
      });
  }

  clear(row: TargetRow): void {
    if (!confirm(`Retirer l'objectif individuel pour ${row.parameter.label} ? La recommandation générale s'appliquera de nouveau (l'historique est conservé).`)) {
      return;
    }
    this.busy = true;
    this.resultService.clearTarget(this.patientId, row.parameter.code).subscribe({
      next: () => {
        this.busy = false;
        this.load();
      },
      error: (err) => {
        this.busy = false;
        this.error = errorText(err, 'Suppression impossible.');
      },
    });
  }

  private emptyForm(): TargetForm {
    return { targetMin: null, targetMax: null, criticalLow: null, criticalHigh: null, effectiveFrom: '', note: '' };
  }
}
