import {CurrencyPipe, DatePipe, DecimalPipe} from '@angular/common';
import {Component, computed, input, output, signal} from '@angular/core';
import {CartLine, hasOpenDamage, OrderView, RentalUpdate, returnConditionLabels, StaffAction} from './order.model';
import {inclusiveRentalDays} from './rental-dates';
import {OrderQrComponent} from './order-qr.component';
import {OrderInspectionComponent} from './order-inspection.component';

interface OrderCard {
  key: string;
  order: OrderView;
  lines: CartLine[];
  customerLine: CartLine | null;
  showTotal: boolean;
}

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
  return line.pickupOn ? 'rental-return' : null;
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
    } @else if (transferredToExtension()) {
      <p role="status">Abholung bestätigt. Die Rückgabe findest du bei der Anschlussleihe unter „Alle offenen Vorgänge“.</p>
    } @else if (!visibleOrders().length) {
      <p>{{pending() ? 'Bestellungen werden geladen …' : focusedOrderId() !== null ? 'Die ausgewählte Bestellung ist nicht verfügbar.' : employee() ? 'Keine offenen Vorgänge.' : 'Keine Bestellungen vorhanden.'}}</p>
    }
    @for (card of cards(); track card.key) {
      @let order = card.order;
      @let code = card.customerLine;
      <article class="order" [class.customer-card]="!staff()" [class.staff-card]="staff()" [class.with-code]="code?.qrToken && code?.qrPurpose">
        <div class="order-details">
        <h2>Bestellung #{{order.id}}</h2>
        <p class="order-summary">{{order.date | date:'dd.MM.yyyy'}} · {{statusLabel(order.status)}} · Testzahlung</p>
        @if (admin()) {
          <p class="order-customer"><strong>Kunde:</strong> {{order.customerFirstname || '—'}} {{order.customerLastname || '—'}} · Kundennummer {{order.customerId}}<br>
            <strong>Benutzername:</strong> {{order.customerUsername || '—'}}</p>
        }
        <ul>
          @for (line of card.lines; track line.artworkId) {
            @let showRentalPrices = line.type === 'RENTING';
            <li [class.rental-with-prices]="showRentalPrices" [class.with-preview]="staff() && !!line.thumbnailUrl">
              <div class="line-information">
              @if (employee() || (admin() && ['PAID', 'PROCESSION', 'SHIPPED', 'PENDING'].includes(order.status))) {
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
                <span class="rental-title">{{line.title}}</span> · {{line.type === 'RENTING' ? 'Leihe' : 'Kauf'}} · {{line.amount | currency:'EUR'}}
                @if (line.rentalContinuation) { <span> · Anschlussleihe</span> }
                @if (line.depositCharged && line.depositAmount != null) {
                  <span> · Kaution {{line.depositAmount | currency:'EUR'}}</span>
                  @if (line.depositCreditedOn) { <span> · Kaution in der Demo gutgeschrieben</span> }
                }
              }
              @let scheduledReturn = line.scheduledReturnOn ?? line.pickupOn;
              @if (line.deliveryOn || scheduledReturn || (line.type === 'RENTING' && line.rentalContinuation)) {
                @let appointmentFormat = showRentalPrices ? 'ccc, dd.MM.yyyy' : 'EEEE, dd.MM.yyyy';
                <div class="rental-appointments">
                  @if (line.deliveryOn) {
                    <p><strong>Abholung</strong> am {{(line.deliveryOn + 'T00:00:00Z') | date:appointmentFormat:'UTC'}} von 08:00 bis 17:00 Uhr</p>
                  }
                  @if (scheduledReturn) {
                    <p><strong>Rückgabe</strong> am {{(scheduledReturn + 'T00:00:00Z') | date:appointmentFormat:'UTC'}} von 08:00 bis 17:00 Uhr</p>
                  } @else if (order.status !== 'CANCELLED' && order.status !== 'REJECTED') {
                    <p>Die Rückgabe findet nach der letzten Anschlussleihe statt.</p>
                  }
                  @if (line.deliveryOn || scheduledReturn) {
                    <p class="rental-presence-note">Zu den genannten Terminen muss der Kunde persönlich in der Galerie erscheinen.</p>
                  }
                </div>
              }
              </div>
              @if (staff() && line.thumbnailUrl) {
                <img class="work-preview" [src]="line.thumbnailUrl" [alt]="line.title" loading="lazy">
              }
              @if (staff() && line.handedOverAt) {
                <p class="inspection-complete">
                  {{line.type === 'RENTING' ? 'Rental Pickup' : 'Sale Pickup'}} bestätigt am
                  <time [attr.datetime]="line.handedOverAt">{{line.handedOverAt | date:'dd.MM.yyyy, HH:mm'}} Uhr</time>.
                </p>
              }
              @if (employee()) {
                @if (openTask(order, line); as task) {
                  @let returning = task === 'rental-return';
                  @let ready = returning ? line.pickupReportable : line.handoverReportable;
                  <vag-order-inspection [type]="task" [orderId]="order.id" [artworkId]="line.artworkId"
                    [simulationAllowed]="!!line.simulationAllowed" [pending]="pending()" [ready]="!!ready"
                    (confirmed)="rentalUpdate.emit({id: order.id, artworkId: line.artworkId, action: returning ? 'pickup' : 'handover', inspection: $event})" />
                  @if (!ready) {
                    <p class="scan-hint">{{order.status === 'PENDING' ? 'Die Zahlung steht noch aus.' :
                      returning ? 'Der Scan ist ab dem Rückgabetermin möglich.' : 'Der Scan ist ab dem Abholtermin möglich.'}}</p>
                  }
                }
              }
              @if (staff() && line.pickupReportedAt) {
                <p>Rückgabe nach Prüfung gemeldet.</p>
                <p class="inspection-complete">
                  Rental Return bestätigt am
                  <time [attr.datetime]="line.pickupReportedAt">{{line.pickupReportedAt | date:'dd.MM.yyyy, HH:mm'}} Uhr</time>
                  @if (line.returnCondition; as condition) { <span> · {{conditionLabels[condition]}}</span> }
                </p>
                @if (line.returnCondition) {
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
        </div>
        @if (code && ((code.qrToken && code.qrPurpose) || code.continuationAvailable)) {
          <div class="order-code">
            @if (code.qrToken && code.qrPurpose) {
              <vag-order-qr [title]="code.title" [token]="code.qrToken" [purpose]="code.qrPurpose" />
            }
            @if (code.continuationAvailable) {
              <button class="continue-rental" type="button" [disabled]="pending()" (click)="continueRental.emit(code.artworkId)">
                Anschlussleihe buchen
              </button>
            }
          </div>
        }
        @if (staff() && order.items.length > 1) {
          <strong>Bestellung gesamt · {{order.total | currency:'EUR'}}</strong>
        }
        @if (admin()) {
          <div class="actions">
            @if ((order.status === 'PAID' || order.status === 'PROCESSION') && !hasHandover(order)) {
              <button [disabled]="pending()" (click)="update.emit({id: order.id, action:'CANCEL'})">Stornieren</button>
            }
          </div>
        }
      </article>
      @if (card.showTotal) {
        <p class="order-total"><strong>Bestellung #{{order.id}} gesamt · {{order.total | currency:'EUR'}}</strong></p>
      }
    }
  `,
  styles: `
    .task-filter { display: flex; flex-wrap: wrap; justify-content: center; gap: .6rem; }
    .task-filter button { background: white; border: 1px solid #cfc3e2; color: #473853; font: inherit; }
    .task-filter button[aria-pressed="true"], .task-filter button:hover { background: #d0c3e4; color: #29262b; }
    .task-label { display: block; margin-bottom: .35rem; color: #614d86; }
    .order { padding: 1rem; margin: 1rem 0; border: 1px solid #dedee2; border-radius: .75rem; }
    :host { display: block; container-type: inline-size; }
    .customer-card, .order-total { max-width: 46.25rem; margin-inline: auto; overflow-wrap: anywhere; }
    .order.customer-card { padding-block-start: .55rem; }
    .customer-card h2 { margin-block: 0 1rem; }
    .customer-card .order-summary { margin-block: 0; }
    .customer-card ul { margin-block: 1.55rem 0; }
    .order-total { text-align: end; margin-bottom: 2rem; }
    .order-details { min-width: 0; }
    .line-information { display: contents; }
    .staff-card { max-width: 51rem; margin-inline: auto; padding: 1.5rem; font-size: 1rem; overflow-wrap: anywhere; }
    .staff-card h2 { margin: 0 0 1rem; font-size: 1.5rem; }
    .staff-card .order-summary { margin: 0; }
    .staff-card ul { list-style: none; margin: 1.75rem 0 0; padding-inline: 2.8rem 2.6rem; }
    .staff-card li { display: grid; grid-template-columns: minmax(0, 1fr); align-items: start; margin: 0; }
    .staff-card li + li { border-top: 1px solid #e3dfe7; margin-top: 1.5rem; padding-top: 1.5rem; }
    .staff-card .line-information { display: block; min-width: 0; position: relative; }
    .staff-card .line-information::before { content: '•'; position: absolute; inset-inline-start: -1.25rem; }
    .staff-card .task-label { display: inline; margin-bottom: 0; }
    .staff-card .task-label::after { content: " · "; }
    .staff-card .rental-title { font-weight: 700; }
    .staff-card .rental-prices { inline-size: 16rem; font-size: .9375rem; margin-block-end: 2rem; }
    .staff-card .rental-appointments { line-height: 1.45; }
    .staff-card .rental-appointments .rental-presence-note { margin-block-start: .2rem; }
    .staff-card .rental-appointments p:has(strong) + p:not(:has(strong)):not(.rental-presence-note) { margin-top: 1.7rem; }
    .staff-card .work-preview { width: auto; height: auto; max-width: min(100%, 12rem); max-height: 17rem;
      margin: .75rem auto 0; transition: none; }
    .staff-card .work-preview:hover { transform: none; }
    .staff-card li > :not(.line-information):not(.work-preview) { grid-column: 1 / -1; }
    .staff-card vag-order-inspection { max-width: none; margin-block: 1.2rem 0; --inspection-heading-size: 1.125rem; --inspection-scan-height: 3rem; }
    .staff-card .scan-hint { margin: 1rem 0 0; }
    @container (min-width: 45rem) {
      .staff-card li.with-preview { grid-template-columns: minmax(0, 1fr) 12rem; column-gap: 1.5rem; }
      .staff-card .work-preview { margin: 0; justify-self: center; }
      .staff-card li.with-preview:first-child .work-preview { margin-top: -3rem; }
      .staff-card:has(li.with-preview:first-child) :is(.order-summary, .order-customer) { max-width: calc(100% - 15.5rem); }
    }
    @container (max-width: 36rem) {
      .staff-card { padding: .8rem; }
      .staff-card ul { padding-inline: 1.25rem .25rem; }
    }
    .customer-card .rental-presence-note { max-width: 25rem; }
    .scan-hint { color: #625e67; }
    .order-code { display: grid; grid-template-columns: minmax(0, 1fr); width: min(100%, 12.5rem); margin: 1.3rem auto 0; align-content: start; }
    .order-code .continue-rental { width: 100%; margin: 0; min-height: 2.9rem; padding-inline: .5rem; font-size: .9375rem; }
    vag-order-qr + .continue-rental { margin-top: .6rem; }
    @container (min-width: 39rem) {
      .with-code { display: grid; grid-template-columns: minmax(0, 1fr) 12.5rem; gap: 1.5rem; }
      .with-code .order-code { margin-top: .5rem; }
    }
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
    if (!this.staff()) return this.orders().filter(order => !['COMPLETED', 'CANCELLED', 'REJECTED', 'REFUNDED'].includes(order.status));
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

  protected readonly transferredToExtension = computed(() => this.employee() && !this.visibleOrders().length
    && this.orders().some(order => String(order.id) === this.focusedOrderId()
      && order.items.some(line => line.type === 'RENTING' && line.handedOverAt && !line.pickupOn)));

  // Kunden sehen eine Karte pro Werk. Für das Team bleibt die Bestellung als Einheit bearbeitbar.
  protected readonly cards = computed(() => this.visibleOrders().flatMap<OrderCard>(order => {
    if (this.staff() || !order.items.length) {
      return [{key: String(order.id), order, lines: order.items, customerLine: null, showTotal: false}];
    }
    return order.items.map((line, index) => ({
      key: order.id + '-' + line.artworkId, order, lines: [line], customerLine: line,
      showTotal: order.items.length > 1 && index === order.items.length - 1
    }));
  }));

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
    if (status === 'PROCESSION' && this.employee()) return this.labels.PAID;
    if (status === 'PROCESSION' && this.staff()) return 'Bezahlt';
    return this.labels[status] ?? status;
  }
}
