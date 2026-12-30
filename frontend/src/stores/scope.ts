import { computed, ref } from 'vue'
import { defineStore } from 'pinia'

export interface Site {
  id: number
  name: string
}

export interface StoreOption {
  id: number
  name: string
  sites: Site[]
  defaultSiteId?: number | null
}

export const useScopeStore = defineStore('scope', () => {
  const stores = ref<StoreOption[]>([])
  const storeId = ref<number | null>(null)
  const siteId = ref<number | null>(null)

  // 同一站点可能由多家店铺开通，全部店铺下只显示一次。
  const sites = computed(() => {
    const available = stores.value.filter(
      (store) => storeId.value === null || store.id === storeId.value,
    )
    const unique = new Map<number, Site>()
    for (const store of available) {
      for (const site of store.sites) unique.set(site.id, site)
    }
    return [...unique.values()]
  })

  function selectStore(id: number | null) {
    storeId.value = stores.value.some((store) => store.id === id) ? id : null
    if (!sites.value.some((site) => site.id === siteId.value)) siteId.value = null
  }

  function chooseStore(id: number | null) {
    selectStore(id)
    const preferred = stores.value.find((store) => store.id === id)?.defaultSiteId
    siteId.value = sites.value.find((site) => site.id === preferred)?.id ?? null
  }

  function replaceStores(options: StoreOption[]) {
    stores.value = options
    selectStore(storeId.value)
  }

  return { stores, storeId, sites, siteId, selectStore, chooseStore, replaceStores }
})
