import { DatePipe } from '@angular/common';
import { Component, Input, OnChanges, OnDestroy, inject, signal } from '@angular/core';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';

import { DOCUMENT_TITLES, DocumentType, MedicalDocument } from './clinical.model';
import { ClinicalService } from './clinical.service';
import { IconComponent } from '../shared/icon.component';

interface DocCard {
  type: DocumentType;
  title: string;
  /** Stored official PDF (validated); null while only the saved draft exists. */
  doc: MedicalDocument | null;
  draft: boolean;
  number: string | null;
}

/**
 * "Documents de la consultation": one card per document that exists for this consultation.
 * - report: always; prescription: only when medications were saved; lab request: only when tests were selected.
 * - validated consultation: the stored PDF (preview, download, print); draft: a watermarked preview.
 * Everything is read from the server, so the cards are the same after a refresh, a new login or a restart.
 */
@Component({
  selector: 'app-consultation-documents',
  standalone: true,
  imports: [IconComponent, DatePipe],
  styles: [
    `
      .cards { display: grid; grid-template-columns: repeat(auto-fit, minmax(260px, 1fr)); gap: 12px; margin-top: 8px; }
      .doc { border: 1px solid #cbd5e1; border-radius: 10px; padding: 12px; background: #f8fbff; }
      .doc h4 { margin: 0 0 4px; }
      .doc .actions { display: flex; gap: 6px; flex-wrap: wrap; margin-top: 8px; }
      .doc.draft { border-color: #f59e0b; background: #fffbeb; }
      .viewer { position: fixed; inset: 0; background: rgba(15, 23, 42, 0.6); z-index: 50; display: flex; flex-direction: column; padding: 16px; }
      .viewer .bar { display: flex; gap: 8px; align-items: center; background: #fff; padding: 8px 12px; border-radius: 8px 8px 0 0; }
      .viewer iframe { flex: 1; width: 100%; border: 0; background: #fff; border-radius: 0 0 8px 8px; }
    `,
  ],
  template: `
    <section>
      <h3 style="margin: 12px 0 0">Documents de la consultation</h3>
      @if (loading()) {
        <p class="muted">Chargement des documents…</p>
      }
      @if (error()) {
        <p class="error">{{ error() }}</p>
      }
      @if (missing().length > 0) {
        <div class="doc draft" style="margin-top: 8px">
          <strong>Documents manquants</strong>
          <p class="muted" style="margin: 4px 0">
            Cette consultation est validée mais {{ missing().length }} document(s) officiel(s) n'ont pas été générés. Le contenu médical n'est pas modifié ;
            seuls les documents manquants seront créés (aucun doublon).
          </p>
          <button type="button" [disabled]="busy()" (click)="recover()"><app-icon name="refresh" />Générer les documents manquants</button>
        </div>
      }
      @if (!loading() && cards().length === 0 && !error() && missing().length === 0) {
        <p class="muted">Aucun document pour cette consultation.</p>
      }
      <div class="cards">
        @for (c of cards(); track c.type) {
          <div class="doc" [class.draft]="c.draft">
            <h4>{{ c.title }}</h4>
            @if (c.draft) {
              <div class="badge warn">BROUILLON — non validé</div>
              <p class="muted" style="margin: 4px 0 0">Le document officiel est généré à l'enregistrement de la consultation.</p>
            } @else if (c.doc) {
              <div class="muted">
                {{ c.number ? c.number + ' · ' : '' }}version {{ c.doc.version }} · {{ c.doc.createdAt | date: 'dd/MM/yyyy HH:mm' }}
              </div>
            }
            <div class="actions">
              <button type="button" class="secondary" [disabled]="busy()" (click)="open(c, 'view')"><app-icon name="eye" />Aperçu</button>
              <button type="button" class="secondary" [disabled]="busy()" (click)="open(c, 'download')"><app-icon name="download" />Télécharger PDF</button>
              <button type="button" [disabled]="busy()" (click)="open(c, 'print')"><app-icon name="printer" />Imprimer</button>
            </div>
          </div>
        }
      </div>
    </section>

    @if (viewerUrl(); as url) {
      <div class="viewer" role="dialog" aria-label="Aperçu du document">
        <div class="bar">
          <strong>{{ viewerTitle() }}</strong>
          <span class="spacer"></span>
          <button type="button" (click)="printViewer()"><app-icon name="printer" />Imprimer</button>
          <button type="button" class="secondary" (click)="closeViewer()"><app-icon name="x" />Fermer</button>
        </div>
        <iframe #frame [src]="url" title="Document PDF"></iframe>
      </div>
    }
  `,
})
export class ConsultationDocumentsComponent implements OnChanges, OnDestroy {
  private clinical = inject(ClinicalService);
  private sanitizer = inject(DomSanitizer);

  @Input({ required: true }) consultationId!: number;
  @Input({ required: true }) patientId!: number;
  /** DOCTOR sees drafts and every version; ASSISTANT only the validated, current documents. */
  @Input() role: 'DOCTOR' | 'ASSISTANT' = 'DOCTOR';
  /** Change this value to reload the cards (e.g. after saving). */
  @Input() refresh = 0;

  cards = signal<DocCard[]>([]);
  loading = signal(false);
  busy = signal(false);
  error = signal('');
  missing = signal<DocumentType[]>([]);
  viewerUrl = signal<SafeResourceUrl | null>(null);
  viewerTitle = signal('');
  private objectUrl: string | null = null;

  ngOnChanges(): void {
    this.load();
  }

  ngOnDestroy(): void {
    this.revoke();
  }

  load(): void {
    this.loading.set(true);
    this.error.set('');
    this.missing.set([]);
    if (this.role === 'DOCTOR') {
      // One call, built on the server from the persisted data (documents, medications, tests, missing documents).
      this.clinical.summary(this.consultationId).subscribe({
        next: (s) => {
          const validated = s.recordStatus === 'VALIDATED';
          const current = s.documents.filter((d) => d.current && d.status === 'VALIDATED');
          const find = (t: DocumentType) => current.find((d) => d.type === t) ?? null;
          const cards: DocCard[] = [];
          const add = (t: DocumentType, show: boolean, number: string | null) => {
            const doc = validated ? find(t) : null;
            if (doc) {
              cards.push(this.card(t, doc, false, number));
            } else if (!validated && show) {
              cards.push(this.card(t, null, true, number)); // draft: watermarked preview of the saved content
            }
          };
          add('CONSULTATION_REPORT', true, s.reference);
          add('PRESCRIPTION', s.medicationCount > 0, null);
          add('LAB_REQUEST', s.testCount > 0, null);
          this.cards.set(cards);
          this.missing.set(validated ? s.missing : []);
          this.loading.set(false);
        },
        error: (err) => this.fail(err, `GET /api/consultations/${this.consultationId}/documents/summary`),
      });
      return;
    }
    this.clinical.documentsOfPatient(this.patientId).subscribe({
      next: (docs) => {
        const mine = docs.filter((d) => d.consultationId === this.consultationId && d.current && d.status === 'VALIDATED');
        const order: DocumentType[] = ['CONSULTATION_REPORT', 'PRESCRIPTION', 'LAB_REQUEST'];
        this.cards.set(
          order.flatMap((t) => {
            const d = mine.find((x) => x.type === t);
            return d ? [this.card(t, d, false, null)] : [];
          }),
        );
        this.loading.set(false);
      },
      error: (err) => this.fail(err, `GET /api/documents?patientId=${this.patientId}`),
    });
  }

  /** Generates only what is missing (never a duplicate), then reloads the cards. */
  recover(): void {
    this.busy.set(true);
    this.error.set('');
    this.clinical.recover(this.consultationId).subscribe({
      next: () => {
        this.busy.set(false);
        this.load();
      },
      error: (err) => {
        this.busy.set(false);
        this.fail(err, `POST /api/consultations/${this.consultationId}/documents/recover`);
      },
    });
  }

  /** The message names the failing endpoint and the HTTP status instead of hiding them. */
  private fail(err: { status?: number; error?: { message?: string } }, endpoint: string): void {
    this.loading.set(false);
    const status = err.status === 0 ? 'serveur injoignable' : `HTTP ${err.status}`;
    this.error.set(`Impossible de charger les documents de cette consultation. ${endpoint} → ${status}${err.error?.message ? ' : ' + err.error.message : ''}`);
  }

  private card(type: DocumentType, doc: MedicalDocument | null, draft: boolean, number: string | null): DocCard {
    return { type, title: DOCUMENT_TITLES[type], doc, draft, number };
  }

  open(card: DocCard, action: 'view' | 'download' | 'print'): void {
    this.busy.set(true);
    this.error.set('');
    const blob$ = card.doc
      ? this.clinical.downloadBlob(card.doc.id)
      : this.clinical.previewBlob(this.consultationId, card.type);
    blob$.subscribe({
      next: (blob) => {
        this.busy.set(false);
        const pdf = new Blob([blob], { type: 'application/pdf' });
        if (action === 'download') {
          this.save(pdf, card.doc?.fileName ?? `apercu-${card.type.toLowerCase()}.pdf`);
        } else if (action === 'print') {
          this.printBlob(pdf);
        } else {
          this.show(pdf, card.title + (card.draft ? ' (brouillon)' : ''));
        }
      },
      error: (err) => {
        this.busy.set(false);
        this.error.set(
          err.status === 403 || err.status === 404
            ? "Ce document n'est pas disponible pour votre profil."
            : 'Le PDF n\'a pas pu être récupéré. Réessayez.',
        );
      },
    });
  }

  private show(pdf: Blob, title: string): void {
    this.revoke();
    this.objectUrl = URL.createObjectURL(pdf);
    this.viewerTitle.set(title);
    this.viewerUrl.set(this.sanitizer.bypassSecurityTrustResourceUrl(this.objectUrl));
  }

  closeViewer(): void {
    this.viewerUrl.set(null);
    this.revoke();
  }

  /** Prints the PDF shown in the viewer through the browser's own PDF viewer. */
  printViewer(): void {
    const frame = document.querySelector<HTMLIFrameElement>('.viewer iframe');
    try {
      frame?.contentWindow?.focus();
      frame?.contentWindow?.print();
    } catch {
      if (this.objectUrl) {
        window.open(this.objectUrl, '_blank'); // the PDF opens in a tab: print from there
      }
    }
  }

  /** Print without opening the viewer: a hidden frame loads the PDF, then the print dialog opens. */
  private printBlob(pdf: Blob): void {
    const url = URL.createObjectURL(pdf);
    const frame = document.createElement('iframe');
    frame.style.cssText = 'position:fixed;right:0;bottom:0;width:0;height:0;border:0';
    frame.src = url;
    frame.onload = () => {
      try {
        frame.contentWindow?.focus();
        frame.contentWindow?.print();
      } catch {
        window.open(url, '_blank');
      }
      setTimeout(() => {
        frame.remove();
        URL.revokeObjectURL(url);
      }, 60_000);
    };
    document.body.appendChild(frame);
  }

  private save(pdf: Blob, fileName: string): void {
    const url = URL.createObjectURL(pdf);
    const a = document.createElement('a');
    a.href = url;
    a.download = fileName;
    document.body.appendChild(a);
    a.click();
    a.remove();
    setTimeout(() => URL.revokeObjectURL(url), 10_000);
  }

  private revoke(): void {
    if (this.objectUrl) {
      URL.revokeObjectURL(this.objectUrl);
      this.objectUrl = null;
    }
  }
}
