import { it, expect } from 'vitest'
import { editAccount, type Account, type Directory } from './accounts'
it('编辑共享账户只带入自身用途，取消修改不会污染原默认设置', () => {
  const account: Account = {
    id: 1,
    alias: '测试',
    kind: 'BANK',
    currency: 'CNY',
    lastFour: '0123',
    openingBalance: '1.2300',
    enabled: true,
    version: 2,
  }
  const directory: Directory = {
    accounts: [account],
    assignments: [
      { accountId: 1, storeId: 2, purpose: 'PAYOUT', preferred: true },
      { accountId: 2, storeId: 1, purpose: 'PURCHASE', preferred: false },
    ],
  }
  const draft = editAccount(account, directory)
  expect(draft.uses).toEqual([{ storeId: 2, purpose: 'PAYOUT', preferred: true }])
  draft.uses.splice(0, 1)
  expect(editAccount(account, directory).uses).toHaveLength(1)
})
