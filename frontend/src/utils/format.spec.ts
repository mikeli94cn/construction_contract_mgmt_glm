import { describe, expect, it } from 'vitest'
import { compactParams, formatDate, formatDateTime, formatMoney } from './format'

describe('formatMoney', () => {
  it('formats an amount with its ISO currency', () => {
    expect(formatMoney(1234.5, 'USD')).toBe('$1,234.50')
  })

  it('always shows two decimals', () => {
    expect(formatMoney(1250000, 'CNY')).toMatch(/1,250,000\.00$/)
  })

  it('accepts strings and lower-case currency codes', () => {
    expect(formatMoney('99.999', 'eur')).toMatch(/100\.00$/) // rounded to 2 decimals by Intl
  })

  it('uses a plain prefix for codes Intl does not know', () => {
    expect(formatMoney(10, 'ab')).toBe('AB 10.00')
  })

  it('formats without a currency code', () => {
    expect(formatMoney(1500, null)).toBe('1,500.00')
    expect(formatMoney(1500)).toBe('1,500.00')
  })

  it('renders a placeholder for missing or invalid amounts', () => {
    expect(formatMoney(null, 'CNY')).toBe('—')
    expect(formatMoney(undefined)).toBe('—')
    expect(formatMoney('abc', 'CNY')).toBe('—')
  })
})

describe('formatDate / formatDateTime', () => {
  it('passes ISO dates through and placeholders empties', () => {
    expect(formatDate('2026-01-15')).toBe('2026-01-15')
    expect(formatDate(null)).toBe('—')
    expect(formatDate('')).toBe('—')
  })

  it('renders instants in a readable form and returns invalid input untouched', () => {
    expect(formatDateTime('2026-01-15T08:30:00Z')).toMatch(/2026/)
    expect(formatDateTime('not-a-date')).toBe('not-a-date')
    expect(formatDateTime(undefined)).toBe('—')
  })
})

describe('compactParams', () => {
  it('drops empty values but keeps zero and false', () => {
    expect(compactParams({ keyword: '', status: undefined, page: 0, size: 20, flag: false, x: null })).toEqual({
      page: 0,
      size: 20,
      flag: false
    })
  })
})
