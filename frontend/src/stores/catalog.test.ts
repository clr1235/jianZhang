import { createPinia, setActivePinia } from 'pinia'
import { it, expect } from 'vitest'
import { selectableStores, type Catalog } from './catalog'
import { useScopeStore } from './scope'

const site = {
  id: 1,
  code: 'US',
  name: '美国站',
  currency: 'USD',
  timeZone: 'America/Los_Angeles',
  enabled: true,
  version: 1,
}
const catalog: Catalog = {
  stores: [
    {
      id: 10,
      code: 'S1',
      name: '一店',
      enabled: true,
      version: 1,
      fulfillment: 'FBM',
      siteIds: [1, 2],
      defaultSiteId: 1,
    },
  ],
  sites: [site, { ...site, id: 2, enabled: false }, { ...site, id: 3 }],
  defaultStoreId: 10,
}

it('筛选仅展示已开通且启用的站点，不改变维护资料', () => {
  const options = selectableStores(catalog)
  expect(options[0]?.sites).toEqual([site])
  expect(catalog.sites).toHaveLength(3)
  expect(selectableStores({ ...catalog, sites: [] })).toEqual([])
})

it('选择店铺带出默认站点，停用后移除该店铺和站点选择', () => {
  setActivePinia(createPinia())
  const scope = useScopeStore()
  scope.replaceStores(selectableStores(catalog))
  scope.chooseStore(10)
  expect(scope.siteId).toBe(1)
  scope.replaceStores(
    selectableStores({ ...catalog, stores: catalog.stores.map((s) => ({ ...s, enabled: false })) }),
  )
  expect(scope.stores).toEqual([])
  expect(scope.storeId).toBeNull()
  expect(scope.siteId).toBeNull()
})
