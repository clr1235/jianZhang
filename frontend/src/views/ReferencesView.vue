<script setup lang="ts">
import { ref, onMounted, computed } from 'vue'
import { ShoppingCart, House, Van, EditPen } from '@element-plus/icons-vue'
import { useRouter } from 'vue-router'
import SettingsNav from '../components/SettingsNav.vue'
import FreightPanel from '../components/FreightPanel.vue'
import { useSessionStore } from '../stores/session'
import {
  references,
  categories,
  type Kind,
  type Reference,
  type Draft,
  type Directory,
} from '../api/references'

const icons = { PLATFORM: ShoppingCart, WAREHOUSE: House, CARRIER: Van }
const hints = {
  PLATFORM: '用于记录商品从哪里购买',
  WAREHOUSE: '用于登记国内收货和签收',
  CARRIER: '用于选择国际承运商和试算运费',
}
const session = useSessionStore()
const router = useRouter()
const directory = ref<Directory>({ items: [], quotes: [] })
const busy = ref(false)
const error = ref('')
const notice = ref('')
function empty(kind: Kind): Draft<Reference> {
  return { kind, code: '', name: '', city: null, enabled: true, preferred: false }
}
const draft = ref(empty('PLATFORM'))
const saved = computed(() => directory.value.items.find((row) => row.id === draft.value.id))
function select(kind: Kind, item?: Reference) {
  draft.value = item ? { ...item } : empty(kind)
  error.value = ''
  notice.value = ''
}
function cancel() {
  const item = saved.value ?? directory.value.items.find((row) => row.kind === draft.value.kind)
  select(draft.value.kind, item)
}
async function run(task: () => Promise<void>) {
  if (busy.value) return
  busy.value = true
  error.value = ''
  notice.value = ''
  try {
    await task()
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '请求失败，请稍后重试'
    await session.refresh()
    if (!session.user) await router.replace('/login')
    else if (session.user.roleCode !== 'ADMIN') await router.replace('/')
  } finally {
    busy.value = false
  }
}
function load() {
  return run(async () => {
    directory.value = await references.all()
    const first =
      directory.value.items.find((item) => item.kind === 'CARRIER') ?? directory.value.items[0]
    select(first?.kind ?? 'PLATFORM', first)
  })
}
function save() {
  return run(async () => {
    const item = draft.value
    const { id } = await references.save(
      { ...item, preferred: item.enabled && item.preferred },
      session.state!.csrfToken,
    )
    directory.value = await references.all()
    select(
      item.kind,
      directory.value.items.find((row) => row.id === id),
    )
    notice.value = categories[item.kind] + '已保存'
  })
}
onMounted(load)
</script>
<template>
  <div class="settings refs">
    <SettingsNav />
    <div class="row heading">
      <h1>常用资料</h1>
      <small>★ 默认项 · 同类最多一个</small>
    </div>
    <div class="panels">
      <div class="stack">
        <section v-for="(title, kind) in categories" :key="kind">
          <div class="row">
            <h2><component :is="icons[kind]" />{{ title }}</h2>
            <button :disabled="busy" class="on" @click="select(kind)">＋ 新增{{ title }}</button>
          </div>
          <div class="chips">
            <button
              v-for="item in directory.items.filter((row) => row.kind === kind)"
              :key="item.id"
              :disabled="busy"
              :aria-pressed="draft.id === item.id"
              :title="item.code"
              @click="select(kind, item)"
            >
              <em v-if="item.preferred">★</em>{{ item.name }}
              <small v-if="!item.enabled">已停用</small><EditPen />
            </button>
          </div>
          <small>{{ hints[kind] }}</small>
        </section>
      </div>
      <div class="stack">
        <section>
          <h2>{{ draft.id ? '编辑' : '新增' }}{{ categories[draft.kind] }}</h2>
          <form @submit.prevent="save">
            <div class="pair">
              <label
                >{{ categories[draft.kind] }}名称<input
                  v-model.trim="draft.name"
                  required
                  maxlength="100"
              /></label>
              <label
                >资料编码<input
                  v-model.trim="draft.code"
                  required
                  maxlength="32"
                  :readonly="!!draft.id"
                  pattern="[A-Za-z0-9_\-]+"
                  placeholder="字母、数字、短横线或下划线"
              /></label>
            </div>
            <label v-if="draft.kind === 'WAREHOUSE'"
              >所在城市<input v-model.trim="draft.city" maxlength="64" placeholder="选填"
            /></label>
            <div class="toggles">
              <label
                ><input
                  v-model="draft.enabled"
                  type="checkbox"
                  @change="draft.preferred = draft.enabled && draft.preferred"
                />启用</label
              >
              <label
                ><input
                  v-model="draft.preferred"
                  type="checkbox"
                  :disabled="!draft.enabled"
                />设为默认{{ categories[draft.kind] }}</label
              >
            </div>
            <small v-if="!draft.id && draft.kind === 'CARRIER'">保存物流商后可添加线路报价。</small>
            <div class="actions">
              <button type="button" :disabled="busy" @click="cancel">取消</button>
              <button class="primary" :disabled="busy">
                {{ draft.id ? '保存修改' : '保存资料' }}
              </button>
            </div>
          </form>
          <p v-if="error" role="alert">{{ error }} <button @click="load">刷新</button></p>
          <p v-if="notice" role="status">{{ notice }}</p>
        </section>
        <FreightPanel
          v-if="saved?.kind === 'CARRIER'"
          :key="saved.id"
          :carrier="saved"
          :quotes="directory.quotes.filter((q) => q.carrierId === saved?.id)"
          @reload="directory = $event"
        />
      </div>
    </div>
  </div>
</template>
<style scoped>
.stack {
  display: grid;
  gap: 16px;
  min-width: 0;
  grid-template-columns: minmax(0, 1fr);
}
h2,
.chips button {
  display: flex;
  align-items: center;
  gap: 8px;
  overflow-wrap: anywhere;
}
h2 svg {
  width: 21px;
  color: #00796e;
}
.chips button svg {
  width: 15px;
  flex: none;
}
.chips button {
  font-weight: 500;
}
</style>
