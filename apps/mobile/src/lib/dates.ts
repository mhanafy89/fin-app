/** Calendar helpers on plain ISO date strings, avoiding time-zone shifts from Date parsing. */

const pad = (n: number) => String(n).padStart(2, '0');

export function todayIso(now: Date = new Date()): string {
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`;
}

export function monthStart(isoDate: string): string {
  return `${isoDate.slice(0, 7)}-01`;
}

export function addMonths(periodStart: string, delta: number): string {
  const year = Number(periodStart.slice(0, 4));
  const month = Number(periodStart.slice(5, 7)) - 1 + delta;
  const y = year + Math.floor(month / 12);
  const m = ((month % 12) + 12) % 12;
  return `${y}-${pad(m + 1)}-01`;
}

export function isValidIsoDate(value: string): boolean {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) return false;
  const [y, m, d] = value.split('-').map(Number);
  const date = new Date(Date.UTC(y, m - 1, d));
  return date.getUTCFullYear() === y && date.getUTCMonth() === m - 1 && date.getUTCDate() === d;
}

export function monthLabel(periodStart: string, monthNames: string[]): string {
  return `${monthNames[Number(periodStart.slice(5, 7)) - 1]} ${periodStart.slice(0, 4)}`;
}

/**
 * Local calendar date of an ISO timestamp for display. In Arabic the date is wrapped in
 * left-to-right isolates so RTL text does not reorder "2026-12-16" into "16-12-2026".
 */
export function displayDate(timestamp: string, language: 'ar' | 'en'): string {
  const date = todayIso(new Date(timestamp));
  return language === 'ar' ? `⁦${date}⁩` : date;
}
