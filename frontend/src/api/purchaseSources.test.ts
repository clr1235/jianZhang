import { it, expect } from 'vitest'
import { payload, sourceDraft, type Source } from './purchaseSources'
it('成员只提交建议资料，不传审核、默认及别名', () => {
  const draft = sourceDraft(1)
  draft.preferred = true
  draft.aliases.push({ attribute: '颜色', salesValue: '米白', domesticValue: '象牙白' })
  draft.details.referencePrice = ''
  expect(payload(draft, false)).toEqual({ ...draft.details, referencePrice: null })
  expect(payload(draft, true)).toMatchObject({ preferred: true, aliases: draft.aliases })
})
it('新增来源不继承其他供应商别名，编辑草稿不改变原记录', () => {
  const original: Source = {
    ...sourceDraft(1),
    id: 1,
    version: 2,
    platformName: '平台',
    platformEnabled: true,
    status: 'CONFIRMED',
  }
  original.aliases.push({ attribute: '颜色', salesValue: '米白', domesticValue: '象牙白' })
  const draft = sourceDraft(1, original)
  draft.aliases.splice(0, 1)
  expect(original.aliases).toHaveLength(1)
  expect(sourceDraft(1).aliases).toEqual([])
})
