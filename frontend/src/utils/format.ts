/** Small pure helpers shared by the feature views. */

/** Removes empty entries so they are not sent as query parameters. */
export function compactParams(
  params: Record<string, string | number | boolean | null | undefined>
): Record<string, string | number | boolean> {
  const result: Record<string, string | number | boolean> = {}
  for (const [key, value] of Object.entries(params)) {
    if (value === null || value === undefined || value === '') continue
    result[key] = value
  }
  return result
}

/** ISO amount + ISO 4217 code → localized currency text ("CNY 1,234,500.00"). */
export function formatMoney(
  amount: number | string | null | undefined,
  currency?: string | null,
  locale = 'en-US'
): string {
  if (amount === null || amount === undefined || amount === '') return '—'
  const value = typeof amount === 'number' ? amount : Number(amount)
  if (!Number.isFinite(value)) return '—'
  if (currency && /^[A-Za-z]{3}$/.test(currency)) {
    try {
      return new Intl.NumberFormat(locale, {
        style: 'currency',
        currency: currency.toUpperCase(),
        minimumFractionDigits: 2,
        maximumFractionDigits: 2
      }).format(value)
    } catch {
      // Unknown ISO code (Intl throws RangeError): fall through to plain formatting
    }
  }
  const number = new Intl.NumberFormat(locale, {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2
  }).format(value)
  return currency ? `${currency.toUpperCase()} ${number}` : number
}

/** ISO date (YYYY-MM-DD) passthrough with a placeholder for empty values. */
export function formatDate(value?: string | null): string {
  return value ? value : '—'
}

/** ISO instant → locale date-time; placeholder for empty values. */
export function formatDateTime(value?: string | null, locale = 'en-US'): string {
  if (!value) return '—'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value
  return new Intl.DateTimeFormat(locale, { dateStyle: 'medium', timeStyle: 'short' }).format(date)
}
