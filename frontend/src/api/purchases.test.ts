import { expect, it } from 'vitest'
import { cost, corrected, purchaseBody } from './purchases'
it('含运成本按四位小数求和，区分未知与免运费', () => {
  expect(cost('0.1001', '0.2002')).toBe('0.3003')
  expect(cost('10', '0')).toBe('10.0000')
  expect(cost('10', null)).toBe('')
  expect(cost('10', '0.00001')).toBe('')
})

it('修正与销售行选择无关，提交时仅携带本次新增的片段', () => {
  const original = { name: '桌布', actualSpec: '140 × 180 cm', quantity: 2 }
  expect(corrected({ ...original }, original)).toBe(false)
  expect(corrected({ ...original, quantity: 1 }, original)).toBe(true)
  const paste = { batchId: 'a', segment: 1, raw: '桌布', action: 'ADD' as const }
  const body = purchaseBody({
    storeId: 1,
    salesOrderId: null,
    platformId: null,
    warehouseId: null,
    purchaseNo: null,
    purchasedOn: '2026-01-02',
    total: '12',
    goods: null,
    freight: null,
    note: null,
    history: [],
    items: [
      { ...original, salesItemId: 1, id: 1, original },
      { ...original, salesItemId: null, original, paste },
    ],
  })
  expect(body.sources).toEqual([{ ...paste, index: 1 }])
  expect(body).not.toHaveProperty('history')
  expect(body.items[0]).not.toHaveProperty('original')
})
