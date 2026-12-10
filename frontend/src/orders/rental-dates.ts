const dayMs = 86_400_000;

export interface RentalCalendarData {
  today: string;
  maxDays: number;
  rentable: boolean;
  blockedPeriods: {from: string; through: string}[];
  continuationMondays?: string[];
}

export function addRentalDays(date: string, days: number): string {
  return new Date(Date.parse(date) + days * dayMs).toISOString().slice(0, 10);
}

export function rentalWeekday(date: string): number {
  return new Date(date).getUTCDay();
}

export function earliestRentalEnd(from: string): string {
  return rentalWeekday(from) === 5 ? addRentalDays(from, 2) : from;
}

export function rentalDays(from: string, through: string): number | null {
  const days = (Date.parse(through) - Date.parse(from)) / dayMs + 1;
  if (!Number.isInteger(days) || days < 1) return null;
  const start = rentalWeekday(from);
  if (start === 0 || start === 6 || rentalWeekday(through) === 6 || through < earliestRentalEnd(from)) return null;
  return days;
}
