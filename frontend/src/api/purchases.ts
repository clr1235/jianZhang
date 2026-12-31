import type { PageResult } from './contracts'

export interface PurchaseRow {
  id: number
  storeId: number
  storeName: string
  salesOrderId: number | null
  orderNo: string | null
  platformId: number | null
  warehouseId: number | null
  purchaseNo: string | null
  purchasedOn: string
  total: string
  goods: string | null
  freight: string | null
  note: string | null
  version: number
  canUnlink: boolean
}
interface ActualItem {
  id?: number
  salesItemId: number | null
  name: string
  actualSpec: string | null
  quantity: number
}
export interface PurchaseDetail {
  header: PurchaseRow
  items: ActualItem[]
}
export type Draft = Omit<PurchaseRow, 'id' | 'version' | 'storeName' | 'orderNo' | 'canUnlink'> & {
  id?: number
  version?: number
  items: ActualItem[]
}
export function fromPurchase({ header: h, items }: PurchaseDetail): Draft {
  return {
    id: h.id,
    version: h.version,
    storeId: h.storeId,
    salesOrderId: h.salesOrderId,
    platformId: h.platformId,
    warehouseId: h.warehouseId,
    purchaseNo: h.purchaseNo,
    purchasedOn: h.purchasedOn,
    total: h.total,
    goods: h.goods,
    freight: h.freight,
    note: h.note,
    items: items.map((i) => ({ ...i })),
  }
}
export function cost(goods: string | null, freight: string | null) {
  const units = (s: string) => {
    const [whole, fraction = ''] = s.split('.')
    return BigInt(whole + fraction.padEnd(4, '0'))
  }
  if (!goods || !freight || ![goods, freight].every((v) => /^\d{1,15}(\.\d{1,4})?$/.test(v)))
    return ''
  const sum = (units(goods) + units(freight)).toString().padStart(5, '0')
  return sum.slice(0, -4) + '.' + sum.slice(-4)
}
async function request<T>(path: string, method = 'GET', body?: unknown, csrf?: string): Promise<T> {
  const response = await fetch('/api/purchases' + path, {
    method,
    cache: 'no-store',
    headers: csrf ? { 'Content-Type': 'application/json', 'X-CSRF-TOKEN': csrf } : {},
    body: JSON.stringify(body),
  })
  if (response.status === 204) return undefined as T
  const data = await response.json()
  if (!response.ok) throw new Error(data.message || '采购请求失败')
  return data
}
export const purchases = {
  list(
    storeId: number | null,
    order: number | null,
    unlinked: boolean,
    keyword: string,
    page: number,
  ) {
    const params = new URLSearchParams({ keyword, page: String(page), unlinked: String(unlinked) })
    if (storeId) params.set('storeId', String(storeId))
    if (order) params.set('salesOrderId', String(order))
    return request<PageResult<PurchaseRow>>('?' + params)
  },
  detail: (id: number) => request<PurchaseDetail>('/' + id),
  save: ({ id, ...body }: Draft, csrf: string) =>
    request<PurchaseDetail>(id ? '/' + id : '', id ? 'PUT' : 'POST', body, csrf),
  link: (row: PurchaseRow, salesOrderId: number | null, csrf: string) =>
    request<void>('/' + row.id + '/link', 'POST', { version: row.version, salesOrderId }, csrf),
}
