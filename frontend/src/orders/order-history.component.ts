import {CurrencyPipe, DatePipe, DecimalPipe} from '@angular/common';
import {Component, computed, input, output, signal} from '@angular/core';
import {CartLine, hasOpenDamage, OrderView, RentalUpdate, returnConditionLabels, StaffAction} from './order.model';
import {inclusiveRentalDays} from './rental-dates';
import {OrderQrComponent} from './order-qr.component';
import {OrderInspectionComponent} from './order-inspection.component';

const tasks = {
  'rental-pickup': 'Leihe – Abholung',
  'rental-return': 'Leihe – Rückgabe',
  'sale-pickup': 'Kauf – Abholung'
} as const;
type Task = keyof typeof tasks;

function openTask(order: OrderView, line: CartLine): Task | null {
  if (line.pickupReportedAt) return null;
  const collected = order.status === 'SHIPPED' || !!line.handedOverAt;
  if (line.type === 'BUYING') return collected ? null : 'sale-pickup';
  if (!collected && !line.rentalContinuation) return 'rental-pickup';
  // Only the last period of a continuous rental needs a return.
  return line.pickupOn || (line.rentalContinuation && order.status === 'PAID') ? 'rental-return' : null;
}

@Component({
  selector: 'vag-order-history',
  imports: [CurrencyPipe, DatePipe, DecimalPipe, OrderInspectionComponent, OrderQrComponent],
  template: `
    @if (employee() && focusedOrderId() === null) {
      <div class="task-filter" role="group" aria-label="Offene Vorgänge filtern">
        <button type="button" [attr.aria-pressed]="filter() === null" (click)="filter.set(null)">Alle</button>
        @for (key of taskKeys; track key) {
          <button type="button" [attr.aria-pressed]="filter() === key" (click)="filter.set(key)">{{tasks[key]}}</button>
        }
      </div>
    }
    @if (completedOrder() && focusedOrderId() !== null) {
      <p role="status">Bestellung #{{completedOrder()}} ist abgeschlossen.</p>
    } @else if (!visibleOrders().length) {
      <p>{{pending() ? 'Bestellungen werden geladen …' : focusedOrderId() !== null ? 'Die ausgewählte Bestellung ist nicht verfügbar.' : employee() ? 'Keine offenen Vorgänge.' : 'Keine Bestellungen vorhanden.'}}</p>
    }
    @for (order of visibleOrders(); track order.id) {
      <article class="order">
        <h2>Bestellung #{{order.id}}</h2>
        <p class="order-summary">{{order.date | date:'dd.MM.yyyy'}} · {{statusLabel(order.status)}} · Testzahlung</p>
        @if (admin()) {
          <p class="order-customer"><strong>Kunde:</strong> {{order.customerFirstname || '—'}} {{order.customerLastname || '—'}} · Kundennummer {{order.customerId}}</p>
        }
        <ul>
          @for (line of order.items; track line.artworkId) {
            @let showRentalPrices = !staff() && line.type === 'RENTING';
            <li [class.rental-with-prices]="showRentalPrices">
              @if (employee()) {
                @if (openTask(order, line); as task) { <strong class="task-label">{{tasks[task]}}</strong> }
              }
              @if (showRentalPrices) {
                <span class="rental-title">{{line.title}}</span>
                @if (line.rentalContinuation) { <span> · Anschlussleihe</span> }
                @let days = rentalDayCount(line);
                @let chargedDeposit = line.depositCharged ? (line.depositAmount ?? 0) : 0;
                @let rentalFee = line.amount - chargedDeposit;
                <dl class="rental-prices">
                  @if (days !== null) {
                    <div class="rental-price-row rental-daily-price">
                      <dt>Mietgebühr pro Tag:</dt>
                      <dd><span class="rental-amount">{{(rentalFee / days) | number:'1.2-2'}}</span><span>€</span></dd>
                    </div>
                  }
                  <div class="rental-price-row">
                    <dt>{{days === null ? 'Mietgebühr' : days === 1 ? 'Mietgebühr für 1 Tag' : 'Mietgebühr für ' + days + ' Tage'}}:</dt>
                    <dd><span class="rental-amount">{{rentalFee | number:'1.2-2'}}</span><span>€</span></dd>
                  </div>
                  @if (line.depositCharged && line.depositAmount != null) {
                    <div class="rental-price-row">
                      <dt>Kaution:</dt>
                      <dd><span class="rental-amount">{{chargedDeposit | number:'1.2-2'}}</span><span>€</span></dd>
                    </div>
                  }
                  <div class="rental-price-row rental-total">
                    <dt>Leihe gesamt:</dt>
                    <dd><span class="rental-amount">{{line.amount | number:'1.2-2'}}</span><span>€</span></dd>
                  </div>
                </dl>
                @if (line.rentalContinuation && line.depositAmount != null && !line.depositCharged) {
                  <p class="rental-deposit-note">Die Kaution von {{line.depositAmount | currency:'EUR'}} wurde bereits bezahlt.</p>
                }
                @if (line.depositCharged && line.depositAmount != null && line.depositCreditedOn) {
                  <p class="rental-deposit-note">Kaution in der Demo gutgeschrieben.</p>
                }
              } @else {
                {{line.title}} · {{line.type === 'RENTING' ? 'Leihe' : 'Kauf'}} · {{line.amount | currency:'EUR'}}
                @if (line.rentalContinuation) { <span> · Anschlussleihe</span> }
                @if (line.depositCharged && line.depositAmount != null) {
                  <span> · Kaution {{line.depositAmount | currency:'EUR'}}</span>
                  @if (line.depositCreditedOn) { <span> · Kaution in der Demo gutgeschrieben</span> }
                }
              }
              @if (line.deliveryOn || line.pickupOn || (line.type === 'RENTING' && line.rentalContinuation)) {
                @let appointmentFormat = showRentalPrices ? 'ccc, dd.MM.yyyy' : 'EEEE, dd.MM.yyyy';
                <div class="rental-appointments">
                  @if (line.deliveryOn) {
                    <p><strong>Abholung</strong> am {{(line.deliveryOn + 'T00:00:00Z') | date:appointmentFormat:'UTC'}} von 08:00 bis 17:00 Uhr</p>
                  }
                  @if (line.pickupOn) {
                    <p><strong>Rückgabe</strong> am {{(line.pickupOn + 'T00:00:00Z') | date:appointmentFormat:'UTC'}} von 08:00 bis 17:00 Uhr</p>
                  } @else if (order.status !== 'CANCELLED' && order.status !== 'REJECTED') {
                    <p>Die Rückgabe findet nach der letzten Anschlussleihe statt.</p>
                  }
                  @if (line.deliveryOn || line.pickupOn) {
                    <p class="rental-presence-note">Zu den genannten Terminen muss der Kunde persönlich in der Galerie erscheinen.</p>
                  }
                </div>
              }
              @if (!staff() && line.qrToken && line.qrPurpose) {
                <vag-order-qr [title]="line.title" [token]="line.qrToken" [purpose]="line.qrPurpose" />
              }
              @if (staff() && line.thumbnailUrl) {
                <img class="work-preview" [src]="line.thumbnailUrl" [alt]="line.title" loading="lazy">
              }
              @if (employee() && line.handoverReportable) {
                <vag-order-inspection [type]="line.type === 'RENTING' ? 'rental-pickup' : 'sale-pickup'"
                  [orderId]="order.id" [artworkId]="line.artworkId" [simulationAllowed]="!!line.simulationAllowed" [pending]="pending()"
                  (confirmed)="rentalUpdate.emit({id: order.id, artworkId: line.artworkId, action:'handover', inspection: $event})" />
              } @else if (staff() && line.handedOverAt) {
                <p class="inspection-complete">{{line.type === 'RENTING' ? 'Rental Pickup' : 'Sale Pickup'}} bestätigt am {{line.handedOverAt | date:'dd.MM.yyyy, HH:mm'}} Uhr.</p>
              }
              @if (employee() && line.pickupReportable) {
                <vag-order-inspection type="rental-return" [orderId]="order.id" [artworkId]="line.artworkId" [simulationAllowed]="!!line.simulationAllowed" [pending]="pending()"
                  (confirmed)="rentalUpdate.emit({id: order.id, artworkId: line.artworkId, action:'pickup', inspection: $event})" />
              }
              @if (!staff() && line.continuationAvailable) {
                <button class="continue-rental" type="button" [disabled]="pending()" (click)="continueRental.emit(line.artworkId)">
                  Anschlussleihe buchen
                </button>
              }
              @if (staff() && line.pickupReportedAt) {
                <p>Rückgabe nach Prüfung gemeldet.</p>
                @if (line.returnCondition; as condition) {
                  <p class="inspection-complete">Rental Return bestätigt am {{line.pickupReportedAt | date:'dd.MM.yyyy, HH:mm'}} Uhr · {{conditionLabels[condition]}}</p>
                  @if (line.returnNotes) { <p class="inspection-notes">Bemerkungen: {{line.returnNotes}}</p> }
                  @if (line.damageReviewedAt) {
                    <p>Schadensfall durch Admin geprüft.</p>
                  }
                }
                @if (line.refundInitiatedAt) {
                  <p>Kautionsüberweisung veranlasst.</p>
                } @else if (hasOpenDamage(line)) {
                  <p class="damage-case">Klärungsfall: Schaden gemeldet.
                    @if (line.depositAmount != null && !line.depositCreditedOn) { Die Kaution ist bis zur Admin-Prüfung gesperrt. }
                  </p>
                  @if (admin()) {
                    <button type="button" [disabled]="pending()" (click)="rentalUpdate.emit({id: order.id, artworkId: line.artworkId, action:'damage-review'})">Schadensfall als geprüft markieren</button>
                  }
                } @else if (admin() && line.depositAmount != null && !line.depositCreditedOn) {
                  <p>Kaution {{line.depositAmount | currency:'EUR'}}. Führe die Überweisung im Onlinebanking aus.</p>
                  <button type="button" [disabled]="pending()" (click)="rentalUpdate.emit({id: order.id, artworkId: line.artworkId, action:'deposit-transfer'})">
                    Überweisung als veranlasst markieren
                  </button>
                }
              }
            </li>
          }
        </ul>
        @if (staff() || order.items.length !== 1 || order.items[0]?.type !== 'RENTING') {
          <strong>{{employee() ? 'Bestellung gesamt · ' : ''}}{{order.total | currency:'EUR'}}</strong>
        }
        @if (staff()) {
          @if (employee() && order.status === 'PAID') {
            <p>Bitte zuerst die Bestellung annehmen. Der Scanner ist ab dem jeweiligen Termin verfügbar.</p>
          }
          <div class="actions">
            @if (order.status === 'PAID') {
              <button [disabled]="pending()" (click)="update.emit({id: order.id, action:'ACCEPT'})">Annehmen</button>
            }
            @if ((order.status === 'PAID' || order.status === 'PROCESSION') && !hasHandover(order)) {
              <button [disabled]="pending()" (click)="update.emit({id: order.id, action:'REJECT'})">Ablehnen</button>
              <button [disabled]="pending()" (click)="update.emit({id: order.id, action:'CANCEL'})">Stornieren</button>
            }
          </div>
        }
      </article>
    }
  `,
  styles: `
    .task-filter { display: flex; flex-wrap: wrap; justify-content: center; gap: .6rem; }
    .task-filter button { background: white; border: 1px solid #cfc3e2; color: #473853; font: inherit; }
    .task-filter button[aria-pressed="true"], .task-filter button:hover { background: #d0c3e4; color: #29262b; }
    .task-label { display: block; margin-bottom: .35rem; color: #614d86; }
    .order { padding: 1rem; margin: 1rem 0; border: 1px solid #dedee2; border-radius: .75rem; }
    .order:has(.rental-with-prices) { padding-block-start: .55rem; }
    .order:has(.rental-with-prices) > h2 { margin-block: 0 1rem; }
    .order:has(.rental-with-prices) > .order-summary { margin-block: 0; }
    .order:has(.rental-with-prices) > ul { margin-block-start: 1.55rem; }
    li { margin-block: .65rem; }
    .rental-title { font-weight: 700; }
    .rental-appointments p { margin-block: .25rem; }

    .rental-prices {
      display: grid;
      grid-template-columns: minmax(0, 1fr) minmax(3.2rem, max-content) minmax(.75rem, max-content);
      column-gap: .55rem;
      inline-size: 14.6rem;
      max-inline-size: calc(100% + .5rem);
      margin: .3rem 0 1.7rem -.5rem;
      padding-inline-start: .5rem;
      font-size: .8rem;
      line-height: 1.2;
      font-variant-numeric: tabular-nums;
    }
    .rental-price-row, .rental-price-row dd {
      display: grid;
      grid-template-columns: subgrid;
      align-items: baseline;
    }
    .rental-price-row { grid-column: 1 / -1; }
    .rental-price-row dd { grid-column: 2 / -1; margin: 0; }
    .rental-amount { text-align: end; }
    .rental-daily-price { margin-block-end: 1.4rem; }
    .rental-total { position: relative; margin-block-start: .3rem; padding-block-start: .3rem; }
    .rental-total::before {
      content: '';
      position: absolute;
      inset: 0 0 auto -.5rem;
      border-block-start: 1px solid currentColor;
    }
    .rental-total dt { font-size: 1.16em; }
    .rental-total .rental-amount { font-weight: 700; }
    .rental-with-prices .rental-deposit-note { margin-block: 0 .75rem; }
    .rental-with-prices .rental-appointments p { margin-block: .1rem; }
    .rental-with-prices .rental-appointments .rental-presence-note { margin-block-start: .85rem; }
    .continue-rental { margin-block-start: 1.3rem; padding-inline: 1rem; }
    .work-preview { display: block; width: auto; height: auto; max-width: min(100%, 16rem); max-height: 11rem;
      margin-top: .8rem; object-fit: contain; border-radius: .4rem; }
    @media (max-width: 520px) { .order ul { padding-inline-start: .7rem; } .order { padding: .8rem; } }
    .order-customer, .inspection-notes { overflow-wrap: anywhere; }
    .inspection-notes { white-space: pre-wrap; }
    .inspection-complete { color: #4a6543; font-weight: 600; }
    .damage-case { color: #8d343f; font-weight: 600; }
  `
})
export class OrderHistoryComponent {
  protected readonly conditionLabels = returnConditionLabels;
  protected readonly hasOpenDamage = hasOpenDamage;
  readonly orders = input.required<OrderView[]>();
  readonly pending = input(false);
  readonly staff = input(false);
  readonly employee = input(false);
  readonly admin = input(false);
  readonly completedOrder = input<number | null>(null);
  readonly focusedOrderId = input<string | null>(null);
  readonly update = output<{id: number; action: StaffAction}>();
  readonly rentalUpdate = output<RentalUpdate>();
  readonly continueRental = output<number>();

  protected readonly tasks = tasks;
  protected readonly taskKeys = Object.keys(tasks) as Task[];
  protected readonly filter = signal<Task | null>(null);
  protected readonly openTask = openTask;

  protected readonly visibleOrders = computed(() => {
    if (!this.staff()) return this.orders();
    const id = this.focusedOrderId();
    const orders = id === null ? this.orders() : this.orders().filter(order => String(order.id) === id);
    if (!this.employee()) return orders;
    const selected = id === null ? this.filter() : null;
    return orders.filter(order => ['PAID', 'PROCESSION', 'SHIPPED', 'PENDING'].includes(order.status))
      .map(order => ({...order, items: order.items.filter(line => {
        const task = openTask(order, line);
        return task !== null && (!selected || task === selected);
      })}))
      .filter(order => order.items.length > 0);
  });

  protected rentalDayCount(line: CartLine): number | null {
    return line.rentFrom && line.rentThrough ? inclusiveRentalDays(line.rentFrom, line.rentThrough) : null;
  }

  protected hasHandover(order: OrderView): boolean {
    return !!this.orders().find(original => original.id === order.id)?.items.some(line => !!line.handedOverAt || !!line.pickupReportedAt);
  }

  private readonly labels: Record<string, string> = {
    PENDING: 'Offen',
    PAID: 'Testzahlung genehmigt',
    PROCESSION: 'Angenommen',
    SHIPPED: 'Abgeholt',
    COMPLETED: 'Abgeschlossen',
    REJECTED: 'Abgelehnt',
    CANCELLED: 'Storniert'
  };

  statusLabel(status: string): string {
    if (status === 'PROCESSION' && this.staff()) return 'Bezahlt';
    return this.labels[status] ?? status;
  }
}
