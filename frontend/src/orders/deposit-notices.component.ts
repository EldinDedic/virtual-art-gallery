import {CurrencyPipe} from '@angular/common';
import {HttpClient} from '@angular/common/http';
import {Component, computed, effect, inject, signal} from '@angular/core';
import {toSignal} from '@angular/core/rxjs-interop';
import {catchError, EMPTY, switchMap, timer} from 'rxjs';
import {DepositNotice} from './order.model';

@Component({
  selector: 'vag-deposit-notices',
  imports: [CurrencyPipe],
  template: `
    <div role="status">
      @for (notice of active(); track notice.orderId + ':' + notice.artworkId) {
        <div class="notice">
          <strong>{{notice.artworkTitle}} · {{notice.amount | currency:'EUR'}}</strong>
          <p>Die Überweisung der Kaution wurde veranlasst und wird innerhalb der nächsten drei Tage auf deinem Bankkonto wirksam.</p>
        </div>
      }
    </div>
  `,
  styles: `
    .notice { margin-block-end: 1rem; padding: 1rem; border: 1px solid #d9dfe2; border-radius: .75rem; background: #eef4f2; }
    p { margin: .35rem 0 0; }
  `
})
export class DepositNoticesComponent {
  private readonly http = inject(HttpClient);
  private readonly now = signal(Date.now());
  private readonly notices = toSignal(timer(0, 30_000).pipe(
    switchMap(() => this.http.get<DepositNotice[]>('/api/orders/deposit-notices').pipe(catchError(() => EMPTY)))
  ), {initialValue: []});

  protected readonly active = computed(() => this.notices().filter(notice => Date.parse(notice.expiresAt) > this.now()));

  constructor() {
    effect(onCleanup => {
      const expiry = Math.min(...this.active().map(notice => Date.parse(notice.expiresAt)));
      if (!Number.isFinite(expiry)) return;
      const timeout = setTimeout(() => this.now.set(Date.now()), Math.max(0, expiry - Date.now()));
      onCleanup(() => clearTimeout(timeout));
    });
  }
}
