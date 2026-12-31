export interface Scope {
  storeId: number
  marketplaceId: number
}
export interface Exchange {
  currency: string
  rateToCny: string | null
  effectiveOn: string | null
}
interface Snapshot {
  skuId: number
  sku: string
  name: string
  mode: 'BASIC' | 'SPEC'
  attributes: Record<string, string>
  requiredAttributes: string[]
  salePieces: number
  packPieces: number
}
export interface Item {
  lineId?: number
  key: number
  skuId: number | null
  sku: string
  name: string
  mode: 'BASIC' | 'SPEC' | ''
  attributes: { name: string; value: string; required: boolean }[]
  quantity: number
  lineTotal: string
  salePieces: number
  packPieces: number
}
export function blankItem(key: number): Item {
  return {
    key,
    skuId: null,
    sku: '',
    name: '',
    mode: '',
    attributes: [],
    quantity: 1,
    lineTotal: '',
    salePieces: 1,
    packPieces: 1,
  }
}
export function match(item: Item, source: Snapshot) {
  item.skuId = source.skuId
  item.sku = source.sku
  item.name = source.name
  item.mode = source.mode
  item.salePieces = source.salePieces
  item.packPieces = source.packPieces
  item.attributes = Object.entries(source.attributes)
    .sort(([a], [b]) => source.requiredAttributes.indexOf(a) - source.requiredAttributes.indexOf(b))
    .map(([name, value]) => ({ name, value, required: source.requiredAttributes.includes(name) }))
}
export function serializeItem(item: Item) {
  if (!item.mode) throw new Error('请匹配销售 SKU 或选择临时商品的核对方式')
  if (!item.name.trim()) throw new Error('请填写商品名称')
  const attributes = Object.fromEntries(item.attributes.map((a) => [a.name.trim(), a.value.trim()]))
  if (Object.keys(attributes).length !== item.attributes.length)
    throw new Error('同一商品的属性名称不能重复')
  const requiredAttributes =
    item.mode === 'SPEC' ? item.attributes.filter((a) => a.required).map((a) => a.name.trim()) : []
  if (item.mode === 'SPEC' && !requiredAttributes.length) throw new Error('请至少选择一个必核属性')
  return {
    lineId: item.lineId,
    skuId: item.skuId,
    sku: item.sku.trim() || null,
    name: item.name.trim(),
    quantity: item.quantity,
    lineTotal: item.lineTotal,
    salePieces: item.salePieces,
    packPieces: item.packPieces,
    mode: item.mode,
    attributes,
    requiredAttributes,
  }
}
export interface Order extends Scope {
  orderedOn: string
  orderNo: string
  platformFee: string
  note: string
  items: Item[]
}
interface Saved {
  id: number
  orderNo: string
  currency: string
  salesTotal: string
  rateToCny: string | null
}
const base = '/api/sales-orders'
async function request<T>(path: string, options?: RequestInit): Promise<T> {
  const response = await fetch(base + path, { cache: 'no-store', ...options })
  const data = await response.json()
  if (!response.ok) throw new Error(data.message || '请求失败，请重试')
  return data
}
function query(scope: Scope, extra: Record<string, string>) {
  return new URLSearchParams({
    storeId: String(scope.storeId),
    marketplaceId: String(scope.marketplaceId),
    ...extra,
  })
}
export const sales = {
  exchange: (scope: Scope, date: string) =>
    request<Exchange>('/exchange?' + query(scope, { date })),
  lookup: (scope: Scope, sku: string) => request<Snapshot[]>('/sku?' + query(scope, { sku })),
  save: (order: Order, csrf: string) =>
    request<Saved>('', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'X-CSRF-TOKEN': csrf },
      body: JSON.stringify({
        ...order,
        platformFee: order.platformFee || null,
        items: order.items.map(serializeItem),
      }),
    }),
}

function scaled(value: string, places: number) {
  const [whole, fraction = ''] = value.split('.')
  return BigInt(whole + fraction.padEnd(places, '0'))
}
function decimal(value: bigint, places: number) {
  const digits = (value < 0n ? -value : value).toString().padStart(places + 1, '0')
  return (value < 0n ? '-' : '') + digits.slice(0, -places) + '.' + digits.slice(-places)
}
// 行金额已是整行合计。原币保留四位，折人民币时一次舍入到分。
export function totals(amounts: string[], fee: string, rate?: string | null) {
  const valid = (value: string) => /^\d{1,15}(\.\d{1,4})?$/.test(value)
  if (!amounts.length || !amounts.every(valid)) return null
  const sum = amounts.reduce((n, v) => n + scaled(v, 4), 0n)
  const payable = valid(fee) ? sum - scaled(fee, 4) : null
  function convert(n: bigint) {
    if (!rate) return null
    const product = n * scaled(rate, 10)
    return decimal((product + (product < 0n ? -1n : 1n) * 500000000000n) / 1000000000000n, 2)
  }
  return {
    sales: decimal(sum, 4),
    salesCny: convert(sum),
    net: payable === null ? null : decimal(payable, 4),
    netCny: payable === null ? null : convert(payable),
  }
}
