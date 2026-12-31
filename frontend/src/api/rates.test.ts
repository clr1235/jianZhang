import { it, expect } from 'vitest'
import { preview, currentRates, validRate, displayRate } from './rates'

it('查询日之前没有记录时待补，生效当日切换，未来记录不提前使用', () => {
  const early = {
    currency: 'EUR',
    effectiveOn: '2026-01-01',
    rateToCny: '7.3',
    operator: '管理员',
    version: 1,
    note: null,
  }
  const late = { ...early, effectiveOn: '2026-03-01', rateToCny: '8' }
  expect(currentRates([early], '2025-12-31').has('EUR')).toBe(false)
  expect(currentRates([late, early], '2026-02-28').get('EUR')).toEqual(early)
  expect(currentRates([late, early], '2026-03-01').get('EUR')).toEqual(late)
})

it('试算保留十位精度并按分四舍五入', () => {
  expect(preview('7.1500')).toBe('¥357.50')
  expect(preview('7.0001')).toBe('¥350.01')
  expect(preview('9999999999.9999999999')).toBe('¥500000000000.00')
  expect(displayRate('0.0000000001')).toBe('0.0000000001')
  for (const value of ['0', '-1', '1e5', '1.00000000001']) expect(validRate(value)).toBe(false)
})
