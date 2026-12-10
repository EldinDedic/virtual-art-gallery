import {CurrencyPipe, DatePipe} from '@angular/common';
import {Component, input, output} from '@angular/core';
import {OrderView, RentalUpdate, StaffAction} from './order.model';

@Component({
  selector: 'vag-order-history',
  imports: [CurrencyPipe, DatePipe],
  template: `
    @if (!orders().length) { <p>{{pending() ? 'Bestellungen werden geladen …' : 'Keine Bestellungen vorhanden.'}}</p> }
    @for (order of orders(); track order.id) {
      <article class="order">
        <h2>Bestellung #{{order.id}}</h2>
        <p>{{order.date | date:'dd.MM.yyyy'}} · {{statusLabel(order.status)}} · Testzahlung</p>
        @if (staff()) { <p>Kundennummer {{order.customerId}}</p> }
        <ul>
          @for (line of order.items; track line.artworkId) {
            <li>
              {{line.title}} · {{line.type === 'RENTING' ? 'Leihe' : 'Kauf'}} · {{line.amount | currency:'EUR'}}
              @if (line.rentalContinuation) { <span> · Anschlussleihe</span> }
              @if (line.depositCharged && line.depositAmount != null) {
                <span> · Kaution {{line.depositAmount | currency:'EUR'}}</span>
                @if (line.depositCreditedOn) { <span> · Kaution in der Demo gutgeschrieben</span> }
              }
              @if (line.deliveryOn || line.pickupOn || (line.type === 'RENTING' && line.rentalContinuation)) {
                <div class="rental-appointments">
                  @if (line.deliveryOn) {
                    <p><strong>Lieferung</strong> am {{(line.deliveryOn + 'T00:00:00Z') | date:'EEEE, dd.MM.yyyy':'UTC'}} von 08:00 bis 17:00 Uhr</p>
                  }
                  @if (line.pickupOn) {
                    <p><strong>Abholung</strong> am {{(line.pickupOn + 'T00:00:00Z') | date:'EEEE, dd.MM.yyyy':'UTC'}} von 08:00 bis 17:00 Uhr</p>
                  } @else if (order.status !== 'CANCELLED' && order.status !== 'REJECTED') {
                    <p>Die Abholung findet nach der letzten Anschlussleihe statt.</p>
                  }
                  @if (line.deliveryOn || line.pickupOn) {
                    <p>Zu den genannten Terminen muss jemand am Lieferort anwesend sein.</p>
                  }
                </div>
              }
              @if (employee() && line.pickupReportable) {
                <button type="button" [disabled]="pending()" (click)="rentalUpdate.emit({id: order.id, artworkId: line.artworkId, action:'pickup'})">
                  Abholung nach Prüfung melden
                </button>
              }
              @if (!staff() && line.continuationAvailable) {
                <button type="button" [disabled]="pending()" (click)="continueRental.emit(line.artworkId)">
                  Anschlussleihe buchen
                </button>
              }
              @if (staff() && line.pickupReportedAt) {
                <p>Abholung nach Prüfung gemeldet.</p>
                @if (line.refundInitiatedAt) {
                  <p>Kautionsüberweisung veranlasst.</p>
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
        <strong>{{order.total | currency:'EUR'}}</strong>
        @if (staff()) {
          <div class="actions">
            @if (order.status === 'PAID') {
              <button [disabled]="pending()" (click)="update.emit({id: order.id, action:'ACCEPT'})">Annehmen</button>
            }
            @if (order.status === 'PAID' || order.status === 'PROCESSION') {
              <button [disabled]="pending()" (click)="update.emit({id: order.id, action:'REJECT'})">Ablehnen</button>
              <button [disabled]="pending()" (click)="update.emit({id: order.id, action:'CANCEL'})">Stornieren</button>
            }
            @if (order.status === 'PROCESSION' && !onlyContinuations(order)) {
              <button [disabled]="pending()" (click)="update.emit({id: order.id, action:'SHIP'})">Versendet</button>
            }
            @if (order.status === 'SHIPPED' || (order.status === 'PROCESSION' && onlyContinuations(order))) {
              <button [disabled]="pending() || awaitingPickup(order)" (click)="update.emit({id: order.id, action:'COMPLETE'})">Abschließen</button>
            }
          </div>
        }
      </article>
    }
  `,
  styles: `
    .order { padding: 1rem; margin: 1rem 0; border: 1px solid #dedee2; border-radius: .75rem; }
    li { margin-block: .65rem; }
    .rental-appointments p { margin-block: .25rem; }
  `
})
export class OrderHistoryComponent {
  readonly orders = input.required<OrderView[]>();
  readonly pending = input(false);
  readonly staff = input(false);
  readonly employee = input(false);
  readonly admin = input(false);
  readonly update = output<{id: number; action: StaffAction}>();
  readonly rentalUpdate = output<RentalUpdate>();
  readonly continueRental = output<number>();

  protected onlyContinuations(order: OrderView): boolean {
    return order.items.length > 0 && order.items.every(line => line.rentalContinuation);
  }

  protected awaitingPickup(order: OrderView): boolean {
    return order.items.some(line => line.pickupOn && !line.pickupReportedAt);
  }

  private readonly labels: Record<string, string> = {
    PAID: 'Testzahlung genehmigt',
    PROCESSION: 'Angenommen',
    SHIPPED: 'Versendet',
    COMPLETED: 'Abgeschlossen',
    REJECTED: 'Abgelehnt',
    CANCELLED: 'Storniert'
  };

  statusLabel(status: string): string {
    if (status === 'PROCESSION' && this.staff()) return 'Bezahlt';
    return this.labels[status] ?? status;
  }
}
