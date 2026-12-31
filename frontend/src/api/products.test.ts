import { it, expect } from 'vitest'
import { blankVariant, editProduct, serialize, type Entry } from './products'
const row: Entry = {
  productId: 1,
  storeId: 2,
  marketplaceId: 3,
  name: '水杯',
  mode: 'UNSET',
  productEnabled: true,
  version: 4,
  variant: { id: 5, enabled: true, sku: 'CUP', attributes: { 容量: '500 mL' } },
}
it('变体保留标识和自定义属性，不提交核对方式', () => {
  const draft = editProduct([row])
  expect(serialize(draft).body.variants).toEqual([row.variant])
  expect(serialize(draft).body).not.toHaveProperty('mode')
  draft.variants.push({ ...blankVariant(), sku: 'FIXED' })
  expect(serialize(draft).body.variants[1]?.attributes).toEqual({})
})
it('拒绝重复属性名或重复销售 SKU', () => {
  const draft = editProduct([row])
  draft.variants[0]?.attributes.push({ name: ' 容量', value: '600' })
  expect(() => serialize(draft)).toThrow('属性名称不能重复')
  expect(() => serialize(editProduct([row, row]))).toThrow('销售 SKU 不能重复')
})
