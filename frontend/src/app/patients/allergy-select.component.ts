import { Component, OnInit, computed, inject, model, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import {
  ALLERGY_CATEGORY_LABELS,
  ALLERGY_SEVERITY_LABELS,
  AllergyCatalogueEntry,
  AllergyEntry,
  AllergySeverity,
  AllergyStatus,
} from './patient.model';
import { PatientService } from './patient.service';
import { IconComponent } from '../shared/icon.component';

/**
 * Searchable multi-select of allergies (optional). Nothing is selected by default. "Non renseigné" (information not
 * collected yet) is kept different from "Aucune allergie connue" (explicitly none).
 */
@Component({
  selector: 'app-allergy-select',
  standalone: true,
  imports: [IconComponent, FormsModule],
  styles: [
    `
      .picker { border: 1px solid #cbd5e1; border-radius: 8px; max-height: 190px; overflow: auto; margin-top: 4px; background: #fff; }
      .picker .cat { font-size: 12px; font-weight: 600; color: #475569; padding: 6px 10px 2px; }
      .picker button { display: block; width: 100%; text-align: left; background: none; border: 0; color: inherit; padding: 5px 10px; cursor: pointer; font: inherit; }
      .picker button:hover { background: #eef2ff; }
      .row { display: grid; grid-template-columns: 1.4fr 1.4fr 1fr auto auto; gap: 8px; align-items: center; margin-top: 6px; }
      .row .name { font-weight: 600; }
      .tools { display: flex; gap: 8px; margin-top: 6px; flex-wrap: wrap; align-items: center; }
      @media (max-width: 700px) { .row { grid-template-columns: 1fr 1fr; } }
    `,
  ],
  template: `
    <div class="tools">
      <select name="allergyStatusSelect" [ngModel]="statusChoice()" (ngModelChange)="onStatus($event)" [disabled]="entries().length > 0">
        <option value="UNKNOWN">Non renseigné</option>
        <option value="NONE_KNOWN">Aucune allergie connue</option>
        <option value="KNOWN" disabled>Allergies connues (choisir ci-dessous)</option>
      </select>
      <input
        name="allergySearch"
        placeholder="Rechercher une allergie…"
        [ngModel]="query()"
        (ngModelChange)="query.set($event)"
        autocomplete="off"
        style="flex: 1; min-width: 180px"
      />
    </div>

    @if (query().trim()) {
      <div class="picker">
        @for (group of groups(); track group.category) {
          <div class="cat">{{ categoryLabels[group.category] || group.category }}</div>
          @for (e of group.items; track e.code) {
            <button type="button" (click)="pick(e)">{{ e.label }}</button>
          }
        } @empty {
          <div class="muted" style="padding: 8px 10px">Aucun résultat dans la liste.</div>
        }
      </div>
      <div class="tools">
        <input name="otherAllergy" placeholder="Autre allergie (texte libre)" [ngModel]="other()" (ngModelChange)="other.set($event)" />
        <button type="button" class="secondary" (click)="addOther()" [disabled]="!other().trim()"><app-icon name="plus" />Ajouter « Autre »</button>
      </div>
    }

    @for (a of entries(); track $index) {
      <div class="row">
        <span class="name">{{ a.name }}</span>
        <input [name]="'reaction' + $index" placeholder="Réaction (facultatif)" [ngModel]="a.reaction ?? ''" (ngModelChange)="patch($index, { reaction: $event || null })" />
        <select [name]="'severity' + $index" [ngModel]="a.severity ?? ''" (ngModelChange)="patch($index, { severity: $event || null })">
          <option value="">Gravité ?</option>
          @for (s of severities; track s) {
            <option [value]="s">{{ severityLabels[s] }}</option>
          }
        </select>
        <label style="white-space: nowrap">
          <input type="checkbox" [name]="'confirmed' + $index" [ngModel]="a.confirmed" (ngModelChange)="patch($index, { confirmed: $event })" /> Confirmée
        </label>
        <button type="button" class="secondary" (click)="remove($index)" aria-label="Retirer"><app-icon name="x" /></button>
      </div>
    }
  `,
})
export class AllergySelectComponent implements OnInit {
  private patients = inject(PatientService);

  entries = model<AllergyEntry[]>([]);
  status = model<AllergyStatus>('UNKNOWN');

  readonly categoryLabels = ALLERGY_CATEGORY_LABELS;
  readonly severityLabels = ALLERGY_SEVERITY_LABELS;
  readonly severities = Object.keys(ALLERGY_SEVERITY_LABELS) as AllergySeverity[];

  catalogue = signal<AllergyCatalogueEntry[]>([]);
  query = signal('');
  other = signal('');

  statusChoice = computed<AllergyStatus>(() => (this.entries().length ? 'KNOWN' : this.status()));

  groups = computed(() => {
    const q = this.query().trim().toLowerCase();
    const taken = new Set(this.entries().map((e) => e.code).filter((c) => c && c !== 'OTHER'));
    const map = new Map<string, AllergyCatalogueEntry[]>();
    for (const e of this.catalogue()) {
      if (taken.has(e.code) || !e.label.toLowerCase().includes(q)) {
        continue;
      }
      map.set(e.category, [...(map.get(e.category) ?? []), e]);
    }
    return [...map].map(([category, items]) => ({ category, items }));
  });

  ngOnInit(): void {
    this.patients.allergyCatalogue().subscribe({ next: (c) => this.catalogue.set(c), error: () => undefined });
  }

  onStatus(value: AllergyStatus): void {
    this.status.set(value);
  }

  pick(e: AllergyCatalogueEntry): void {
    if (e.other) {
      this.other.set('');
      const text = prompt(`${e.label} : précisez`)?.trim();
      if (!text) {
        return;
      }
      this.add({ code: e.code, name: text, reaction: null, severity: null, confirmed: false });
    } else {
      this.add({ code: e.code, name: e.label, reaction: null, severity: null, confirmed: false });
    }
    this.query.set('');
  }

  addOther(): void {
    const text = this.other().trim();
    if (text) {
      this.add({ code: null, name: text, reaction: null, severity: null, confirmed: false });
      this.other.set('');
      this.query.set('');
    }
  }

  patch(index: number, change: Partial<AllergyEntry>): void {
    this.entries.update((list) => list.map((a, i) => (i === index ? { ...a, ...change } : a)));
  }

  remove(index: number): void {
    this.entries.update((list) => list.filter((_, i) => i !== index));
    if (!this.entries().length) {
      this.status.set('UNKNOWN');
    }
  }

  private add(entry: AllergyEntry): void {
    this.entries.update((list) => [...list, entry]);
    this.status.set('KNOWN');
  }
}
