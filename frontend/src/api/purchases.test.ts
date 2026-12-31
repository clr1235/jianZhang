import { expect, it } from 'vitest'
import { cost } from './purchases'
it('含运成本按四位小数求和，区分未知与免运费', () => {
  expect(cost('0.1001', '0.2002')).toBe('0.3003')
  expect(cost('10', '0')).toBe('10.0000')
  expect(cost('10', null)).toBe('')
  expect(cost('10', '0.00001')).toBe('')
})
