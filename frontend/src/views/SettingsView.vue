<script setup lang="ts">
import { Shop, Location } from '@element-plus/icons-vue'
import { ref, computed } from 'vue'
import { useRouter } from 'vue-router'
import { saveEntry, type StoreDraft, type SiteDraft } from '../api/settings'
import { useCatalogStore } from '../stores/catalog'
import { useSessionStore } from '../stores/session'
import StoreEditor from '../components/StoreEditor.vue'
import SiteEditor from '../components/SiteEditor.vue'
import './settings.css'

const props = defineProps<{ kind: 'stores' | 'sites' }>()
const catalog = useCatalogStore()
const session = useSessionStore()
const router = useRouter()
const isStore = computed(() => props.kind === 'stores')
const title = computed(() => (isStore.value ? '店铺' : '站点'))
const entries = computed(() => catalog.data[props.kind])
const search = ref('')
function matches(entry: { name: string; code: string }) {
  return (entry.name + ' ' + entry.code).toLowerCase().includes(search.value.trim().toLowerCase())
}
const stores = computed(() => catalog.data.stores.filter(matches))
const sites = computed(() => catalog.data.sites.filter(matches))
const count = computed(() => (isStore.value ? stores.value.length : sites.value.length))
const selected = ref<number | null>(entries.value[0]?.id ?? null)
const revision = ref(0)
const busy = ref(false)
const error = ref('')
const notice = ref('')

function select(id: number | null) {
  selected.value = id
  revision.value++
  error.value = ''
  notice.value = ''
}
function siteName(id: number | null) {
  return catalog.data.sites.find((site) => site.id === id)?.name ?? '未设置'
}
function linkedCount(id: number) {
  return catalog.data.stores.filter((store) => store.siteIds.includes(id)).length
}

async function save(draft: StoreDraft | SiteDraft) {
  if (busy.value || !session.state) return
  busy.value = true
  error.value = ''
  notice.value = ''
  try {
    const id = await saveEntry(props.kind, selected.value, draft, session.state.csrfToken)
    await catalog.load()
    search.value = ''
    select(id)
    notice.value = title.value + '已保存'
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '保存失败，请稍后重试'
    await session.refresh()
    if (!session.user) await router.replace('/login')
    else if (session.user.roleCode !== 'ADMIN') await router.replace('/')
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <div class="settings">
    <nav aria-label="系统设置">
      <RouterLink to="/settings/stores"><Shop />店铺管理</RouterLink>
      <RouterLink to="/settings/sites"><Location />站点管理</RouterLink>
    </nav>
    <div class="row heading">
      <h1>{{ title }}管理</h1>
      <button class="primary" :disabled="busy" @click="select(null)">＋ 新增{{ title }}</button>
    </div>
    <div class="panels">
      <section>
        <div class="row">
          <h2>{{ isStore ? '我的店铺' : '站点列表' }}</h2>
          <small>{{ count }} {{ isStore ? '家' : '个' }}</small>
        </div>
        <input
          v-model="search"
          type="search"
          :aria-label="'搜索' + title"
          :placeholder="'搜索' + title + '名称或编码'"
        />
        <p v-if="!count" class="hint">
          {{ search ? '没有匹配结果' : '尚未添加' + title }}
        </p>
        <template v-if="isStore">
          <button
            v-for="item in stores"
            :key="item.id"
            :disabled="busy"
            class="store-card"
            :aria-pressed="item.id === selected"
            @click="select(item.id)"
          >
            <span class="row"
              ><strong
                >{{ item.name }}
                <em v-if="catalog.data.defaultStoreId === item.id">★ 默认</em></strong
              ><small :class="{ on: item.enabled }">{{
                item.enabled ? '启用' : '停用'
              }}</small></span
            >
            <span class="chips"
              ><span v-for="id in item.siteIds" :key="id">{{ siteName(id) }}</span></span
            >
            <small
              >{{ item.code }} · 默认站点 {{ siteName(item.defaultSiteId) }} ·
              {{ item.fulfillment }}</small
            >
          </button>
        </template>
        <template v-else-if="count">
          <div class="site-row table-head">
            <span>站点名称</span><span>代码</span><span>币种</span><span>关联店铺</span>
          </div>
          <button
            v-for="site in sites"
            :key="site.id"
            :disabled="busy"
            class="site-row"
            :aria-pressed="site.id === selected"
            @click="select(site.id)"
          >
            <strong>{{ site.name }}<small v-if="!site.enabled">（停用）</small></strong
            ><span>{{ site.code }}</span
            ><span>{{ site.currency }}</span
            ><span>{{ linkedCount(site.id) }} 家</span>
          </button>
        </template>
      </section>
      <section>
        <h2>{{ selected === null ? '新增' : '编辑' }}{{ title }}</h2>
        <fieldset :key="revision" :disabled="busy">
          <StoreEditor
            v-if="isStore"
            :item="catalog.data.stores.find((row) => row.id === selected)"
            @save="save"
            @cancel="select(selected ?? entries[0]?.id ?? null)"
          />
          <SiteEditor
            v-else
            :item="catalog.data.sites.find((row) => row.id === selected)"
            @save="save"
            @cancel="select(selected ?? entries[0]?.id ?? null)"
          />
        </fieldset>
        <p v-if="error" role="alert">{{ error }}</p>
        <p v-if="notice" role="status">
          {{ notice }}
          <RouterLink v-if="!isStore && !catalog.data.stores.length" to="/settings/stores"
            >去添加店铺 →</RouterLink
          >
        </p>
      </section>
    </div>
  </div>
</template>
