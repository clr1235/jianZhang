import { it, expect } from 'vitest'
import { orderStatus } from './orderRecords'
it('空值与零平台费严格区分，缺少两项时同时展示', () => {
  expect(orderStatus({ platformFee: null, rateToCny: null })).toEqual(['待补汇率', '待补平台费'])
  expect(orderStatus({ platformFee: '0.0000', rateToCny: '1' })).toEqual(['待采购'])
})
