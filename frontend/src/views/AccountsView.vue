<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { Wallet } from '@element-plus/icons-vue'
import SettingsNav from '../components/SettingsNav.vue'
import { useCatalogStore } from '../stores/catalog'
import { useSessionStore } from '../stores/session'
import {
  accounts,
  editAccount,
  kinds,
  purposes,
  type Purpose,
  type Directory,
  type Account,
  type Draft,
} from '../api/accounts'

const router = useRouter()
const session = useSessionStore()
const catalog = useCatalogStore()
const directory = ref<Directory>({ accounts: [], assignments: [] })
const query = ref('')
const notice = ref('')
const error = ref('')
const busy = ref(false)
const ready = ref(false)
const draft = ref(blank())
const currencies = computed(() => [
  ...new Set([
    'CNY',
    'USD',
    'EUR',
    'GBP',
    'JPY',
    'CAD',
    'AUD',
    ...catalog.data.sites.map((s) => s.currency),
  ]),
])
const visible = computed(() =>
  directory.value.accounts.filter(
    (a) =>
      a.alias.toLowerCase().includes(query.value.toLowerCase()) ||
      a.lastFour?.includes(query.value),
  ),
)
const stores = computed(() =>
  catalog.data.stores.filter((s) => s.enabled || draft.value.uses.some((u) => u.storeId === s.id)),
)

function blank(): Draft {
  return {
    alias: '',
    kind: 'BANK',
    currency: 'CNY',
    lastFour: null,
    openingBalance: '0',
    enabled: true,
    uses: [],
  }
}
function select(account?: Account) {
  draft.value = account ? editAccount(account, directory.value) : blank()
  notice.value = ''
  error.value = ''
}
function summary(id: number) {
  const rows = directory.value.assignments.filter((row) => row.accountId === id)
  return [...new Set(rows.map((r) => r.purpose))]
    .map((p) => (rows.some((r) => r.purpose === p && r.preferred) ? '★ ' : '') + purposes[p])
    .join(' · ')
}
function mode(storeId: number, purpose: Purpose) {
  const use = draft.value.uses.find((u) => u.storeId === storeId && u.purpose === purpose)
  return use?.preferred && draft.value.enabled ? 'default' : use ? 'allowed' : 'none'
}
function changeMode(storeId: number, purpose: Purpose, event: globalThis.Event) {
  const value = (event.target as globalThis.HTMLSelectElement).value
  draft.value.uses = draft.value.uses.filter((u) => u.storeId !== storeId || u.purpose !== purpose)
  if (value !== 'none') draft.value.uses.push({ storeId, purpose, preferred: value === 'default' })
}
function currentDefault(storeId: number, purpose: Purpose) {
  const match = directory.value.assignments.find(
    (u) =>
      u.storeId === storeId &&
      u.purpose === purpose &&
      u.preferred &&
      u.accountId !== draft.value.id &&
      directory.value.accounts.some(
        (a) => a.id === u.accountId && a.currency === draft.value.currency,
      ),
  )
  return directory.value.accounts.find((a) => a.id === match?.accountId)?.alias
}
async function refresh(save = false) {
  if (busy.value) return
  busy.value = true
  error.value = ''
  notice.value = ''
  let savedId: number | undefined
  try {
    if (save) savedId = (await accounts.save(draft.value, session.state!.csrfToken)).id
    directory.value = await accounts.all()
    ready.value = true
    select(
      savedId
        ? directory.value.accounts.find((a) => a.id === savedId)
        : directory.value.accounts[0],
    )
    if (savedId) {
      query.value = ''
      notice.value = '账户已保存'
    }
  } catch (cause) {
    if (savedId) ready.value = false
    error.value = savedId
      ? '保存成功，请重新加载账户'
      : cause instanceof Error
        ? cause.message
        : '账户请求失败'
    await session.refresh()
    if (!session.user) await router.replace('/login')
    else if (session.user.roleCode !== 'ADMIN') await router.replace('/')
  } finally {
    busy.value = false
  }
}
onMounted(() => refresh())
</script>
<template>
  <div class="settings accounts">
    <SettingsNav />
    <div class="row heading">
      <h1>收付款账户</h1>
      <button class="primary" :disabled="busy || !ready" @click="select()">＋ 新增账户</button>
    </div>
    <p v-if="!ready && error" role="alert">
      {{ error }} <button @click="refresh()">重新加载</button>
    </p>
    <div v-if="ready" class="panels">
      <section>
        <div class="row">
          <h2>账户列表</h2>
          <small>{{ visible.length }} 个</small>
        </div>
        <input
          v-model.trim="query"
          aria-label="搜索账户"
          placeholder="搜索账户名称或尾号"
          type="search"
        />
        <button
          v-for="a in visible"
          :key="a.id"
          class="store-card"
          :disabled="busy"
          :aria-pressed="a.id === draft.id"
          @click="select(a)"
        >
          <span class="row"
            ><strong><Wallet />{{ a.alias }}</strong
            ><span>{{ a.enabled ? a.currency : '已停用 · ' + a.currency }}</span></span
          >
          <small
            >{{ kinds[a.kind] }}{{ a.lastFour ? ' · 尾号 ' + a.lastFour : '' }} ｜
            {{ summary(a.id) }}</small
          >
        </button>
        <p v-if="!visible.length" class="hint">
          {{ query ? '没有匹配的账户' : '还没有账户，请填写账户资料。' }}
        </p>
        <small>★ 表示至少一家店铺在该用途下默认使用此账户。</small>
        <p class="hint">只填别名和可选尾号，请勿填写完整账号或密码。</p>
      </section>
      <section>
        <fieldset :disabled="busy">
          <form @submit.prevent="refresh(true)">
            <div class="row">
              <h2>{{ draft.id ? '编辑账户' : '新增账户' }}</h2>
              <div class="toggles">
                <label><input v-model="draft.enabled" type="checkbox" />启用</label>
              </div>
            </div>
            <label
              >账户名称<input
                v-model.trim="draft.alias"
                required
                maxlength="64"
                pattern="(?!.*[0-9]{5}).+"
                placeholder="例如 招商银行采购卡"
                title="请用账户别名，不要填写连续五位或更多数字"
            /></label>
            <div class="pair">
              <label
                >账户类型<select v-model="draft.kind">
                  <option v-for="(name, k) in kinds" :key="k" :value="k">{{ name }}</option>
                </select></label
              >
              <label
                >账户币种<input
                  v-model.trim="draft.currency"
                  list="currencies"
                  required
                  pattern="[A-Z]{3}"
                  maxlength="3"
                  :readonly="!!draft.id"
                  title="三位大写币种代码，保存后固定"
                  @change="draft.currency = draft.currency.toUpperCase()"
              /></label>
              <datalist id="currencies">
                <option v-for="c in currencies" :key="c" :value="c" />
              </datalist>
              <label
                >账户尾号（选填）<input
                  v-model.trim="draft.lastFour"
                  maxlength="4"
                  pattern="[0-9]{4}"
                  inputmode="numeric"
                  placeholder="四位数字"
              /></label>
              <label
                >期初余额（原币）<input
                  v-model.trim="draft.openingBalance"
                  required
                  inputmode="decimal"
                  pattern="-?[0-9]{1,15}(\.[0-9]{1,4})?"
                  title="最多 15 位整数和 4 位小数"
              /></label>
            </div>
            <h2>可用店铺与用途</h2>
            <small v-if="!draft.enabled">停用后将取消所有默认设置，保留可用范围。</small>
            <small v-else>按店铺、币种和用途设置默认账户。更换前请先取消原默认。</small>
            <p v-if="catalog.error" role="alert">{{ catalog.error }}</p>
            <p v-else-if="!stores.length" class="hint">
              请先<RouterLink to="/settings/stores">添加或启用店铺</RouterLink>。
            </p>
            <div v-for="shop in stores" :key="shop.id" class="scope">
              <strong>{{ shop.name }}{{ shop.enabled ? '' : '（已停用）' }}</strong>
              <div class="grid">
                <label v-for="(name, p) in purposes" :key="p"
                  >{{ name }}
                  <select
                    :aria-label="shop.name + ' ' + name"
                    :value="mode(shop.id, p)"
                    :class="{ checked: mode(shop.id, p) === 'default' }"
                    @change="changeMode(shop.id, p, $event)"
                  >
                    <option value="none">不用</option>
                    <option value="allowed">可用</option>
                    <option
                      value="default"
                      :disabled="!draft.enabled || !!currentDefault(shop.id, p)"
                    >
                      ★ 默认
                    </option>
                  </select>
                  <small v-if="currentDefault(shop.id, p)"
                    >默认 · {{ currentDefault(shop.id, p) }}</small
                  >
                </label>
              </div>
            </div>
            <p v-if="error" role="alert">{{ error }}</p>
            <p v-if="notice" role="status">{{ notice }}</p>
            <div class="actions">
              <small v-if="!draft.uses.length">至少选择一个用途</small>
              <button
                type="button"
                @click="
                  select(directory.accounts.find((a) => a.id === draft.id) ?? directory.accounts[0])
                "
              >
                取消
              </button>
              <button class="primary" :disabled="!draft.uses.length || !!catalog.error">
                {{ draft.id ? '保存修改' : '保存账户' }}
              </button>
            </div>
          </form>
        </fieldset>
      </section>
    </div>
  </div>
</template>
<style scoped>
.store-card strong {
  display: flex;
  gap: 10px;
  align-items: center;
  min-width: 0;
}
.store-card svg {
  width: 22px;
  flex: none;
  color: #008578;
}
.grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 8px;
}
.scope {
  display: grid;
  gap: 10px;
  overflow-wrap: anywhere;
  border-top: 1px solid #e3ebf1;
  padding-top: 12px;
}
.grid label {
  font-size: 13px;
}
.grid select {
  padding-inline: 5px;
}
@media (max-width: 1250px) {
  .grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
