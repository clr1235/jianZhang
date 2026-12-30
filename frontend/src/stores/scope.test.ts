import { beforeEach, expect, it } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { useScopeStore } from './scope'

const us = { id: 10, name: '美国' }
const jp = { id: 11, name: '日本' }
const shops = [
  { id: 1, name: '甲', sites: [us, jp] },
  { id: 2, name: '乙', sites: [jp] },
]

beforeEach(() => {
  setActivePinia(createPinia())
})

it('跨店铺去重站点，切换店铺时保留有效站点', () => {
  const scope = useScopeStore()
  scope.replaceStores(shops)
  expect(scope.sites).toEqual([us, jp])
  scope.siteId = jp.id
  scope.selectStore(2)
  expect(scope.sites).toEqual([jp])
  expect(scope.siteId).toBe(jp.id)
})

it('清除无效站点和已撤销的店铺选择', () => {
  const scope = useScopeStore()
  scope.replaceStores(shops)
  scope.siteId = us.id
  scope.selectStore(2)
  expect(scope.siteId).toBeNull()
  scope.replaceStores([])
  expect(scope.storeId).toBeNull()
  expect(scope.sites).toEqual([])
})
