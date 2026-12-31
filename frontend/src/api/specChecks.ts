import { request } from './purchases'

export const results = { PASS: '通过', REVIEW: '待核实', MISMATCH: '不一致' }
interface Source {
  id: number
  supplier: string
  domesticSku: string | null
  version: number
  salePieces: number
  packPieces: number
}
interface Verification {
  itemId: number
  packPieces: number
  verified: boolean
  sourceId: number | null
  sourceVersion?: number
}
interface Input {
  purchaseVersion: number
  orderVersion: number
  items: Verification[]
  tolerances: Record<string, string>
}
export interface Field {
  attribute: string
  expected: string
  actual: string
  result: keyof typeof results
  message: string
}
export interface History {
  id: number
  actor: string
  checkedAt: string
  purchaseVersion: number
  orderVersion: number
  snapshot: {
    product: string
    shares: number
    salePieces: number
    result: keyof typeof results
    requirements: Record<string, string>
    quantity: Field
    items: {
      itemId: number
      product: string
      actualSpec: string | null
      packs: number
      packPieces: number
      source: Source | null
      verified: boolean
      fields: Field[]
    }[]
  }
}
export interface Context {
  sources: Source[]
  history: History[]
}
export function measureUnit(key: string) {
  if (['尺寸', '长', '宽', '高', '长度', '宽度', '高度', '直径', '厚度'].includes(key)) return 'cm'
  return ['容量', '容积'].includes(key) ? 'mL' : ''
}
export function lineChecks(purchase: number, line: number) {
  const path = '/' + purchase + '/spec-checks/' + line
  return {
    context: () => request<Context>(path),
    run: (data: Input, csrf: string) => request<History>(path, 'POST', data, csrf),
  }
}
