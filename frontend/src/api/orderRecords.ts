import type { PageResult } from './contracts'
import { blankItem, serializeItem, type Order, type Scope } from './sales'

export const statuses = {
  MISSING_RATE: '待补汇率',
  MISSING_FEE: '待补平台费',
  PURCHASED: '已关联采购',
  AWAITING_PURCHASE: '待采购',
}
export interface Header extends Scope {
  id: number
  storeName: string
  siteName: string
  orderNo: string
  orderedOn: string
  currency: string
  salesTotal: string
  platformFee: string | null
  rateEffectiveOn: string | null
  rateToCny: string | null
  note: string | null
  creator: string
  editor: string
  createdAt: string
  updatedAt: string
  version: number
  purchased?: boolean
  products: string
}
interface StoredLine extends Omit<ReturnType<typeof serializeItem>, 'sku'> {
  lineId: number
  sku: string | null
}
export interface Detail {
  header: Header
  items: StoredLine[]
  history: { actor: string; time: string; changes: string[] }[]
}
export function orderStatus(h: Pick<Header, 'rateToCny' | 'platformFee' | 'purchased'>) {
  if (!h.purchased && h.rateToCny && h.platformFee !== null) return [statuses.AWAITING_PURCHASE]
  const labels: string[] = h.purchased ? [statuses.PURCHASED] : []
  if (!h.rateToCny) labels.push(statuses.MISSING_RATE)
  if (h.platformFee === null) labels.push(statuses.MISSING_FEE)
  return labels
}
export function draftFrom(detail: Detail): Order {
  const h = detail.header
  return {
    storeId: h.storeId,
    marketplaceId: h.marketplaceId,
    orderNo: h.orderNo,
    orderedOn: h.orderedOn,
    platformFee: h.platformFee ?? '',
    note: h.note ?? '',
    items: detail.items.map((line) => ({
      ...blankItem(line.lineId),
      ...line,
      sku: line.sku ?? '',
      attributes: [
        ...line.requiredAttributes,
        ...Object.keys(line.attributes).filter((key) => !line.requiredAttributes.includes(key)),
      ].map((name) => ({
        name,
        value: line.attributes[name] ?? '',
        required: line.requiredAttributes.includes(name),
      })),
    })),
  }
}
export class OrderError extends Error {
  constructor(
    message: string,
    readonly code: string,
    readonly status: number,
  ) {
    super(message)
  }
}
async function request<T>(path: string, options?: RequestInit): Promise<T> {
  const response = await fetch('/api/sales-orders' + path, { cache: 'no-store', ...options })
  const result = await response.json()
  if (!response.ok) throw new OrderError(result.message || '请求失败', result.code, response.status)
  return result
}
export const records = {
  list(filters: Record<string, number | string | null>) {
    const params = new URLSearchParams()
    for (const [key, value] of Object.entries(filters))
      if (value !== null && value !== '') params.set(key, String(value))
    return request<PageResult<Header>>('?' + params)
  },
  creators: () => request<{ id: number; name: string }[]>('/creators'),
  detail: (id: number) => request<Detail>('/' + id),
  edit: (header: Header, order: Order, csrf: string) =>
    request<Detail>('/' + header.id, {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json', 'X-CSRF-TOKEN': csrf },
      body: JSON.stringify({
        version: header.version,
        order: {
          ...order,
          platformFee: order.platformFee || null,
          note: order.note || null,
          items: order.items.map(serializeItem),
        },
      }),
    }),
}
