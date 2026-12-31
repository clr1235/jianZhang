export const kinds = {
  BANK: '银行卡',
  CROSS_BORDER: '跨境收款',
  WALLET: '电子钱包',
  OTHER: '其他账户',
}
export const purposes = {
  PAYOUT: '回款',
  PURCHASE: '采购付款',
  FREIGHT: '物流付款',
  OTHER: '其他收支',
}
export type Purpose = keyof typeof purposes
export interface Account {
  id: number
  alias: string
  kind: keyof typeof kinds
  currency: string
  lastFour: string | null
  openingBalance: string
  enabled: boolean
  version: number
}
export interface Use {
  storeId: number
  purpose: Purpose
  preferred: boolean
}
export interface Directory {
  accounts: Account[]
  assignments: (Use & { accountId: number })[]
}
export type Draft = Omit<Account, 'id' | 'version'> &
  Partial<Pick<Account, 'id' | 'version'>> & { uses: Use[] }
export interface AccountOption {
  id: number
  label: string
  preferred: boolean
}

const base = '/api/settings/accounts'
async function read<T>(url: string): Promise<T> {
  const response = await fetch(url, { cache: 'no-store' })
  if (!response.ok) throw new Error('账户加载失败，请刷新重试')
  return response.json()
}
export const accounts = {
  all: () => read<Directory>(base),
  options: (storeId: number, currency: string, purpose: Purpose) =>
    read<AccountOption[]>(
      '/api/accounts/options?' +
        new URLSearchParams({ storeId: String(storeId), currency, purpose }),
    ),
  async save({ id, ...draft }: Draft, csrf: string): Promise<{ id: number }> {
    const response = await fetch(base + (id ? '/' + id : ''), {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'X-CSRF-TOKEN': csrf },
      body: JSON.stringify({
        ...draft,
        lastFour: draft.lastFour || null,
        uses: draft.uses.map((use) => ({ ...use, preferred: draft.enabled && use.preferred })),
      }),
    })
    const result = await response.json()
    if (!response.ok) throw new Error(result.message || '保存失败，请刷新重试')
    return result
  },
}

export function editAccount(account: Account, directory: Directory): Draft {
  const uses = directory.assignments
    .filter((row) => row.accountId === account.id)
    .map(({ storeId, purpose, preferred }) => ({ storeId, purpose, preferred }))
  return { ...account, uses }
}
