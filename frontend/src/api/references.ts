import type { DecimalString } from './contracts'

export const categories = { PLATFORM: '采购平台', WAREHOUSE: '中转仓', CARRIER: '物流商' }
export type Kind = keyof typeof categories

export interface Reference {
  id: number
  kind: Kind
  code: string
  name: string
  city: string | null
  enabled: boolean
  preferred: boolean
  version: number
}
export interface Quote {
  id: number
  carrierId: number
  marketplaceId: number
  serviceCode: string
  effectiveOn: string
  pricePerKg: DecimalString
  fixedFee: DecimalString
  enabled: boolean
  version: number
}
export interface Directory {
  items: Reference[]
  quotes: Quote[]
}
export interface Trial {
  carrierId: number
  marketplaceId: number
  date: string
  serviceCode: string
  weightKg: string
}
export interface Estimate {
  quote: Quote
  weightKg: string
  amount: string
}
export type Draft<T extends Reference | Quote> = Omit<T, 'id' | 'version'> & {
  id?: number
  version?: number
}

const base = '/api/settings/references'
async function request<T>(url: string, body?: unknown, csrf?: string): Promise<T> {
  const response = await fetch(
    url,
    body
      ? {
          method: 'POST',
          headers: { 'Content-Type': 'application/json', 'X-CSRF-TOKEN': csrf ?? '' },
          body: JSON.stringify(body),
        }
      : { cache: 'no-store' },
  )
  const data = await response.json()
  if (!response.ok) throw new Error(data.message ?? '请求失败，请重试')
  return data
}

export const references = {
  all: () => request<Directory>(base),
  save: ({ id, ...item }: Draft<Reference>, csrf: string) =>
    request<{ id: number }>(base + (id ? '/' + id : ''), item, csrf),
  saveQuote: ({ id, ...quote }: Draft<Quote>, csrf: string) =>
    request<{ id: number }>(base + '/quotes' + (id ? '/' + id : ''), quote, csrf),
  options: () => request<Reference[]>('/api/references'),
  lines: (carrierId: number, marketplaceId: number, date: string) =>
    request<Quote[]>(
      '/api/references/quotes?' +
        new URLSearchParams({
          carrierId: String(carrierId),
          marketplaceId: String(marketplaceId),
          date,
        }),
    ),
  estimate: (trial: Trial, csrf: string) =>
    request<Estimate>('/api/references/estimate', trial, csrf),
}
