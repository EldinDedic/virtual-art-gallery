import {CurrencyPipe, DatePipe} from '@angular/common';
import {Component, computed, input, output} from '@angular/core';
import {FormControl, ReactiveFormsModule} from '@angular/forms';
import {useGalleryImageFallback} from '../gallery/gallery-image-source';
import {CartItem, CartRentalPeriod} from './cart';
import {CheckoutResult, TestOutcome} from './order.model';
import {rentalDays} from './rental-dates';
import {OrderQrComponent} from './order-qr.component';
import {RentalPeriodComponent} from './rental-period.component';

@Component({
  selector: 'vag-checkout',
  imports: [CurrencyPipe, DatePipe, ReactiveFormsModule, RentalPeriodComponent, OrderQrComponent],
  template: `
    @if (result(); as payment) {
      <section class="checkout-result" aria-live="polite">
        @if (payment.order; as order) {
          <h2>Testzahlung bestätigt</h2>
          <p>Bestellung #{{order.id}} über {{order.total | currency:'EUR'}} wurde gespeichert.</p>
          @for (line of order.items; track line.artworkId) {
            @if (line.qrToken && line.qrPurpose) {
              <vag-order-qr [title]="line.title" [token]="line.qrToken" [purpose]="line.qrPurpose" />
            }
          }
          <button type="button" (click)="history.emit()">Zur Bestellungshistorie</button>
        } @else if (payment.outcome === 'DECLINED') {
          <p>Die Testzahlung wurde abgelehnt. Du kannst einen anderen Testfall wählen.</p>
        } @else {
          <p>Der Checkout wurde abgebrochen.</p>
        }
      </section>
    }

    @if (lines().length) {
      <div class="checkout-layout">
        <section class="checkout-summary" aria-labelledby="order-summary">
          <h2 id="order-summary">Bestellübersicht</h2>
          <ul>
            @for (line of lines(); track line.artworkId) {
              @let quote = line.rentalQuote;
              <li>
                <img class="checkout-artwork-image" [src]="line.imageSrc" alt=""
                     loading="lazy" decoding="async" (error)="useImageFallback($event, line)">
                <div class="checkout-line-details">
                  <strong>{{line.title}}</strong>
                  @if (line.type === 'BUYING') {
                    <p>Kauf</p>
                  } @else if (line.rentFrom && line.rentThrough) {
                    <p class="checkout-rental-range">
                      Leihe von <time [attr.datetime]="line.rentFrom">{{(line.rentFrom + 'T00:00:00Z') | date:rentalDateFormat:'UTC'}}</time>
                      bis <time [attr.datetime]="line.rentThrough">{{(line.rentThrough + 'T00:00:00Z') | date:rentalDateFormat:'UTC'}}</time>
                    </p>
                    @if (quote?.deliveryOn; as delivery) {
                      <p>
                        Lieferung am <time [attr.datetime]="delivery">{{(delivery + 'T00:00:00Z') | date:rentalDateFormat:'UTC'}}</time>&ngsp;<span class="checkout-appointment-hours">zwischen <span class="checkout-time-range">08:00 – 17:00 Uhr</span></span>
                      </p>
                    } @else if (quote?.continuation) {
                      <p>Das Bild bleibt bei dir.</p>
                    }
                    @if (quote?.pickupOn; as pickup) {
                      <p>
                        Abholung am <time [attr.datetime]="pickup">{{(pickup + 'T00:00:00Z') | date:rentalDateFormat:'UTC'}}</time>&ngsp;<span class="checkout-appointment-hours">zwischen <span class="checkout-time-range">08:00 – 17:00 Uhr</span></span>
                      </p>
                    }
                  } @else {
                    <vag-rental-period [artworkId]="line.artworkId" [pending]="pending()" [continuationOnly]="line.continuationOnly === true"
                                       (selected)="setRental.emit($event)" />
                  }
                  @if (quote) {
                    @let days = line.rentFrom && line.rentThrough ? rentalDays(line.rentFrom, line.rentThrough) : null;
                    <div class="checkout-rental-prices">
                      @if (days !== null) {
                        <p class="checkout-daily-rate">Mietgebühr pro Tag · {{(quote.rentalAmount / days) | currency:'EUR'}}</p>
                      }
                      <p>Mietgebühr · {{quote.rentalAmount | currency:'EUR'}}</p>
                    </div>
                  }
                  <div class="checkout-line-controls">
                    <div class="checkout-line-actions">
                      @if (line.type === 'RENTING' && line.rentFrom && line.rentThrough) {
                        <button type="button" [disabled]="pending()" (click)="editRental.emit(line.artworkId)">
                          Zeitraum ändern
                        </button>
                      }
                      <button type="button" [disabled]="pending()" (click)="removeLine.emit(line.artworkId)">
                        Entfernen
                      </button>
                    </div>
                    @if (line.type === 'BUYING') {
                      <p class="checkout-line-amount">{{line.amount | currency:'EUR'}}</p>
                    }
                  </div>
                </div>
                @if (quote && (quote.paidDeposit !== null || quote.depositDue > 0)) {
                  <div class="checkout-rental-deposit">
                    <p>
                      {{quote.paidDeposit === null ? 'Der Kaufpreis des Bildes dient als Kaution. ' : ''}}Ist das Bild
                      bei der Abholung nach der letzten Leihperiode in einwandfreiem Zustand, wird die Kaution per
                      Sofortüberweisung zurückgezahlt.
                    </p>
                    @if (quote.paidDeposit !== null) {
                      <p class="checkout-line-amount"><strong>Kaution bereits bezahlt · {{quote.paidDeposit | currency:'EUR'}}</strong></p>
                    } @else {
                      <p class="checkout-line-amount"><strong>Kaution · {{quote.depositDue | currency:'EUR'}}</strong></p>
                    }
                  </div>
                }
              </li>
            }
          </ul>
          @if (!missingRentalDates()) {
            <p class="checkout-total"><strong>Gesamt</strong> <strong>{{total() | currency:'EUR'}}</strong></p>
          }
        </section>

        <section class="checkout-payment" aria-labelledby="demo-payment">
          <h2 id="demo-payment">Demo-Zahlung</h2>
          <p>Wähle einen Testfall. Es wird kein Geld abgebucht.</p>
          <label for="test-outcome">Testfall</label>
          <select id="test-outcome" [formControl]="outcome">
            <option value="APPROVED">Zahlung genehmigt</option>
            <option value="DECLINED">Zahlung abgelehnt</option>
          </select>
          <div class="checkout-actions">
            @if (missingRentalDates()) { <p>Wähle zuerst den Zeitraum für jedes Mietwerk.</p> }
            <button type="button" class="checkout-confirm" [disabled]="pending() || missingRentalDates()"
                    (click)="submit.emit(outcome.value)">
              {{pending() ? 'Wird geprüft …' : 'Testzahlung ausführen'}}
            </button>
            <button type="button" [disabled]="pending()" (click)="submit.emit('CANCELLED')">
              Checkout abbrechen
            </button>
          </div>
        </section>
      </div>
    } @else if (!result()) {
      <p>Dein Warenkorb ist leer.</p>
    }
  `,
  styles: `
    :host { display: block; }
    .checkout-layout { display: grid; grid-template-columns: minmax(0, 1.1fr) minmax(0, 1fr); gap: 1rem; }
    .checkout-layout section, .checkout-result {
      border: 1px solid #d9dfe2; border-radius: .75rem; padding: 1.5rem; background: white;
    }
    .checkout-summary { background: #eef4f2 !important; }
    h2 { margin-top: 0; }
    ul { list-style: none; margin: 0; padding: 0; }
    li {
      --checkout-image-width: clamp(3.5rem, 11vw, 6rem);
      display: grid;
      grid-template-columns: var(--checkout-image-width) minmax(0, 1fr);
      align-items: start;
      gap: .625rem .875rem;
      border-bottom: 1px solid #d9dfe2;
      padding: .85rem 0;
    }
    .checkout-artwork-image {
      display: block;
      max-inline-size: 100%;
      max-block-size: calc(var(--checkout-image-width) * 1.25);
      object-fit: contain;
      padding: .25rem;
      border: 2px solid #201e1c;
      background: white;
    }
    .checkout-line-details { overflow-wrap: anywhere; }
    .checkout-line-details > p { margin: .2rem 0; }
    .checkout-line-details time, .checkout-appointment-hours { display: inline-block; max-inline-size: 100%; }
    .checkout-time-range { white-space: nowrap; }
    .checkout-rental-range time, .checkout-appointment-hours { margin-inline-start: .55rem; }
    .checkout-rental-range time:first-of-type { margin-inline-end: .55rem; }
    .checkout-line-controls, .checkout-line-actions { display: flex; flex-wrap: wrap; }
    .checkout-line-controls { align-items: flex-end; gap: .5rem 1rem; margin-top: .375rem; }
    .checkout-line-actions { gap: .25rem; }
    .checkout-line-actions button { padding: .25rem .5rem; margin: 0; }
    .checkout-rental-deposit { grid-column: 2; display: grid; gap: .5rem; padding-top: 1.75rem; }
    .checkout-rental-deposit > p { max-inline-size: 55ch; margin: 0; }
    .checkout-line-amount, .checkout-rental-deposit > .checkout-line-amount {
      margin: 0;
      margin-inline-start: auto;
      text-align: end;
      overflow-wrap: anywhere;
    }
    .checkout-rental-prices {
      display: flex;
      flex-wrap: wrap;
      justify-content: flex-end;
      align-items: baseline;
      gap: .25rem 1rem;
      margin-top: .375rem;
      text-align: end;
    }
    .checkout-rental-prices > p { margin: 0; }
    .checkout-rental-prices + .checkout-line-controls { margin-top: .625rem; }
    .checkout-daily-rate { font-size: .875em; }
    .checkout-total { display: flex; justify-content: space-between; margin-bottom: 0; }
    select { display: block; width: 100%; max-width: none; margin-top: .35rem; }
    .checkout-actions { display: grid; gap: .5rem; margin-top: 1rem; }
    .checkout-actions button { width: 100%; margin: 0; }
    .checkout-confirm {
      --button-background: #1d554c;
      --button-text-color: #fff;
      --button-hover-background: var(--button-background);
    }
    .checkout-result { margin-bottom: 1rem; }
    @media (max-width: 700px) { .checkout-layout { grid-template-columns: 1fr; } }
    @media (max-width: 520px) {
      .checkout-rental-range time, .checkout-rental-range time:first-of-type, .checkout-appointment-hours { margin-inline: 0; }
      .checkout-line-controls { flex-direction: column; align-items: stretch; }
      .checkout-rental-deposit { grid-column: 1 / -1; padding-top: .375rem; }
    }
  `
})
export class CheckoutComponent {
  readonly lines = input.required<CartItem[]>();
  readonly pending = input(false);
  readonly result = input<CheckoutResult | null>(null);
  readonly removeLine = output<number>();
  readonly setRental = output<CartRentalPeriod>();
  readonly editRental = output<number>();
  readonly submit = output<TestOutcome>();
  readonly history = output<void>();
  protected readonly useImageFallback = useGalleryImageFallback;
  protected readonly rentalDays = rentalDays;
  protected readonly rentalDateFormat = 'ccc, d. MMM y';

  readonly outcome = new FormControl<TestOutcome>('APPROVED', {nonNullable: true});
  readonly total = computed(() => this.lines().reduce((cents, line) => cents + Math.round(line.amount * 100), 0) / 100);
  readonly missingRentalDates = computed(() => this.lines().some(
    line => line.type === 'RENTING' && !line.rentalQuote
  ));
}
