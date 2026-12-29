import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';

import { AiSuggestion, SUGGESTION_LABELS, StructuredSuggestion, parseStructured } from '../ai/ai.model';
import { AiService } from '../ai/ai.service';
import { AuthService } from '../auth/auth.service';
import {
  AnalysisParameter,
  FLAG_LABELS,
  LabResult,
  LabValue,
  MODE_LABELS,
  STATUS_LABELS,
  criticalText,
  errorText,
  fmtNumber,
  hasTechnicalProblem,
  valueRangeError,
} from './result.model';
import { InterpretationComponent, IntervalComponent } from './interpretation.component';
import { ResultService } from './result.service';
import { DIABETES_LABELS, DiabetesType } from '../patients/patient.model';
import { IconComponent } from '../shared/icon.component';

interface Row {
  parameterId: number | null;
  value: number | null;
  /** Unit written on the paper; empty = the catalogue unit. */
  unit: string;
  /** The laboratory's own reference interval, kept as printed (same unit as the value). */
  labRefMin: number | null;
  labRefMax: number | null;
  labRefText: string | null;
}

@Component({
  selector: 'app-result-detail',
  standalone: true,
  imports: [IconComponent, FormsModule, DatePipe, DecimalPipe, RouterLink, InterpretationComponent, IntervalComponent],
  template: `
    @if (result(); as r) {
      <a class="back-link" [routerLink]="['/patients', r.patientId, 'results']">← Résultats du patient</a>

      <div class="toolbar">
        <h2>Résultat du {{ r.resultDate | date: 'dd/MM/yyyy' }}</h2>
        <span class="badge" [class.ok]="r.status === 'VALIDATED'" [class.warn]="r.status !== 'VALIDATED'">
          {{ statusLabels[r.status] }}
        </span>
        <span class="spacer"></span>
        @if (r.hasFile) {
          <button class="secondary" (click)="openFile()"><app-icon name="eye" />Voir le document</button>
        }
        @if (r.status === 'PENDING_REVIEW') {
          <button class="danger" (click)="remove()"><app-icon name="trash" />Supprimer</button>
        }
      </div>

      @if (info) {
        <p class="alert info">{{ info }}</p>
      }
      @if (error) {
        <p class="error">{{ error }}</p>
      }
      @if (r.reviewNote) {
        <p class="alert warn"><strong>Correction demandée par le médecin :</strong> {{ r.reviewNote }}</p>
      }

      <div class="card">
        <div class="info-grid">
          <div><span class="muted">Source</span><br />{{ modeLabels[r.entryMode] }}</div>
          <div><span class="muted">Ajouté par</span><br />{{ r.uploadedBy }}</div>
          <div><span class="muted">Le</span><br />{{ r.uploadedAt | date: 'dd/MM/yyyy HH:mm' }}</div>
          <div>
            <span class="muted">Validé par</span><br />
            @if (r.validatedBy) {
              {{ r.validatedBy }} le {{ r.validatedAt | date: 'dd/MM/yyyy' }}
            } @else {
              —
            }
          </div>
        </div>
        @if (r.entryMode === 'AI_EXTRACTED' && r.status === 'PENDING_REVIEW') {
          <p class="muted">
            Ces valeurs ont été extraites automatiquement du document : comparez-les avec le document avant de les
            soumettre au médecin.
          </p>
        }
      </div>

      @if (r.patientContext; as c) {
        <div class="card context-bar">
          <strong>Contexte utilisé pour l'interprétation :</strong>
          @if (c.available) {
            <span>Âge {{ c.age !== null ? c.age + ' ans' : 'inconnu' }}</span>
            <span>· Diabète : {{ c.diabetesType ? diabetesLabel(c.diabetesType) : 'non renseigné' }}</span>
            @if (c.sex === 'F') {
              <span>· Grossesse : {{ c.pregnant === true ? 'oui' : c.pregnant === false ? 'non' : 'non renseignée' }}</span>
            }
          } @else {
            <span class="muted">dossier patient indisponible : aucune cible thérapeutique n'est appliquée.</span>
          }
          @if (isDoctor) {
            <a [routerLink]="['/patients', r.patientId, 'targets']">Objectifs individuels →</a>
          }
        </div>
      }

      <div class="card">
        <div class="toolbar">
          <h2>Valeurs</h2>
          <span class="spacer"></span>
          @if (r.status === 'PENDING_REVIEW' && !editing()) {
            <button class="secondary" (click)="startEdit(r)"><app-icon name="pencil" />Corriger les valeurs</button>
          }
        </div>

        @if (editing()) {
          @for (row of rows; track $index; let i = $index) {
            <div class="value-row">
              <select [name]="'param' + i" [(ngModel)]="row.parameterId">
                <option [ngValue]="null">Paramètre…</option>
                @for (p of catalogue(); track p.id) {
                  <option [ngValue]="p.id">{{ p.label }} ({{ p.unit }})</option>
                }
              </select>
              <input [name]="'value' + i" type="number" step="any" min="0" placeholder="Valeur" [(ngModel)]="row.value" />
              <select
                [name]="'unit' + i"
                [(ngModel)]="row.unit"
                (ngModelChange)="row.labRefMin = null; row.labRefMax = null; row.labRefText = null"
                aria-label="Unité écrite sur le document"
              >
                @for (u of unitsOf(row.parameterId); track u) {
                  <option [ngValue]="u">{{ u }}</option>
                }
              </select>
              <button type="button" class="danger" (click)="removeRow(i)" [disabled]="rows.length === 1" aria-label="Retirer cette ligne" title="Retirer cette ligne"><app-icon name="x" /></button>
            </div>
            @if (row.labRefText || row.labRefMin !== null || row.labRefMax !== null) {
              <p class="muted small-line">
                Intervalle du laboratoire conservé : {{ row.labRefText || labText(row) }}
              </p>
            }
            @if (rangeError(row); as msg) {
              <p class="error">{{ msg }}</p>
            }
          }
          <p><button type="button" class="secondary" (click)="addRow()"><app-icon name="plus" />Ajouter un paramètre</button></p>
          <button (click)="saveEdit()" [disabled]="busy || !rowsValid()"><app-icon name="save" />Enregistrer les corrections</button>
          <button class="secondary" (click)="editing.set(false)"><app-icon name="x" />Annuler</button>
        } @else {
          @if (r.values.length > 0) {
            <table>
              <thead>
                <tr>
                  <th>Paramètre</th>
                  <th>Valeur</th>
                  <th>Référence du laboratoire</th>
                  <th>Cible thérapeutique</th>
                  <th>Classification</th>
                </tr>
              </thead>
              <tbody>
                @for (v of r.values; track v.id) {
                  <tr>
                    <td>{{ v.parameter.label }}</td>
                    <td>
                      <strong [class]="'flag ' + v.flag">{{ v.value }}</strong>
                      <span class="muted">{{ v.parameter.unit }}</span>
                      @if (converted(v); as c) {
                        <small class="interval-src">écrit sur le document : {{ c }}</small>
                      }
                      @if (v.extracted) {
                        <small class="interval-src">lu automatiquement : à comparer au document</small>
                      }
                    </td>
                    <td>
                      <app-interval [interval]="v.interpretation?.reference" [unit]="v.parameter.unit" empty="Non disponible" />
                    </td>
                    <td>
                      <app-interval
                        [interval]="v.interpretation?.target"
                        [unit]="v.parameter.unit"
                        empty="Pas de cible spécifique : comparé à la référence"
                      />
                      @if (v.interpretation?.criticalLimits; as cl) {
                        <small class="interval-src">
                          Seuils critiques : {{ criticalOf(cl, v.parameter.unit) }}
                        </small>
                      }
                    </td>
                    <td>
                      <app-interpretation [value]="v.interpretation" [flag]="v.flag" />
                    </td>
                  </tr>
                }
              </tbody>
            </table>
          } @else {
            <p class="muted">
              Aucune valeur enregistrée. Utilisez « Corriger les valeurs » pour les saisir à partir du document.
            </p>
          }
        }
      </div>

      @if (isDoctor && r.status === 'PENDING_REVIEW' && !editing()) {
        <div class="card">
          <h2>Validation</h2>
          <p class="muted">
            Une fois validé, le résultat entre dans l'historique, les graphiques et l'analyse par l'IA. Il ne pourra
            plus être modifié.
          </p>
          @if (hasInvalid(r)) {
            <p class="alert warn">
              Ce résultat contient une valeur techniquement impossible ou une unité non reconnue (probable erreur de
              saisie ou d'extraction). Renvoyez-le pour correction : il ne peut pas être validé en l'état.
            </p>
          }
          @if (hasCritical(r)) {
            <p class="alert warn">
              Valeur critique détectée : c'est une alerte médicale, pas une erreur technique. Vérifiez-la ; une alerte
              sera envoyée après la validation. L'interprétation finale reste la vôtre.
            </p>
          }
          <button (click)="validate()" [disabled]="busy || r.values.length === 0 || hasInvalid(r)" class="success"><app-icon name="check" />
            Valider ce résultat
          </button>

          <label for="note">Ou renvoyer pour correction</label>
          <textarea id="note" name="note" rows="2" [(ngModel)]="note" placeholder="Que faut-il corriger ?"></textarea>
          <p>
            <button class="secondary" (click)="requestCorrection()" [disabled]="busy || !note.trim()"><app-icon name="pencil" />
              Demander une correction
            </button>
          </p>
        </div>
      }

      @if (isDoctor && r.status === 'VALIDATED') {
        <div class="card">
          <div class="toolbar">
            <h2>Aide à l'interprétation (IA)</h2>
            <span class="spacer"></span>
            <button (click)="askAi()" [disabled]="aiBusy"><app-icon name="sparkles" />
              {{ aiButtonLabel() }}
            </button>
          </div>
          <p class="alert info">
            Les suggestions sont une aide à l'interprétation. La décision médicale finale vous appartient.
            @if (r.consultationId) {
              Le diagnostic retenu sera enregistré dans la consultation liée.
            } @else {
              Aucune consultation n'est liée à ce résultat : le diagnostic retenu reste enregistré avec la suggestion.
            }
          </p>
          @if (aiError) {
            <p class="error">{{ aiError }}</p>
          }

          @for (s of suggestions(); track s.id) {
            <div class="suggestion">
              <div class="consultation-head">
                <strong>{{ s.createdAt | date: 'dd/MM/yyyy HH:mm' }}</strong>
                <span
                  class="badge"
                  [class.warn]="s.status === 'PENDING'"
                  [class.ok]="s.status === 'APPROVED' || s.status === 'MODIFIED'"
                  [class.danger]="s.status === 'REJECTED'"
                  >{{ suggestionLabels[s.status] }}</span
                >
                <span class="spacer"></span>
                <span class="muted">Données disponibles : {{ s.confidence * 100 | number: '1.0-0' }} %</span>
              </div>
              @if (structuredOf(s); as st) {
                <div class="suggestion-structured">
                  <p><strong>{{ st.summary }}</strong></p>
                  @if (st.abnormalValues.length) {
                    <h4>Valeurs anormales</h4>
                    <ul>
                      @for (v of st.abnormalValues; track v.code) {
                        <li>{{ v.label }} : {{ v.value }} {{ v.unit }} @if (v.flag) { <span class="badge warn">{{ v.flag }}</span> }</li>
                      }
                    </ul>
                  }
                  @if (st.findings.length) {
                    <h4>Constats</h4>
                    <ul>@for (x of st.findings; track x) { <li>{{ x }}</li> }</ul>
                  }
                  @if (st.trends.length) {
                    <h4>Évolution par rapport aux résultats précédents</h4>
                    <ul>@for (x of st.trends; track x) { <li>{{ x }}</li> }</ul>
                  }
                  @if (st.clinicalSignificance.length) {
                    <h4>Signification possible (à interpréter par le médecin)</h4>
                    <ul>@for (x of st.clinicalSignificance; track x) { <li>{{ x }}</li> }</ul>
                  }
                  @if (st.questionsForDoctor.length) {
                    <h4>Questions à poser au patient</h4>
                    <ul>@for (x of st.questionsForDoctor; track x) { <li>{{ x }}</li> }</ul>
                  }
                  @if (st.followUpTopics.length) {
                    <h4>Points de suivi à envisager</h4>
                    <ul>@for (x of st.followUpTopics; track x) { <li>{{ x }}</li> }</ul>
                  }
                  @if (st.warnings.length) {
                    <h4>Avertissements</h4>
                    <div class="warnbox"><ul>@for (x of st.warnings; track x) { <li>{{ x }}</li> }</ul></div>
                  }
                  @if (st.missingInformation.length || st.limitations.length) {
                    <details>
                      <summary>Informations manquantes et limites de l'analyse</summary>
                      <ul>
                        @for (x of st.missingInformation; track x) { <li>{{ x }}</li> }
                        @for (x of st.limitations; track x) { <li>{{ x }}</li> }
                      </ul>
                    </details>
                  }
                </div>
                <details>
                  <summary>Texte complet de la suggestion</summary>
                  <p class="pre">{{ s.suggestedDiagnosis }}</p>
                </details>
              } @else {
                <p class="pre">{{ s.suggestedDiagnosis }}</p>
              }

              @if (s.status === 'PENDING') {
                @if (modifyingId() === s.id) {
                  <label for="modify">Diagnostic retenu</label>
                  <textarea id="modify" name="modify" rows="3" [(ngModel)]="modifyText"></textarea>
                  <p>
                    <button (click)="decide(s, 'MODIFY')" [disabled]="aiBusy || !modifyText.trim()"><app-icon name="save" />
                      Enregistrer ma version
                    </button>
                    <button class="secondary" (click)="modifyingId.set(null)"><app-icon name="x" />Annuler</button>
                  </p>
                } @else {
                  <p>
                    <button (click)="decide(s, 'APPROVE')" [disabled]="aiBusy" class="success"><app-icon name="check" />Valider</button>
                    <button class="secondary" (click)="startModify(s)"><app-icon name="pencil" />Modifier</button>
                    <button class="danger" (click)="decide(s, 'REJECT')" [disabled]="aiBusy"><app-icon name="x-circle" />Rejeter</button>
                  </p>
                }
              } @else {
                <p class="muted">
                  Décision de {{ s.decidedBy }} le {{ s.decidedAt | date: 'dd/MM/yyyy HH:mm' }}.
                  @if (s.finalDiagnosis) {
                    <br /><strong>Diagnostic retenu :</strong> <span class="pre">{{ s.finalDiagnosis }}</span>
                  }
                </p>
              }
            </div>
          } @empty {
            <p class="muted">Aucune analyse demandée pour ce résultat.</p>
          }
        </div>
      }
    } @else if (error) {
      <p class="error">{{ error }}</p>
    }
  `,
})
export class ResultDetailComponent implements OnInit {
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private auth = inject(AuthService);
  private resultService = inject(ResultService);
  private aiService = inject(AiService);

  readonly id = Number(this.route.snapshot.paramMap.get('id'));
  readonly flagLabels = FLAG_LABELS;
  readonly statusLabels = STATUS_LABELS;
  readonly modeLabels = MODE_LABELS;
  readonly suggestionLabels = SUGGESTION_LABELS;

  structuredOf(s: AiSuggestion): StructuredSuggestion | null {
    return parseStructured(s);
  }
  readonly critical = criticalText;

  result = signal<LabResult | null>(null);
  catalogue = signal<AnalysisParameter[]>([]);
  suggestions = signal<AiSuggestion[]>([]);
  editing = signal(false);
  modifyingId = signal<number | null>(null);

  rows: Row[] = [];
  note = '';
  modifyText = '';
  busy = false;
  aiBusy = false;
  error = '';
  aiError = '';
  info = '';

  aiButtonLabel(): string {
    if (this.aiBusy) {
      return 'Analyse…';
    }
    return this.suggestions().length > 0 ? "Relancer l'analyse" : "Analyser avec l'IA";
  }

  /** Only a technical problem (impossible value, unknown unit) blocks the validation. */
  hasInvalid(result: LabResult): boolean {
    return result.values.some((v) => hasTechnicalProblem(v));
  }

  hasCritical(result: LabResult): boolean {
    return result.values.some((v) => v.interpretation?.critical);
  }

  diabetesLabel(type: string): string {
    return DIABETES_LABELS[type as DiabetesType] ?? type;
  }

  /** "mg/dL : 115" when the value was converted from another unit. */
  converted(v: LabValue): string {
    const unit = v.enteredUnit;
    if (!unit || unit.toLowerCase() === v.parameter.unit.toLowerCase() || v.enteredValue == null) {
      return '';
    }
    return `${fmtNumber(v.enteredValue)} ${unit}`;
  }

  criticalOf(limits: { min: number | null; max: number | null }, unit: string): string {
    const parts: string[] = [];
    if (limits.min !== null) {
      parts.push(`≤ ${fmtNumber(limits.min)} ${unit}`);
    }
    if (limits.max !== null) {
      parts.push(`≥ ${fmtNumber(limits.max)} ${unit}`);
    }
    return parts.join(' ou ');
  }

  unitsOf(parameterId: number | null): string[] {
    const p = this.catalogue().find((c) => c.id === parameterId);
    return p ? (p.supportedUnits?.length ? p.supportedUnits : [p.unit]) : [''];
  }

  labText(row: Row): string {
    return [row.labRefMin, row.labRefMax].map((n) => (n === null ? '?' : fmtNumber(n))).join(' – ');
  }

  get isDoctor(): boolean {
    return this.auth.session?.role === 'DOCTOR';
  }

  ngOnInit(): void {
    // Message sent by the upload page (what the extraction found)
    const state = history.state as { message?: string } | null;
    this.info = state?.message ?? '';

    this.resultService.parameters().subscribe({ next: (list) => this.catalogue.set(list) });
    this.load();
  }

  load(): void {
    this.resultService.get(this.id).subscribe({
      next: (result) => {
        this.result.set(result);
        if (this.isDoctor && result.status === 'VALIDATED') {
          this.loadSuggestions();
        }
      },
      error: (err) => (this.error = errorText(err, 'Résultat introuvable.')),
    });
  }

  // ---------- correction (assistant or doctor, while pending) ----------

  startEdit(result: LabResult): void {
    this.rows =
      result.values.length > 0
        ? result.values.map((v) => ({
            parameterId: v.parameter.id,
            // the correction is made in the catalogue unit (the value shown in the table)
            value: v.value,
            unit: v.parameter.unit,
            labRefMin: v.interpretation?.reference?.origin === 'LAB_REPORT' ? v.interpretation.reference.min : null,
            labRefMax: v.interpretation?.reference?.origin === 'LAB_REPORT' ? v.interpretation.reference.max : null,
            labRefText: v.labRefText ?? null,
          }))
        : [this.emptyRow()];
    this.error = '';
    this.editing.set(true);
  }

  addRow(): void {
    this.rows.push(this.emptyRow());
  }

  private emptyRow(): Row {
    return { parameterId: null, value: null, unit: '', labRefMin: null, labRefMax: null, labRefText: null };
  }

  removeRow(index: number): void {
    this.rows.splice(index, 1);
  }

  /** Message shown under a row whose value is impossible for its parameter. */
  rangeError(row: Row): string {
    const p = this.catalogue().find((c) => c.id === row.parameterId);
    // The limits are in the catalogue unit: the value is checked as typed only when no other unit is chosen.
    if (!p || (row.unit && row.unit !== p.unit)) {
      return '';
    }
    return valueRangeError(this.catalogue(), row.parameterId, row.value);
  }

  rowsValid(): boolean {
    const ids = this.rows.map((r) => r.parameterId);
    return (
      this.rows.every((r) => r.parameterId !== null && r.value !== null && r.value >= 0 && !this.rangeError(r)) &&
      new Set(ids).size === ids.length
    );
  }

  saveEdit(): void {
    this.busy = true;
    this.error = '';
    this.info = '';
    const values = this.rows.map((r) => ({
      parameterId: r.parameterId as number,
      value: r.value as number,
      unit: r.unit || null,
      labRefMin: r.labRefMin,
      labRefMax: r.labRefMax,
      labRefText: r.labRefText,
    }));
    this.resultService.replaceValues(this.id, values).subscribe({
      next: (result) => {
        this.busy = false;
        this.editing.set(false);
        this.result.set(result);
      },
      error: (err) => {
        this.busy = false;
        this.error = errorText(err, 'Enregistrement impossible.');
      },
    });
  }

  // ---------- doctor: validation ----------

  validate(): void {
    if (!confirm('Valider ce résultat ? Il ne pourra plus être modifié.')) {
      return;
    }
    this.busy = true;
    this.error = '';
    this.info = '';
    this.resultService.validate(this.id).subscribe({
      next: (result) => {
        this.busy = false;
        this.result.set(result);
        this.loadSuggestions();
      },
      error: (err) => {
        this.busy = false;
        // The server says exactly which value blocks the validation (impossible value, unknown unit)
        this.error = err.status === 409 && err.error?.message ? err.error.message : errorText(err, 'Validation impossible.');
      },
    });
  }

  requestCorrection(): void {
    this.busy = true;
    this.error = '';
    this.resultService.requestCorrection(this.id, this.note.trim()).subscribe({
      next: (result) => {
        this.busy = false;
        this.note = '';
        this.result.set(result);
      },
      error: (err) => {
        this.busy = false;
        this.error = errorText(err, 'Envoi impossible.');
      },
    });
  }

  remove(): void {
    const patientId = this.result()?.patientId;
    if (!confirm('Supprimer ce résultat ?')) {
      return;
    }
    this.resultService.delete(this.id).subscribe({
      next: () => this.router.navigate(['/patients', patientId, 'results']),
      error: (err) => (this.error = errorText(err, 'Suppression impossible.')),
    });
  }

  openFile(): void {
    this.resultService.file(this.id).subscribe({
      next: (blob) => {
        const url = URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.target = '_blank';
        link.rel = 'noopener';
        link.click();
        setTimeout(() => URL.revokeObjectURL(url), 60_000);
      },
      error: (err) => (this.error = errorText(err, 'Document introuvable.')),
    });
  }

  // ---------- doctor: AI suggestions ----------

  loadSuggestions(): void {
    this.aiService.forResult(this.id).subscribe({
      next: (list) => this.suggestions.set(list),
      error: () => (this.aiError = "Le service d'IA n'est pas joignable."),
    });
  }

  askAi(): void {
    const result = this.result();
    if (!result) {
      return;
    }
    this.aiBusy = true;
    this.aiError = '';
    this.aiService.analyse(result.id, result.consultationId).subscribe({
      next: () => {
        this.aiBusy = false;
        this.loadSuggestions();
      },
      error: (err) => {
        this.aiBusy = false;
        this.aiError = err.status === 502 ? "Le service d'IA est indisponible." : errorText(err, 'Analyse impossible.');
      },
    });
  }

  startModify(suggestion: AiSuggestion): void {
    this.modifyText = suggestion.suggestedDiagnosis;
    this.modifyingId.set(suggestion.id);
  }

  decide(suggestion: AiSuggestion, decision: 'APPROVE' | 'MODIFY' | 'REJECT'): void {
    if (decision === 'REJECT' && !confirm('Rejeter cette suggestion ?')) {
      return;
    }
    this.aiBusy = true;
    this.aiError = '';
    const text = decision === 'MODIFY' ? this.modifyText.trim() : null;
    this.aiService.decide(suggestion.id, decision, text).subscribe({
      next: () => {
        this.aiBusy = false;
        this.modifyingId.set(null);
        this.loadSuggestions();
      },
      error: (err) => {
        this.aiBusy = false;
        this.aiError = err.status === 502 ? 'Consultation ou service indisponible.' : errorText(err, 'Décision non enregistrée.');
      },
    });
  }
}
