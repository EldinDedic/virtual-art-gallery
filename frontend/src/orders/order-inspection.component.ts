import {CurrencyPipe, DatePipe} from '@angular/common';
import {HttpClient} from '@angular/common/http';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';
import {QrCameraComponent} from './qr-camera.component';
import {Component, computed, DestroyRef, inject, input, output, signal, SimpleChanges} from '@angular/core';
import {InspectionCheck, InspectionConfirmation, InspectionType, QrPurpose, ScanResult, ReturnCondition, returnConditionLabels} from './order.model';

interface Checkpoint { key: InspectionCheck; label: string; }
const identity: Checkpoint = {key: 'IDENTITY', label: 'Reisepass oder Lichtbildausweis mit den Kundendaten abgeglichen'};
const payment: Checkpoint = {key: 'PAYMENT', label: 'Vollständige Bezahlung überprüft'};
const artwork: Checkpoint = {key: 'ARTWORK', label: 'Richtiges Kunstwerk vorbereitet'};
const condition: Checkpoint = {key: 'CONDITION', label: 'Zustand des Kunstwerks überprüft'};
const release: Checkpoint = {key: 'RELEASE', label: 'Kunstwerk zur Übergabe freigegeben'};

const inspections: Record<InspectionType, {title: string; checks: Checkpoint[]}> = {
  'sale-pickup': {title: 'Sale Pickup', checks: [identity, payment, artwork, condition, release]},
  'rental-pickup': {title: 'Rental Pickup', checks: [identity,
    {key: 'ORDER', label: 'Leihbestellung und Abholtermin überprüft'}, payment,
    {key: 'DEPOSIT', label: 'Kaution überprüft'}, artwork, condition, release]},
  'rental-return': {title: 'Rental Return', checks: [identity,
    {key: 'ORDER', label: 'Zugehörige Leihbestellung überprüft'},
    {key: 'ARTWORK', label: 'Richtiges Kunstwerk zurückgegeben'},
    {key: 'CONDITION', label: 'Zustand überprüft'},
    {key: 'COMPARISON', label: 'Mit ursprünglichem Zustand verglichen'},
    {key: 'DOCUMENTATION', label: 'Rückgabezustand dokumentiert'}]}
};

@Component({
  selector: 'vag-order-inspection',
  imports: [QrCameraComponent, DatePipe, CurrencyPipe],
  template: `
    <section class="inspection" [class.early]="!ready()" [attr.aria-label]="inspection().title">
      <h3>{{inspection().title}}</h3>
      @if (verified(); as info) {
        <p class="verified" role="status">{{simulated() ? 'QR-Scan erfolgreich simuliert' : 'QR-Code gültig'}}</p>
        <h4>Kundenprofil</h4>
        <dl>
          <dt>Kundennummer</dt><dd>{{info.customerId}}</dd>
          <dt>Benutzername</dt><dd>{{info.username || '—'}}</dd>
          <dt>Vorname</dt><dd>{{info.firstname}}</dd>
          <dt>Nachname</dt><dd>{{info.lastname}}</dd>
          <dt>Geburtsdatum</dt><dd>{{info.birthdate ? (info.birthdate | date:'dd.MM.yyyy') : 'Nicht hinterlegt'}}</dd>
        </dl>
        <h4>Bestelldaten</h4>
        <dl>
          <dt>Bestellung</dt><dd>#{{info.orderId}}</dd>
          <dt>Kunstwerk</dt><dd>{{info.title}}</dd>
          <dt>Gesamtbetrag</dt><dd>{{info.total | currency:'EUR'}}</dd>
          <dt>Zahlung</dt><dd>{{info.paymentStatus === 'SIMULATED' ? 'Bezahlt (Testzahlung)' : info.paymentStatus}}</dd>
        </dl>
        <button type="button" class="reset" [disabled]="pending()" (click)="reset()">Erneut scannen</button>
        <fieldset [disabled]="pending()">
          <legend class="inspection-legend">Prüfpunkte</legend>
          @for (check of inspection().checks; track check.key) {
            <label class="inspection-check">
              <input type="checkbox" [checked]="checked().has(check.key)" (change)="toggle(check.key)">
              <span>{{check.label}}</span>
            </label>
          }
        </fieldset>
        @if (type() === 'rental-return') {
          <fieldset class="condition" [disabled]="pending()">
            <legend>Zustand des Kunstwerks</legend>
            @for (option of conditions; track option) {
              <label class="inspection-check">
                <input type="radio" [name]="groupId()" [value]="option" [checked]="returnCondition() === option" (change)="returnCondition.set(option)">
                <span>{{conditionLabels[option]}}</span>
              </label>
            }
            <label class="notes-label">Bemerkungen (optional)
              <textarea #noteField maxlength="1000" rows="3" placeholder="Zustand dokumentieren…" [value]="notes()" (input)="notes.set(noteField.value)"></textarea>
            </label>
          </fieldset>
        }
        <button type="button" class="confirm-inspection" [disabled]="!canConfirm()" (click)="confirm()">Confirm {{inspection().title}}</button>
      } @else if (camera()) {
        <vag-qr-camera (scanned)="scan($event)" (cancelled)="camera.set(false)" />
      } @else {
        <div class="scan-actions">
          <button type="button" [disabled]="!canScan() || pending() || checking()" (click)="camera.set(true)">QR-Code scannen</button>
          @if (simulationAllowed()) {
            <button type="button" class="simulate" [disabled]="pending() || checking()" (click)="scan(null)">Simulate QR Scan</button>
          }
        </div>
        @if (checking()) { <p role="status">QR-Code wird geprüft …</p> }
        @if (error()) { <p class="scan-error" role="alert">{{error()}}</p> }
      }
    </section>
  `,
  styles: `
    :host { display: block; max-width: 38rem; margin-block: 1rem; }
    .inspection { border: 1px solid #dedbe4; border-radius: .75rem; background: #fdfcfe; padding: 1rem; }
    h3 { margin: 0 0 .8rem; font-size: var(--inspection-heading-size, 1rem); color: #473853; }
    .scan-actions { display: flex; flex-wrap: wrap; gap: .65rem; }
    button { font: inherit; max-width: 100%; }
    .scan-actions button { min-height: var(--inspection-scan-height, auto); }
    .simulate { background: white; border: 1px solid #aa9bc3; color: #473853; }
    .reset { padding: .4rem 0; margin-bottom: .6rem; text-decoration: underline; background: none; color: #614d86; }
    .verified { color: #385b37; font-weight: 600; }
    .scan-error { color: #8d343f; }
    dl { display: grid; grid-template-columns: minmax(0, 2fr) minmax(0, 3fr); gap: .6rem; overflow-wrap: anywhere; }
    dt { color: #625e67; }
    dd { margin: 0; font-weight: 600; }
    @media (max-width: 520px) {
      dl { grid-template-columns: minmax(0, 1fr); gap: .2rem; }
      dd { margin-bottom: .5rem; }
      .scan-actions button { width: 100%; padding-inline: .5rem; }
    }
    fieldset { border: 0; padding: 0; margin: 0; min-width: 0; }
    legend { margin-bottom: .5rem; font-weight: 600; }
    h4, .inspection-legend { color: #473853; font-size: 1rem; }
    h4 { border-top: 1px solid #e3dfe7; margin: 0; padding-top: 1rem; }
    .scan-actions button:disabled { cursor: default; opacity: .65; }
    .early .scan-actions button, .early .confirm-inspection {
      background: #e9e9eb; color: #616167; border: 1px solid #d5d5da;
    }
    .early button:enabled { cursor: pointer; }
    .early button:enabled:focus-visible { outline: 2px solid #75669f; outline-offset: 3px; }
    .inspection-check { display: flex; align-items: flex-start; gap: .65rem; padding: .5rem 0; cursor: pointer; }
    .inspection-check input { flex: 0 0 auto; width: 1.15rem; height: 1.15rem; margin: 0; accent-color: #75669f; cursor: pointer; }
    .condition { border-top: 1px solid #e3dfe7; margin-top: .75rem; padding-top: .75rem; }
    .notes-label { display: block; margin-top: .75rem; }
    textarea { min-height: 4.5rem; margin: .4rem 0 0; }
    .confirm-inspection { width: 100%; margin-top: 1rem; font: inherit; font-weight: 600; }
    .confirm-inspection:disabled { background: #e9e9eb; color: #777; opacity: 1; cursor: default; }
  `
})
export class OrderInspectionComponent {
  readonly type = input.required<InspectionType>();
  readonly orderId = input.required<number>();
  readonly artworkId = input.required<number>();
  readonly simulationAllowed = input(false);
  readonly ready = input.required<boolean>();
  protected readonly groupId = computed(() => this.type() + '-' + this.orderId() + '-' + this.artworkId());
  private readonly http = inject(HttpClient);
  private readonly destroyRef = inject(DestroyRef);
  private expiry?: number;
  protected readonly camera = signal(false);
  protected readonly checking = signal(false);
  protected readonly verified = signal<ScanResult | null>(null);
  protected readonly simulated = signal(false);
  protected readonly error = signal('');
  private readonly purpose: Record<InspectionType, QrPurpose> = {
    'rental-pickup': 'RENTAL_PICKUP', 'sale-pickup': 'SALE_PICKUP', 'rental-return': 'RENTAL_RETURN'
  };
  readonly pending = input(false);
  readonly confirmed = output<InspectionConfirmation>();
  protected readonly inspection = computed(() => inspections[this.type()]);
  protected readonly checked = signal<Set<InspectionCheck>>(new Set());
  protected readonly returnCondition = signal<ReturnCondition | null>(null);
  protected readonly notes = signal('');
  protected readonly conditions = Object.keys(returnConditionLabels) as ReturnCondition[];
  protected readonly conditionLabels = returnConditionLabels;
  protected readonly canScan = computed(() => this.ready() || this.simulationAllowed());
  protected readonly canConfirm = computed(() => this.canScan() && !!this.verified()?.proof && !this.pending()
    && this.inspection().checks.every(check => this.checked().has(check.key))
    && (this.type() !== 'rental-return' || this.returnCondition() !== null));

  constructor() {
    this.destroyRef.onDestroy(() => window.clearTimeout(this.expiry));
  }

  ngOnChanges(changes: SimpleChanges): void {
    // Die Rückgabe desselben Werks erfordert einen neuen Scan und leere Prüfpunkte.
    if (changes['type'] || changes['ready']) {
      this.camera.set(false);
      this.reset();
    }
  }

  protected reset(): void {
    window.clearTimeout(this.expiry);
    this.verified.set(null);
    this.checked.set(new Set());
    this.returnCondition.set(null);
    this.notes.set('');
    this.error.set('');
  }

  protected scan(token: string | null): void {
    this.camera.set(false);
    if (this.checking() || this.pending() || (token === null ? !this.simulationAllowed() : !this.canScan())) return;
    this.reset();
    if (token !== null && !/^VAG1\.[A-Za-z0-9_-]{43}$/.test(token)) {
      this.error.set('Kein gültiger VAG-Code. Bitte den QR-Code aus der Bestellung scannen.');
      return;
    }
    this.checking.set(true);
    const purpose = this.purpose[this.type()];
    const path = '/api/staff/orders/' + this.orderId() + '/items/' + this.artworkId();
    this.http.post<ScanResult>(path + (token === null ? '/simulate' : '/scan'), token === null ? {purpose} : {purpose, token})
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: result => {
          this.checking.set(false);
          this.verified.set(result);
          this.simulated.set(token === null);
          this.expiry = window.setTimeout(() => {
            this.reset();
            this.error.set('Die Prüfung ist abgelaufen. Bitte erneut scannen.');
          }, 600_000);
        },
        error: () => {
          this.checking.set(false);
          this.error.set('Scan fehlgeschlagen. Prüfe Werk, Termin und QR-Code und aktualisiere die Bestellung.');
        }
      });
  }

  protected toggle(key: InspectionCheck): void {
    this.checked.update(previous => {
      const next = new Set(previous);
      if (next.has(key)) next.delete(key);
      else next.add(key);
      return next;
    });
  }

  protected confirm(): void {
    const proof = this.verified()?.proof;
    if (!proof || !this.canConfirm()) return;
    const checks = this.inspection().checks.map(check => check.key);
    const condition = this.returnCondition();
    this.confirmed.emit(condition ? {proof, checks, condition, notes: this.notes().trim()} : {proof, checks});
  }
}
