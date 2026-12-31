export interface Rate {
  currency: string
  effectiveOn: string
  rateToCny: string
  version: number
  note: string | null
  operator: string
}

const url = '/api/settings/rates'

export async function history(): Promise<Rate[]> {
  const response = await fetch(url, { cache: 'no-store' })
  if (!response.ok) throw new Error('汇率加载失败，请重试')
  return response.json()
}

export async function saveRate(
  input: Omit<Rate, 'operator' | 'version'> & { version?: number },
  csrf: string,
) {
  const response = await fetch(url, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', 'X-CSRF-TOKEN': csrf },
    body: JSON.stringify(input),
  })
  if (!response.ok) throw new Error((await response.json()).message ?? '汇率保存失败')
}

export function currentRates(rows: Rate[], day: string) {
  const result = new Map<string, Rate>()
  for (const row of rows) {
    const previous = result.get(row.currency)
    if (row.effectiveOn <= day && (!previous || row.effectiveOn > previous.effectiveOn))
      result.set(row.currency, row)
  }
  return result
}

export function displayRate(value: string) {
  const [whole, part = ''] = value.split('.')
  return whole + '.' + part.replace(/0+$/, '').padEnd(4, '0')
}

export function validRate(value: string) {
  return /^\d{1,10}(\.\d{1,10})?$/.test(value) && /[1-9]/.test(value)
}

// 以十位小数的整数计算 50 单位外币，最后一步四舍五入到分。
export function preview(value?: string) {
  if (!value || !validRate(value)) return '—'
  const [whole, part = ''] = value.split('.')
  const units = BigInt(whole + part.padEnd(10, '0'))
  const cents = (units * BigInt(50) + BigInt(50000000)) / BigInt(100000000)
  const digits = cents.toString().padStart(3, '0')
  return '¥' + digits.slice(0, -2) + '.' + digits.slice(-2)
}
