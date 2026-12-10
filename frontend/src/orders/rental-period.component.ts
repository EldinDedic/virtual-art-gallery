import {HttpClient} from '@angular/common/http';
import {Component, computed, DestroyRef, ElementRef, inject, input, output, signal, viewChild} from '@angular/core';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';
import {CartRentalPeriod} from './cart';
import {addRentalDays, earliestRentalEnd, isRentalEndDay, isServiceDay, RentalCalendarData, rentalDays, rentalWeekday}
  from './rental-dates';

type Field = 'from' | 'through';

const shortDate = new Intl.DateTimeFormat('de-AT', {dateStyle: 'medium', timeZone: 'UTC'});
const longDate = new Intl.DateTimeFormat('de-AT', {dateStyle: 'full', timeZone: 'UTC'});
const monthFormat = new Intl.DateTimeFormat('de-AT', {month: 'long', year: 'numeric', timeZone: 'UTC'});

@Component({
  selector: 'vag-rental-period',
  template: `
    <fieldset [disabled]="pending()" (keydown.escape)="closeCalendar()">
      <legend>Mietzeitraum</legend>
      <button #fromButton type="button" class="date-trigger" aria-label="Leihe von"
              [attr.aria-expanded]="field() === 'from'" (click)="openCalendar('from')">
        <span>Leihe von</span><strong>{{displayDate(from())}}</strong>
      </button>
      <button #throughButton type="button" class="date-trigger" aria-label="Leihe bis"
              [attr.aria-expanded]="field() === 'through'" [disabled]="!from() || loading()"
              (click)="openCalendar('through')">
        <span>Leihe bis</span><strong>{{displayDate(through())}}</strong>
      </button>

      @if (field()) {
        @if (loading()) {
          <p role="status">Kalender wird geladen …</p>
        } @else if (failed()) {
          <p role="alert">Der Kalender konnte nicht geladen werden.</p>
          <button type="button" class="apply" (click)="loadCalendar()">Erneut versuchen</button>
        } @else if (calendar()?.rentable === false) {
          <p role="status">Das Werk ist derzeit nicht zur Leihe verfügbar.</p>
        } @else if (calendar()) {
          <div class="calendar" role="group" [attr.aria-label]="field() === 'from' ? 'Kalender für Mietbeginn' : 'Kalender für Mietende'">
            <div class="calendar-month">
              <button type="button" aria-label="Vorheriger Monat" [disabled]="!canMove(-1)" (click)="moveMonth(-1)">‹</button>
              <strong aria-live="polite">{{monthLabel()}}</strong>
              <button type="button" aria-label="Nächster Monat" [disabled]="!canMove(1)" (click)="moveMonth(1)">›</button>
            </div>
            <div class="calendar-days">
              @for (weekday of weekdays; track weekday) { <span aria-hidden="true">{{weekday}}</span> }
              @for (day of days(); track $index) {
                @if (day) {
                  <button type="button" [attr.data-date]="day.date" [attr.aria-label]="day.label"
                          [attr.aria-pressed]="day.selected" [disabled]="!day.enabled"
                          (click)="selectDate(day.date)">{{day.number}}</button>
                } @else {
                  <span aria-hidden="true"></span>
                }
              }
            </div>
          </div>
        }
      }

      <button type="button" class="apply" [disabled]="!canApply()" (click)="apply()">
        Zeitraum übernehmen
      </button>
    </fieldset>
  `,
  styles: `
    :host { display: block; min-inline-size: 0; }
    fieldset { min-inline-size: 0; margin: .5rem 0; padding: 0; border: 0; }
    legend { margin-block-end: .4rem; padding: 0; font-weight: 600; }
    .date-trigger {
      display: grid; gap: .15rem; width: min(100%, 13rem); margin-block-end: .4rem; padding: .4rem .55rem;
      border: 1px solid #c5bac3; background: white; text-align: start;
    }
    .date-trigger:hover:not(:disabled) { background: #e8e1ee; color: #302638; }
    .date-trigger:disabled, .calendar button:disabled, .apply:disabled { cursor: default; }
    .apply { padding: .25rem .5rem; }
    p { margin: .4rem 0; }
    .calendar { max-inline-size: 20rem; margin-block: .4rem; padding: .3rem; background: white; border: 1px solid #c5bac3; border-radius: .4rem; }
    .calendar-month { display: grid; grid-template-columns: auto minmax(0, 1fr) auto; align-items: center; gap: .25rem; text-align: center; }
    .calendar-month button { padding: .2rem .4rem; font-size: 1rem; }
    .calendar-days { display: grid; grid-template-columns: repeat(7, minmax(0, 1fr)); gap: .1rem; margin-block-start: .2rem; }
    .calendar-days span { text-align: center; font-size: .75rem; }
    .calendar-days button { min-block-size: 1.65rem; padding: 0; font-size: .82rem; }
    .calendar-days button:disabled { background: #e9e9eb; color: #646267; opacity: 1; }
    .calendar-days button[aria-pressed="true"]:not(:disabled) { background: #285b9a; color: white; }
  `
})
export class RentalPeriodComponent {
  readonly artworkId = input.required<number>();
  readonly continuationOnly = input(false);
  readonly pending = input(false);
  readonly selected = output<CartRentalPeriod>();

  private readonly http = inject(HttpClient);
  private readonly destroyRef = inject(DestroyRef);
  private readonly fromButton = viewChild<ElementRef<HTMLButtonElement>>('fromButton');
  private readonly throughButton = viewChild<ElementRef<HTMLButtonElement>>('throughButton');
  protected readonly weekdays = ['Mo', 'Di', 'Mi', 'Do', 'Fr', 'Sa', 'So'];
  protected readonly from = signal('');
  protected readonly through = signal('');
  protected readonly field = signal<Field | null>(null);
  protected readonly calendar = signal<RentalCalendarData | null>(null);
  protected readonly loading = signal(false);
  protected readonly failed = signal(false);
  private readonly month = signal('');

  protected readonly monthLabel = computed(() => monthFormat.format(new Date(this.month() + '-01')));
  protected readonly canApply = computed(() => this.available(this.from(), this.through()));
  protected readonly days = computed(() => {
    const first = this.month() + '-01';
    const length = new Date(this.shiftMonth(1) + '-01').getTime() - new Date(first).getTime();
    const offset = (rentalWeekday(first) + 6) % 7;
    const days = Array.from({length: length / 86_400_000}, (_, index) => {
      const date = addRentalDays(first, index);
      return {
        date, number: index + 1, label: longDate.format(new Date(date)),
        selected: date === (this.field() === 'from' ? this.from() : this.through()),
        enabled: this.field() === 'from'
          ? this.available(date, earliestRentalEnd(date, this.calendar()?.holidays ?? []))
          : this.available(this.from(), date),
      };
    });
    return [...Array<null>(offset).fill(null), ...days];
  });

  protected displayDate(date: string): string {
    return date ? shortDate.format(new Date(date)) : 'Datum wählen';
  }

  protected openCalendar(field: Field): void {
    if (this.field() === field) {
      this.closeCalendar();
      return;
    }
    this.field.set(field);
    const date = field === 'through'
      ? this.through() || earliestRentalEnd(this.from(), this.calendar()?.holidays ?? [])
      : this.from();
    const month = date.slice(0, 7);
    if (field === 'from' || !this.calendar() || month !== this.month()) this.loadCalendar(month);
  }

  protected loadCalendar(month = this.month()): void {
    if (this.loading()) return;
    this.month.set(month);
    this.loading.set(true);
    this.failed.set(false);
    const params: Record<string, string> = {};
    if (month) params['monthStart'] = month + '-01';
    if (this.continuationOnly()) params['continuationOnly'] = 'true';
    this.http.get<RentalCalendarData>('/api/orders/rental-calendar/' + this.artworkId(), {params})
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: calendar => {
          this.calendar.set(calendar);
          this.month.set(month || calendar.today.slice(0, 7));
          this.loading.set(false);
        },
        error: () => {
          this.calendar.set(null);
          this.failed.set(true);
          this.loading.set(false);
        }
      });
  }

  protected canMove(step: number): boolean {
    const calendar = this.calendar()!;
    const earliest = this.field() === 'from' ? calendar.today : this.from();
    const month = this.shiftMonth(step);
    if (month < earliest.slice(0, 7)) return false;
    return this.field() === 'from' || month <= addRentalDays(this.from(), calendar.maxDays - 1).slice(0, 7);
  }

  protected moveMonth(step: number): void {
    this.loadCalendar(this.shiftMonth(step));
  }

  protected selectDate(date: string): void {
    if (this.field() === 'from') {
      this.from.set(date);
      if (!this.available(date, this.through())) this.through.set('');
    } else {
      this.through.set(date);
    }
    this.closeCalendar();
  }

  protected closeCalendar(): void {
    const field = this.field();
    if (!field) return;
    this.field.set(null);
    (field === 'from' ? this.fromButton() : this.throughButton())?.nativeElement.focus();
  }

  protected apply(): void {
    const calendar = this.calendar();
    if (!calendar || !this.canApply()) return;
    this.selected.emit({artworkId: this.artworkId(), from: this.from(), through: this.through()});
  }

  private shiftMonth(step: number): string {
    const date = new Date(this.month() + '-01');
    date.setUTCMonth(date.getUTCMonth() + step);
    return date.toISOString().slice(0, 7);
  }

  private available(from: string, through: string): boolean {
    const calendar = this.calendar();
    const days = rentalDays(from, through);
    if (!calendar?.rentable || this.loading() || from < calendar.today || days === null || days > calendar.maxDays) return false;
    const holidays = calendar.holidays ?? [];
    const delivery = addRentalDays(from, -1);
    return isRentalEndDay(through, holidays)
      && (calendar.continuationStarts?.includes(from)
        || (!this.continuationOnly() && !calendar.continuationOnly && rentalWeekday(from) !== 1
          && delivery > calendar.today && isServiceDay(delivery, holidays)))
      && !calendar.blockedPeriods.some(period => period.from <= through && period.through >= from);
  }
}
