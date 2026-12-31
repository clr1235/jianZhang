export const modes = { UNSET: '待设置', BASIC: '仅核对商品和数量', SPEC: '按规格核对' }
export type Mode = keyof typeof modes
export interface Variant {
  id?: number
  sku: string
  enabled: boolean
  attributes: Record<string, string>
}
export interface Entry {
  productId: number
  storeId: number
  marketplaceId: number
  name: string
  mode: Mode
  requiredAttributes: string[]
  sourceCount: number
  pendingCount: number
  productEnabled: boolean
  version: number
  variant: Variant
}
interface VariantDraft extends Omit<Variant, 'attributes'> {
  attributes: { name: string; value: string }[]
}
export interface Draft {
  id?: number
  storeId: number
  marketplaceId: number
  name: string
  enabled: boolean
  version?: number
  mode: Mode
  requiredAttributes: string[]
  variants: VariantDraft[]
}
export function blankVariant(): VariantDraft {
  return { sku: '', enabled: true, attributes: [] }
}
export function editProduct(rows: Entry[]): Draft {
  const product = rows[0]
  if (!product) throw new Error('商品不可用，请刷新列表')
  return {
    id: product.productId,
    storeId: product.storeId,
    marketplaceId: product.marketplaceId,
    name: product.name,
    enabled: product.productEnabled,
    version: product.version,
    mode: product.mode,
    requiredAttributes: [...product.requiredAttributes],
    variants: rows.map(({ variant }) => ({
      ...variant,
      attributes: Object.entries(variant.attributes).map(([name, value]) => ({ name, value })),
    })),
  }
}
// 商品、数量为固定核对项，仅保存需要额外核对的属性名。
export function checkFields(rule: Pick<Draft, 'mode' | 'requiredAttributes'>) {
  return rule.mode === 'SPEC' ? rule.requiredAttributes : []
}
export function previewRows(draft: Draft, index: number) {
  const attributes = draft.variants[index]?.attributes ?? []
  return [
    { label: '商品', value: draft.name },
    ...checkFields(draft).map((label) => ({
      label,
      value: attributes.find((attr) => attr.name.trim() === label)?.value.trim() || '',
    })),
    { label: '数量', value: '1 件' },
  ]
}
export function ruleError(draft: Draft) {
  if (draft.mode === 'UNSET') return '请选择核对方式'
  if (draft.mode === 'BASIC') return ''
  if (!draft.requiredAttributes.length) return '请至少选择一个必核属性'
  for (const field of draft.requiredAttributes) {
    const missing = draft.variants.find(
      (v) => v.enabled && !v.attributes.some((a) => a.name.trim() === field && a.value.trim()),
    )
    if (missing) return 'SKU ' + (missing.sku || '未命名') + ' 缺少必核属性「' + field + '」'
  }
  return ''
}
export function serialize({ id, ...draft }: Draft) {
  const variants = draft.variants.map((v) => {
    const attributes = Object.fromEntries(v.attributes.map((a) => [a.name.trim(), a.value.trim()]))
    if (Object.keys(attributes).length !== v.attributes.length)
      throw new Error('同一 SKU 的属性名称不能重复')
    return { ...v, sku: v.sku.trim(), attributes }
  })
  if (new Set(variants.map((v) => v.sku)).size !== variants.length)
    throw new Error('销售 SKU 不能重复')
  const error = ruleError(draft)
  if (error) throw new Error(error)
  return {
    url: '/api/settings/products' + (id ? '/' + id : ''),
    body: { ...draft, requiredAttributes: checkFields(draft), variants },
  }
}
interface Search {
  storeId: number | null
  marketplaceId: number | null
  keyword: string
  mode: Mode | ''
  page: number
}
async function request<T>(url: string, options?: RequestInit): Promise<T> {
  const response = await fetch(url, { cache: 'no-store', ...options })
  const result = await response.json()
  if (!response.ok) throw new Error(result.message || '商品请求失败，请重试')
  return result
}
export const products = {
  list({ storeId, marketplaceId, keyword, mode, page }: Search) {
    const query = new URLSearchParams({ keyword, page: String(page) })
    if (storeId) query.set('storeId', String(storeId))
    if (marketplaceId) query.set('marketplaceId', String(marketplaceId))
    if (mode) query.set('mode', mode)
    return request<{ items: Entry[]; total: number; page: number; size: number }>(
      '/api/products?' + query,
    )
  },
  detail: (id: number) => request<Entry[]>('/api/products/' + id),
  save(draft: Draft, csrf: string) {
    const { url, body } = serialize(draft)
    return request<{ id: number }>(url, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'X-CSRF-TOKEN': csrf },
      body: JSON.stringify(body),
    })
  },
}
