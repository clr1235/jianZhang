import type { Store, Marketplace } from '../stores/catalog'

export type StoreDraft = Omit<Store, 'id' | 'version'> & { defaultStore: boolean; version?: number }
export type SiteDraft = Omit<Marketplace, 'id' | 'version'> & { version?: number }

export async function saveEntry(
  kind: 'stores' | 'sites',
  id: number | null,
  draft: StoreDraft | SiteDraft,
  csrf: string,
) {
  const response = await fetch('/api/settings/' + kind + (id === null ? '' : '/' + id), {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', 'X-CSRF-TOKEN': csrf },
    body: JSON.stringify(draft),
  })
  const result = await response.json()
  if (!response.ok) throw new Error(result.message || '保存失败，请刷新重试')
  return result.id as number
}
