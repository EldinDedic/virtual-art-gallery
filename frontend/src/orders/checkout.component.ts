import {CurrencyPipe, DatePipe} from '@angular/common';
import {Component, computed, input, output} from '@angular/core';
import {FormControl, ReactiveFormsModule} from '@angular/forms';
import {useGalleryImageFallback} from '../gallery/gallery-image-source';
import {CartItem, CartRentalPeriod} from './cart';
import {CheckoutResult, TestOutcome} from './order.model';
import {addRentalDays} from './rental-dates';
import {RentalPeriodComponent} from './rental-period.component';

@Component({
  selector: 'vag-checkout',
  imports: [CurrencyPipe, DatePipe, ReactiveFormsModule, RentalPeriodComponent],
  template: `
    @if (result(); as payment) {
      <section class="checkout-result" aria-live="polite">
        @if (payment.order; as order) {
          <h2>Testzahlung bestätigt</h2>
          <p>Bestellung #{{order.id}} über {{order.total | currency:'EUR'}} wurde gespeichert.</p>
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
              <li>
                <img class="checkout-artwork-image" [src]="line.imageSrc" alt=""
                     loading="lazy" decoding="async" (error)="useImageFallback($event, line)">
                <div class="checkout-line-details">
                  <strong>{{line.title}}</strong>
                  @if (line.type === 'BUYING') {
                    <p>Kauf</p>
                  } @else if (line.rentFrom && line.rentThrough) {
                    <p>Leihe vom {{line.rentFrom}} bis {{line.rentThrough}}</p>
                    <p>Abholung am {{(addRentalDays(line.rentThrough, 1) + 'T00:00:00Z') | date:'EEEE, d. MMMM':'UTC'}} bis 17 Uhr</p>
                    @if (line.rentalQuote; as quote) {
                      <p>Mietgebühr · {{quote.rentalAmount | currency:'EUR'}}</p>
                      @if (quote.paidDeposit !== null) {
                        <p><strong>Kaution bereits bezahlt · {{quote.paidDeposit | currency:'EUR'}}</strong></p>
                        <p>Die Kaution wird bei der Abholung nach Ende der Anschlussleihe gutgeschrieben.</p>
                      } @else if (quote.depositDue > 0) {
                        <p><strong>Kaution · {{quote.depositDue | currency:'EUR'}}</strong></p>
                        <p>Der Kaufpreis des Bildes dient als Kaution. Die Kaution wird bei der Abholung nach Ende der letzten Leihperiode gutgeschrieben.</p>
                      }
                      @if (quote.continuation) {
                        <p>Das Bild bleibt bei dir.</p>
                      }
                    }
                    <button type="button" class="checkout-remove"
                            [disabled]="pending()" (click)="editRental.emit(line.artworkId)">
                      Zeitraum ändern
                    </button>
                  } @else {
                    <vag-rental-period [artworkId]="line.artworkId" [pending]="pending()"
                                       (selected)="setRental.emit($event)" />
                  }
                  <button type="button" class="checkout-remove"
                          [disabled]="pending()" (click)="removeLine.emit(line.artworkId)">
                    Entfernen
                  </button>
                </div>
                @if (line.type === 'BUYING' || (line.rentFrom && line.rentThrough)) {
                  <span class="checkout-line-amount">{{line.amount | currency:'EUR'}}</span>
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
      grid-template-columns: var(--checkout-image-width) minmax(0, 1fr) auto;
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
    .checkout-line-amount { white-space: nowrap; }
    li p { margin: .2rem 0; }
    .checkout-remove { padding: .25rem .5rem; margin: .25rem 0 0; }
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
      li { grid-template-columns: var(--checkout-image-width) minmax(0, 1fr); }
      .checkout-line-amount { grid-column: 2; }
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
  protected readonly addRentalDays = addRentalDays;

  readonly outcome = new FormControl<TestOutcome>('APPROVED', {nonNullable: true});
  readonly total = computed(() => this.lines().reduce((cents, line) => cents + Math.round(line.amount * 100), 0) / 100);
  readonly missingRentalDates = computed(() => this.lines().some(
    line => line.type === 'RENTING' && !line.rentalQuote
  ));
}
