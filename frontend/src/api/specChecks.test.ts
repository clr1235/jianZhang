import { expect, it } from 'vitest'
import { measureUnit } from './specChecks'
it('只向本行的计量属性提供对应单位', () => {
  expect(['颜色', '容量', '材质'].filter(measureUnit)).toEqual(['容量'])
  expect(measureUnit('尺寸')).toBe('cm')
  expect(measureUnit('容量')).toBe('mL')
  expect(measureUnit('包装规格')).toBe('')
})
