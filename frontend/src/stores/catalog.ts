import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { useScopeStore } from './scope'

interface Entry {
  id: number
  name: string
  code: string
  enabled: boolean
  version: number
}
export interface Marketplace extends Entry {
  currency: string
  timeZone: string
}
export interface Store extends Entry {
  fulfillment: 'FBM'
  siteIds: number[]
  defaultSiteId: number | null
}
export interface Catalog {
  stores: Store[]
  sites: Marketplace[]
  defaultStoreId: number | null
}

export function selectableStores(data: Catalog) {
  return data.stores
    .filter((store) => store.enabled)
    .map((store) => ({
      id: store.id,
      name: store.name,
      defaultSiteId: store.defaultSiteId,
      sites: data.sites.filter((site) => site.enabled && store.siteIds.includes(site.id)),
    }))
    .filter((store) => store.sites.length > 0)
}

export const useCatalogStore = defineStore('catalog', () => {
  const scope = useScopeStore()
  const data = ref<Catalog>({ stores: [], sites: [], defaultStoreId: null })
  const available = computed(() => data.value.sites.filter((site) => site.enabled))
  const error = ref('')
  const loading = ref(false)
  let generation = 0
  let initialized = false

  function clear() {
    generation++
    initialized = false
    data.value = { stores: [], sites: [], defaultStoreId: null }
    error.value = ''
    loading.value = false
    scope.replaceStores([])
  }

  async function load() {
    const request = ++generation
    loading.value = true
    error.value = ''
    try {
      const response = await fetch('/api/catalog', { cache: 'no-store' })
      if (!response.ok) throw new Error()
      const next: Catalog = await response.json()
      if (request !== generation) return
      const applyDefault = !initialized || data.value.defaultStoreId !== next.defaultStoreId
      const previous = data.value.stores.find((store) => store.id === scope.storeId)
      const selected = next.stores.find((store) => store.id === scope.storeId)
      const defaultChanged = selected && selected.defaultSiteId !== previous?.defaultSiteId
      data.value = next
      scope.replaceStores(selectableStores(next))
      if (applyDefault && next.defaultStoreId !== null) scope.chooseStore(next.defaultStoreId)
      else if (defaultChanged && scope.siteId === previous?.defaultSiteId)
        scope.chooseStore(selected.id)
      initialized = true
    } catch {
      if (request === generation) {
        scope.replaceStores([])
        error.value = '店铺资料加载失败，请刷新重试。'
      }
    } finally {
      if (request === generation) loading.value = false
    }
  }
  return { data, available, error, loading, load, clear }
})
