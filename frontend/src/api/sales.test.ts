import { it, expect } from 'vitest'
import { blankItem, match, serializeItem, totals } from './sales'
it('行总额只计一次，汇率与平台费缺失不按零处理', () => {
  expect(totals(['39.9000', '10.10'], '7.50', '7.2000000000')).toEqual({
    sales: '50.0000',
    net: '42.5000',
    salesCny: '360.00',
    netCny: '306.00',
  })
  expect(totals(['1'], '')).toEqual({ sales: '1.0000', net: null, netCny: null, salesCny: null })
  expect(totals(['0.005'], '0', '1')?.netCny).toBe('0.01')
  expect(totals([''], '0', '1')).toBeNull()
})
it('临时固定款无须建档，按规格核对必须选属性', () => {
  const item = blankItem(1)
  item.name = '滤勺'
  item.mode = 'BASIC'
  expect(serializeItem(item).requiredAttributes).toEqual([])
  item.mode = 'SPEC'
  expect(() => serializeItem(item)).toThrow('必核')
})
it('匹配档案继承必核顺序和包装，保留本行销售金额', () => {
  const item = blankItem(1)
  item.lineTotal = '49.50'
  match(item, {
    skuId: 3,
    sku: 'CUP',
    name: '保温杯',
    mode: 'SPEC',
    attributes: { 容量: '500 mL', 颜色: '白' },
    requiredAttributes: ['颜色', '容量'],
    salePieces: 2,
    packPieces: 1,
  })
  expect(serializeItem(item)).toMatchObject({
    salePieces: 2,
    requiredAttributes: ['颜色', '容量'],
    lineTotal: '49.50',
  })
})
