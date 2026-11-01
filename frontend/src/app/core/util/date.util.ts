const KOLKATA_TIME_ZONE = 'Asia/Kolkata';

const dateTimeFormatter = new Intl.DateTimeFormat('en-IN', {
  timeZone: KOLKATA_TIME_ZONE,
  day: '2-digit',
  month: 'short',
  year: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
  hour12: true,
});

const dateFormatter = new Intl.DateTimeFormat('en-IN', {
  timeZone: KOLKATA_TIME_ZONE,
  day: '2-digit',
  month: 'short',
  year: 'numeric',
});

function toDate(value: string | null | undefined): Date | null {
  if (!value) {
    return null;
  }
  const parsed = new Date(value);
  return Number.isNaN(parsed.getTime()) ? null : parsed;
}

/** Formats an API UTC ISO timestamp in Asia/Kolkata. */
export function formatKolkataDateTime(value: string | null | undefined): string {
  const date = toDate(value);
  return date ? dateTimeFormatter.format(date) : '—';
}

/** Formats an API UTC ISO timestamp as an Asia/Kolkata date. */
export function formatKolkataDate(value: string | null | undefined): string {
  const date = toDate(value);
  return date ? dateFormatter.format(date) : '—';
}

/**
 * Converts a date input (YYYY-MM-DD) to the UTC instant at the start of that
 * day in Asia/Kolkata. India has a fixed +05:30 offset and no DST.
 */
export function kolkataStartOfDayIso(dateValue: string): string | null {
  if (!dateValue) {
    return null;
  }
  const date = new Date(`${dateValue}T00:00:00+05:30`);
  return Number.isNaN(date.getTime()) ? null : date.toISOString();
}

/**
 * Converts a date input (YYYY-MM-DD) to the UTC instant at the end of that
 * day in Asia/Kolkata.
 */
export function kolkataEndOfDayIso(dateValue: string): string | null {
  if (!dateValue) {
    return null;
  }
  const date = new Date(`${dateValue}T23:59:59.999+05:30`);
  return Number.isNaN(date.getTime()) ? null : date.toISOString();
}

/** True when the given API instant has already been reached. */
export function isAtOrAfterNow(value: string | null | undefined): boolean {
  const date = toDate(value);
  return date ? date.getTime() <= Date.now() : true;
}
