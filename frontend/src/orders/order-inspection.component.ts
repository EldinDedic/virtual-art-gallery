import {Component, computed, input, output, signal} from '@angular/core';
import {InspectionCheck, InspectionConfirmation, InspectionType, ReturnCondition, returnConditionLabels} from './order.model';

interface Checkpoint { key: InspectionCheck; label: string; }
const identity: Checkpoint = {key: 'IDENTITY', label: 'Identität bzw. Abholberechtigung überprüft'};
const payment: Checkpoint = {key: 'PAYMENT', label: 'Vollständige Bezahlung überprüft'};
const artwork: Checkpoint = {key: 'ARTWORK', label: 'Richtiges Kunstwerk vorbereitet'};
const condition: Checkpoint = {key: 'CONDITION', label: 'Zustand des Kunstwerks überprüft'};
const release: Checkpoint = {key: 'RELEASE', label: 'Kunstwerk zur Übergabe freigegeben'};

const inspections: Record<InspectionType, {title: string; checks: Checkpoint[]}> = {
  'sale-pickup': {title: 'Sale Pickup', checks: [identity, payment, artwork, condition, release]},
  'rental-pickup': {title: 'Rental Pickup', checks: [identity,
    {key: 'ORDER', label: 'Leihbestellung und Abholtermin überprüft'}, payment,
    {key: 'DEPOSIT', label: 'Kaution überprüft'}, artwork, condition, release]},
  'rental-return': {title: 'Rental Return', checks: [
    {key: 'ORDER', label: 'Zugehörige Leihbestellung überprüft'},
    {key: 'ARTWORK', label: 'Richtiges Kunstwerk zurückgegeben'},
    {key: 'CONDITION', label: 'Zustand überprüft'},
    {key: 'COMPARISON', label: 'Mit ursprünglichem Zustand verglichen'},
    {key: 'DOCUMENTATION', label: 'Rückgabezustand dokumentiert'}]}
};

@Component({
  selector: 'vag-order-inspection',
  template: `
    <section class="inspection" [attr.aria-label]="inspection().title">
      <h3>{{inspection().title}}</h3>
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
    </section>
  `,
  styles: `
    :host { display: block; max-width: 38rem; margin-block: 1rem; }
    .inspection { border: 1px solid #dedbe4; border-radius: .75rem; background: #fdfcfe; padding: 1rem; }
    h3 { margin: 0 0 .8rem; font-size: 1rem; color: #473853; }
    fieldset { border: 0; padding: 0; margin: 0; min-width: 0; }
    legend { margin-bottom: .5rem; font-weight: 600; }
    .inspection-legend { position: absolute; width: 1px; height: 1px; overflow: hidden; clip-path: inset(50%); }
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
  readonly groupId = input.required<string>();
  readonly pending = input(false);
  readonly confirmed = output<InspectionConfirmation>();
  protected readonly inspection = computed(() => inspections[this.type()]);
  protected readonly checked = signal<Set<InspectionCheck>>(new Set());
  protected readonly returnCondition = signal<ReturnCondition | null>(null);
  protected readonly notes = signal('');
  protected readonly conditions = Object.keys(returnConditionLabels) as ReturnCondition[];
  protected readonly conditionLabels = returnConditionLabels;
  protected readonly canConfirm = computed(() => !this.pending()
    && this.inspection().checks.every(check => this.checked().has(check.key))
    && (this.type() !== 'rental-return' || this.returnCondition() !== null));

  protected toggle(key: InspectionCheck): void {
    this.checked.update(previous => {
      const next = new Set(previous);
      if (next.has(key)) next.delete(key);
      else next.add(key);
      return next;
    });
  }

  protected confirm(): void {
    if (!this.canConfirm()) return;
    const checks = this.inspection().checks.map(check => check.key);
    const condition = this.returnCondition();
    this.confirmed.emit(condition ? {checks, condition, notes: this.notes().trim()} : {checks});
  }
}
