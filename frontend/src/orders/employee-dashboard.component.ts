import {DatePipe} from '@angular/common';
import {HttpClient} from '@angular/common/http';
import {Component, computed, DestroyRef, inject, signal} from '@angular/core';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';
import {RouterLink} from '@angular/router';
import {CartLine, hasOpenDamage, OrderView, returnConditionLabels} from './order.model';

interface Task {
  key: string;
  orderId: number;
  customerId: number;
  title: string;
  date: string | null;
  detail: string;
}

function businessDate(): string {
  return new Intl.DateTimeFormat('sv-SE', {timeZone: 'Europe/Vienna', year: 'numeric', month: '2-digit', day: '2-digit'})
    .format(new Date());
}

function taskFor(order: OrderView, lines: CartLine[], date: string | null, detail: string): Task {
  return {
    key: `${order.id}:${date}:${lines.map(line => line.artworkId).join(',')}`,
    orderId: order.id,
    customerId: order.customerId,
    title: lines.map(line => `${line.title} (${line.type === 'RENTING' ? 'Leihe' : 'Kauf'})`).join(' · ')
      || 'Bestellung ohne Werkposition',
    date,
    detail
  };
}

function byAppointment(a: Task, b: Task): number {
  return (a.date ?? '9999-12-31').localeCompare(b.date ?? '9999-12-31') || a.orderId - b.orderId;
}

function dashboardTasks(orders: OrderView[], today: string) {
  const handovers: Task[] = [];
  const returns: Task[] = [];
  const cases: Task[] = [];

  for (const order of orders) {
    if (order.status === 'PENDING') {
      cases.push(taskFor(order, order.items, null, 'Bestellstatus offen · Zahlung prüfen'));
    }
    if (order.status === 'PAID' || order.status === 'PROCESSION') {
      const groups = new Map<string | null, CartLine[]>();
      for (const line of order.items.filter(item => !item.rentalContinuation && !item.handedOverAt)) {
        const date = line.deliveryOn ?? null;
        const lines = groups.get(date) ?? [];
        lines.push(line);
        groups.set(date, lines);
      }
      const detail = order.status === 'PAID' ? 'Annahme ausstehend' : 'Angenommen · Abholung offen';
      for (const [date, lines] of groups) {
        handovers.push(taskFor(order, lines, date, date ? detail : `${detail} · Ohne Abholtermin`));
        if (date && date < today) {
          cases.push(taskFor(order, lines, date, 'Abholtermin verstrichen'));
        } else if (!date) {
          const unscheduledRentals = lines.filter(line => line.type === 'RENTING');
          if (unscheduledRentals.length) {
            cases.push(taskFor(order, unscheduledRentals, null, 'Abholtermin der Leihe fehlt'));
          }
        }
      }
      if (!order.items.length) {
        cases.push(taskFor(order, [], null, 'Keine Werkposition vorhanden'));
      } else if (!groups.size && order.status === 'PAID') {
        handovers.push(taskFor(order, order.items, null, 'Anschlussleihe · Annahme ausstehend'));
      }
    }
    for (const line of order.items) {
      if (line.pickupReportable && line.pickupOn && line.pickupOn <= today && !line.pickupReportedAt) {
        returns.push(taskFor(order, [line], line.pickupOn, line.pickupOn < today ? 'Überfällig' : 'Heute fällig'));
      }
      if (hasOpenDamage(line) && line.returnCondition) {
        cases.push(taskFor(order, [line], null, `${returnConditionLabels[line.returnCondition]} · Admin-Prüfung ausstehend`));
      }
    }
  }

  handovers.sort(byAppointment);
  returns.sort(byAppointment);
  cases.sort(byAppointment);
  return {
    next: handovers.find(task => task.date !== null && task.date >= today),
    today: handovers.filter(task => task.date === today),
    handovers,
    returns,
    cases
  };
}

@Component({
  selector: 'vag-employee-dashboard',
  imports: [DatePipe, RouterLink],
  templateUrl: './employee-dashboard.component.html',
  styleUrl: './employee-dashboard.component.css'
})
export class EmployeeDashboardComponent {
  private readonly http = inject(HttpClient);
  private readonly destroyRef = inject(DestroyRef);
  private readonly orders = signal<OrderView[]>([]);
  protected readonly today = signal(businessDate());
  protected readonly state = signal<'loading' | 'ready' | 'error'>('loading');
  protected readonly work = computed(() => dashboardTasks(this.orders(), this.today()));
  protected readonly sections = computed(() => [
    {key: 'today', title: 'Heute zur Abholung', action: 'Übergabe starten', tasks: this.work().today,
      empty: 'Heute sind keine Abholungen offen.'},
    {key: 'handovers', title: 'Offene Übergaben', action: 'Bestellung öffnen', tasks: this.work().handovers,
      empty: 'Es stehen keine Annahmen oder Übergaben aus.'},
    {key: 'returns', title: 'Leihen mit Rückgabe', action: 'Rückgabe bearbeiten', tasks: this.work().returns,
      empty: 'Es sind keine Rückgaben fällig.'},
    {key: 'cases', title: 'Klärungsfälle', action: 'Fall prüfen', tasks: this.work().cases,
      empty: 'Keine offenen Klärungsfälle erkannt.'}
  ]);

  constructor() {
    this.refresh();
  }

  protected refresh(): void {
    this.state.set('loading');
    this.http.get<OrderView[]>('/api/staff/orders').pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: orders => {
        this.today.set(businessDate());
        this.orders.set(orders);
        this.state.set('ready');
      },
      error: () => this.state.set('error')
    });
  }
}
