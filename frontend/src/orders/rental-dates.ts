const dayMs = 86_400_000;

export interface RentalCalendarData {
  today: string;
  maxDays: number;
  rentable: boolean;
  blockedPeriods: {from: string; through: string}[];
  continuationStarts: string[];
  continuationOnly: boolean;
  holidays: string[];
}

export function addRentalDays(date: string, days: number): string {
  return new Date(Date.parse(date) + days * dayMs).toISOString().slice(0, 10);
}

export function rentalWeekday(date: string): number {
  return new Date(date).getUTCDay();
}

export function isServiceDay(date: string, holidays: readonly string[]): boolean {
  const weekday = rentalWeekday(date);
  return weekday >= 1 && weekday <= 5 && !holidays.includes(date);
}

export function isRentalEndDay(date: string, holidays: readonly string[]): boolean {
  const weekday = rentalWeekday(date);
  return weekday !== 5 && weekday !== 6 && isServiceDay(addRentalDays(date, 1), holidays);
}

export function earliestRentalEnd(from: string, holidays: readonly string[]): string {
  let through = from;
  while (!isRentalEndDay(through, holidays)) through = addRentalDays(through, 1);
  return through;
}

export function inclusiveRentalDays(from: string, through: string): number | null {
  const days = (Date.parse(through) - Date.parse(from)) / dayMs + 1;
  return Number.isInteger(days) && days > 0 ? days : null;
}

export function rentalDays(from: string, through: string): number | null {
  const start = rentalWeekday(from);
  if (start === 0 || start === 6) return null;
  return inclusiveRentalDays(from, through);
}
