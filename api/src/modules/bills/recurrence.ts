import { addDays, addMonths, dayInMonth, monthOf } from '../../lib/dates.js';

export const FREQUENCIES = ['once', 'weekly', 'monthly', 'yearly', 'custom'] as const;
export type Frequency = (typeof FREQUENCIES)[number];

interface Schedule {
  frequency: Frequency;
  everyDays: number;
  dueDate: string;
  dueDay: number;
  period: string;
}

const countsDays = (frequency: Frequency) => frequency === 'weekly' || frequency === 'custom';

/** A series' slot for a bill: a date for day-based repeats, otherwise a month. */
export function periodFor(frequency: Frequency, dueDate: string): string {
  return countsDays(frequency) ? dueDate : monthOf(dueDate);
}

/**
 * The slot and due date that follow a bill. The slot moves in fixed steps, so a
 * series never gets two bills for one slot. The date follows the latest due
 * date, which may have been moved by hand.
 */
export function nextOccurrence(bill: Schedule): {
  period: string;
  dueDate: string;
} {
  if (countsDays(bill.frequency)) {
    const days = bill.frequency === 'weekly' ? 7 : bill.everyDays;
    const from = bill.dueDate > bill.period ? bill.dueDate : bill.period;
    return { period: addDays(bill.period, days), dueDate: addDays(from, days) };
  }
  const months = bill.frequency === 'yearly' ? 12 : 1;
  const due = monthOf(bill.dueDate);
  const from = due > bill.period ? due : bill.period;
  return {
    period: addMonths(bill.period, months),
    dueDate: dayInMonth(addMonths(from, months), bill.dueDay),
  };
}
