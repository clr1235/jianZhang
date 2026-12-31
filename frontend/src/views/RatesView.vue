<script setup lang="ts">
import { computed, ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import SettingsNav from '../components/SettingsNav.vue'
import { useCatalogStore } from '../stores/catalog'
import { useSessionStore } from '../stores/session'
import {
  history,
  saveRate,
  displayRate,
  currentRates,
  validRate,
  preview,
  type Rate,
} from '../api/rates'

const router = useRouter()
const session = useSessionStore()
const catalog = useCatalogStore()
const today = new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Shanghai' }).format(new Date())
const day = ref(today)
const rows = ref<Rate[]>([])
const selected = ref('')
const currency = ref('')
const effective = ref(today)
const amount = ref('')
const note = ref('')
const version = ref<number>()
const busy = ref(false)
const error = ref('')
const notice = ref('')
const codes = Intl.supportedValuesOf('currency')
const names = new Intl.DisplayNames('zh-CN', { type: 'currency' })
const currencies = computed(() => [
  ...new Set([
    ...catalog.data.sites.map((site) => site.currency),
    ...rows.value.map((row) => row.currency),
    'CNY',
  ]),
])
const current = computed(() => currentRates(rows.value, day.value))
const code = computed(() => currency.value.trim().toUpperCase())
const records = computed(() => rows.value.filter((row) => row.currency === code.value))
const sites = (key: string) =>
  catalog.data.sites
    .filter((site) => site.currency === key)
    .map((site) => site.name)
    .join('、') || '—'
function value(key: string) {
  return key === 'CNY' ? '1' : current.value.get(key)?.rateToCny
}
function reset(key: string, row?: Rate) {
  selected.value = key
  currency.value = key
  effective.value = row?.effectiveOn ?? day.value
  amount.value = row ? displayRate(row.rateToCny) : ''
  note.value = row?.note ?? ''
  version.value = row?.version
  error.value = ''
  notice.value = ''
}
async function failure(cause: unknown) {
  error.value = cause instanceof Error ? cause.message : '操作失败，请检查网络'
  await session.refresh()
  if (!session.user) await router.replace('/login')
  else if (session.user.roleCode !== 'ADMIN') await router.replace('/')
}
async function load() {
  busy.value = true
  try {
    rows.value = await history()
    reset(currencies.value.find((c) => c !== 'CNY') ?? '')
  } catch (cause) {
    await failure(cause)
  } finally {
    busy.value = false
  }
}
async function save() {
  if (busy.value || !session.state) return
  error.value = ''
  notice.value = ''
  if (!validRate(amount.value)) {
    error.value = '请输入大于零的汇率，整数和小数各最多 10 位'
    return
  }
  if (code.value === 'CNY') {
    error.value = '人民币汇率固定为 1'
    return
  }
  if (!version.value && records.value.some((row) => row.effectiveOn === effective.value)) {
    error.value = '该日已有汇率，请从历史记录中选择更正。'
    return
  }
  busy.value = true
  try {
    const key = code.value
    await saveRate(
      {
        currency: key,
        rateToCny: amount.value,
        effectiveOn: effective.value,
        note: note.value,
        version: version.value,
      },
      session.state.csrfToken,
    )
    reset(key)
    notice.value = '汇率已保存'
    rows.value = await history()
  } catch (cause) {
    await failure(cause)
  } finally {
    busy.value = false
  }
}
onMounted(load)
</script>
<template>
  <div class="settings rates">
    <SettingsNav />
    <div class="row heading">
      <h1>汇率管理 <small>手动维护</small></h1>
      <button :disabled="busy" @click="reset('')">＋ 添加币种</button>
    </div>
    <p v-if="error" role="alert">
      {{ error }} <button :disabled="busy" @click="load">重新加载</button>
    </p>
    <p v-if="notice" role="status">{{ notice }}</p>
    <div class="grid">
      <section>
        <div class="row">
          <h2>{{ day === today ? '当前汇率' : '按日查询' }}</h2>
          <label
            >业务日期 <input v-model="day" type="date" required @change="day = day || today"
          /></label>
        </div>
        <small>1 单位外币折合人民币金额 · 基准 CNY</small>
        <div class="rate-line titles">
          <span>币种</span><span>汇率</span><span>生效日期</span><span>适用站点</span>
        </div>
        <button
          v-for="key in currencies"
          :key="key"
          :disabled="busy"
          class="rate-line"
          :aria-pressed="selected === key"
          @click="reset(key)"
        >
          <strong
            >{{ key }} <small>{{ names.of(key) }}</small></strong
          >
          <span v-if="value(key)">{{ displayRate(value(key)!) }}</span><span v-else class="missing"
            >待补</span
          >
          <span>{{ key === 'CNY' ? '固定' : (current.get(key)?.effectiveOn ?? '—') }}</span><span>{{
            sites(key)
          }}</span>
        </button>
        <div v-if="code && code !== 'CNY'" class="trial">
          <strong>录单试算 · 50 {{ code }}</strong>
          <div class="row">
            <span>查询日 {{ preview(value(code)) }}</span
            ><span>新汇率 {{ preview(amount) }}</span>
          </div>
        </div>
      </section>
      <div class="right">
        <section>
          <div class="row">
            <h2>{{ version ? '更正汇率' : selected ? '更新汇率' : '添加币种' }}</h2>
            <strong class="on">{{ selected }}</strong>
          </div>
          <p v-if="selected === 'CNY'" class="hint">人民币固定为 1，无需维护。</p>
          <form v-else @submit.prevent="save">
            <fieldset :disabled="busy">
              <label v-if="!selected"
                >币种代码<input
                  v-model.trim="currency"
                  required
                  maxlength="3"
                  pattern="[A-Za-z]{3}"
                  list="currency-list"
                  placeholder="例如 USD"
              /></label>
              <datalist id="currency-list">
                <option v-for="key in codes" :key="key" :value="key" />
              </datalist>
              <div class="pair">
                <label
                  >新汇率<input
                    v-model.trim="amount"
                    inputmode="decimal"
                    required
                    maxlength="21"
                    placeholder="例如 7.1500"
                /></label>
                <label
                  >生效日期<input v-model="effective" required type="date" :readonly="!!version"
                /></label>
              </div>
              <label
                >维护备注<input
                  v-model.trim="note"
                  maxlength="255"
                  placeholder="选填，可记录校准依据"
              /></label>
              <p class="hint">
                已保存订单的汇率保持不变。{{ effective > today ? '该汇率将在所选日期生效。' : '' }}
              </p>
              <div class="actions">
                <button type="button" @click="reset(selected || currencies[0] || '')">取消</button>
                <button class="primary">{{ version ? '保存更正' : '保存新汇率' }}</button>
              </div>
            </fieldset>
          </form>
        </section>
        <section v-if="code && code !== 'CNY'">
          <h2>{{ code }} 汇率历史</h2>
          <p v-if="!records.length" class="hint">暂无记录，可补录历史汇率。</p>
          <template v-else>
            <div class="log titles">
              <span>生效日期</span><span>汇率</span><span>操作人</span><span>操作</span>
            </div>
            <div v-for="row in records" :key="row.effectiveOn" class="log">
              <span>{{ row.effectiveOn }}</span><strong>{{ displayRate(row.rateToCny) }}</strong
              ><span>{{ row.operator }}</span>
              <button :disabled="busy" @click="reset(row.currency, row)">更正</button>
              <small v-if="row.note">{{ row.note }}</small>
            </div>
          </template>
        </section>
      </div>
    </div>
  </div>
</template>
<style scoped>
h1 small,
.trial {
  background: #e7f7f3;
  color: #007669;
  padding: 6px 10px;
  border-radius: 7px;
}
.grid {
  display: grid;
  grid-template-columns: minmax(0, 1.23fr) minmax(0, 1fr);
  gap: 20px;
  align-items: start;
}
.right,
fieldset {
  display: grid;
  gap: 16px;
  min-width: 0;
}
.rate-line,
.log {
  display: grid;
  align-items: center;
  text-align: left;
  grid-template-columns: 1fr 1fr 1fr 1.2fr;
  gap: 8px;
  overflow-wrap: anywhere;
  font-size: 13px;
}
.rates .rate-line {
  padding: 13px 10px;
}
.rate-line small {
  display: block;
}
.log {
  grid-template-columns: 1fr 1fr 0.8fr auto;
}
.log button {
  padding: 4px 8px;
  min-height: 30px;
  color: #00796e;
}
.log small {
  grid-column: 1/-1;
}
.titles {
  background: #f2f6fa;
  padding: 10px;
  border-radius: 6px;
  color: #516579;
}
.missing {
  color: #9b5c06;
}
.trial {
  padding: 18px;
}
.trial .row {
  margin-top: 10px;
}
.rates .row input {
  display: inline-block;
  width: auto;
  min-height: 34px;
  padding: 5px;
  margin: 0;
}
.rates > p {
  margin-bottom: 15px;
}
@media (max-width: 1160px) {
  .grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
@media (max-width: 550px) {
  .rates .rate-line,
  .log {
    padding: 6px 2px;
    font-size: 12px;
    gap: 5px;
  }
  .right {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
