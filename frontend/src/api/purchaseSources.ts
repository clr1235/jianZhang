export interface SourceDetails {
  platformId: number
  supplier: string
  domesticSku: string | null
  purchaseUrl: string | null
  recommendedSpec: string | null
  referencePrice: string | null
  salePieces: number
  packPieces: number
}
export interface Alias {
  attribute: string
  salesValue: string
  domesticValue: string
}
export interface Source {
  id: number
  version: number
  platformName: string
  platformEnabled: boolean
  status: 'PENDING' | 'CONFIRMED' | 'DISABLED'
  preferred: boolean
  details: SourceDetails
  aliases: Alias[]
}
export interface SourceDraft {
  id?: number
  version?: number
  details: SourceDetails
  aliases: Alias[]
  preferred: boolean
}
export function sourceDraft(platformId: number, source?: Source): SourceDraft {
  if (source)
    return {
      id: source.id,
      version: source.version,
      details: { ...source.details },
      aliases: source.aliases.map((a) => ({ ...a })),
      preferred: source.preferred,
    }
  return {
    details: {
      platformId,
      supplier: '',
      domesticSku: null,
      purchaseUrl: null,
      recommendedSpec: null,
      referencePrice: null,
      salePieces: 1,
      packPieces: 1,
    },
    aliases: [],
    preferred: false,
  }
}
export function payload(draft: SourceDraft, admin: boolean) {
  const details = { ...draft.details, referencePrice: draft.details.referencePrice || null }
  if (!admin) return details
  return { details, aliases: draft.aliases, preferred: draft.preferred, version: draft.version }
}
async function request<T>(url: string, csrf?: string, body?: unknown): Promise<T> {
  const response = await fetch(
    url,
    csrf
      ? {
          method: 'POST',
          headers: { 'Content-Type': 'application/json', 'X-CSRF-TOKEN': csrf },
          body: JSON.stringify(body),
        }
      : { cache: 'no-store' },
  )
  const result = await response.json()
  if (!response.ok) throw new Error(result.message || '采购来源请求失败，请刷新重试')
  return result
}
export function purchaseSources(sku: number) {
  const url = '/api/skus/' + sku + '/sources'
  const adminUrl = '/api/settings/skus/' + sku + '/sources'
  return {
    list: () => request<Source[]>(url),
    save(draft: SourceDraft, admin: boolean, csrf: string) {
      const path = admin ? adminUrl + (draft.id ? '/' + draft.id : '') : url + '/suggestions'
      return request<{ id: number }>(path, csrf, payload(draft, admin))
    },
    disable: (row: Source, csrf: string) =>
      request<{ id: number }>(
        adminUrl + '/' + row.id + '/disable?version=' + row.version,
        csrf,
        {},
      ),
  }
}
