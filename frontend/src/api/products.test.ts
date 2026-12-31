import { it, expect } from 'vitest'
import { blankVariant, editProduct, previewRows, serialize, type Entry } from './products'
const row: Entry = {
  productId: 1,
  storeId: 2,
  marketplaceId: 3,
  name: '水杯',
  mode: 'BASIC',
  requiredAttributes: [],
  sourceCount: 0,
  pendingCount: 0,
  productEnabled: true,
  version: 4,
  variant: { id: 5, enabled: true, sku: 'CUP', attributes: { 容量: '500 mL' } },
}
it('变体保留标识和自定义属性，固定款只提交基础核对方式', () => {
  const draft = editProduct([row])
  expect(serialize(draft).body.variants).toEqual([row.variant])
  expect(serialize(draft).body.mode).toBe('BASIC')
  draft.variants.push({ ...blankVariant(), sku: 'FIXED' })
  expect(serialize(draft).body.variants[1]?.attributes).toEqual({})
})
it('拒绝重复属性名或重复销售 SKU', () => {
  const draft = editProduct([row])
  draft.variants[0]?.attributes.push({ name: ' 容量', value: '600' })
  expect(() => serialize(draft)).toThrow('属性名称不能重复')
  expect(() => serialize(editProduct([row, row]))).toThrow('销售 SKU 不能重复')
})

it('固定款只预览商品和数量，切换时保留档案属性但清除必核规格', () => {
  const draft = editProduct([row])
  draft.requiredAttributes = ['容量']
  expect(previewRows(draft, 0).map((r) => r.label)).toEqual(['商品', '数量'])
  expect(serialize(draft).body.requiredAttributes).toEqual([])
  expect(serialize(draft).body.variants[0]?.attributes).toEqual({ 容量: '500 mL' })
})
it('桌布核对尺寸，杯子只加颜色和容量，预览随变体变化', () => {
  const draft = editProduct([row])
  draft.mode = 'SPEC'
  draft.requiredAttributes = ['尺寸']
  draft.variants = [
    { sku: 'TB', enabled: true, attributes: [{ name: '尺寸', value: '140 × 180 cm' }] },
  ]
  expect(previewRows(draft, 0)[1]).toEqual({ label: '尺寸', value: '140 × 180 cm' })
  draft.requiredAttributes = ['颜色', '容量']
  draft.variants = ['500 mL', '750 mL'].map((value) => ({
    sku: value,
    enabled: true,
    attributes: [
      { name: '容量', value },
      { name: '颜色', value: '白色' },
      { name: '材质', value: '不锈钢' },
    ],
  }))
  expect(previewRows(draft, 0).map((r) => r.label)).toEqual(['商品', '颜色', '容量', '数量'])
  expect(previewRows(draft, 1)[2]?.value).toBe('750 mL')
})
it('待设置、空规则及缺失必核值不能保存，停用变体不拦截', () => {
  const draft = editProduct([row])
  draft.mode = 'UNSET'
  expect(() => serialize(draft)).toThrow('请选择核对方式')
  draft.mode = 'SPEC'
  expect(() => serialize(draft)).toThrow('至少选择')
  draft.requiredAttributes = ['容量']
  const other = { ...blankVariant(), sku: 'B' }
  draft.variants.push(other)
  expect(() => serialize(draft)).toThrow('SKU B 缺少')
  other.enabled = false
  expect(serialize(draft).body.requiredAttributes).toEqual(['容量'])
})
