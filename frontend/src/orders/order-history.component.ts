import {CurrencyPipe, DatePipe} from '@angular/common';
import {Component, input, output} from '@angular/core';
import {OrderView, StaffAction} from './order.model';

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
                @if (line.depositCreditedOn) { <span> · Kaution gutgeschrieben</span> }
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
              <button [disabled]="pending()" (click)="update.emit({id: order.id, action:'COMPLETE'})">
                {{hasRentalPickup(order) ? 'Abholung abschließen' : 'Abschließen'}}
              </button>
            }
          </div>
        }
      </article>
    }
  `,
  styles: `.order { padding: 1rem; margin: 1rem 0; border: 1px solid #dedee2; border-radius: .75rem; }`
})
export class OrderHistoryComponent {
  readonly orders = input.required<OrderView[]>();
  readonly pending = input(false);
  readonly staff = input(false);
  readonly update = output<{id: number; action: StaffAction}>();

  protected onlyContinuations(order: OrderView): boolean {
    return order.items.length > 0 && order.items.every(line => line.rentalContinuation);
  }

  protected hasRentalPickup(order: OrderView): boolean {
    return order.items.some(line => line.rentalContinuation || line.depositAmount != null);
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
