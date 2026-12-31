<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { useSessionStore } from '../stores/session'
import { useCatalogStore } from '../stores/catalog'
import {
  references,
  type Draft,
  type Directory,
  type Reference,
  type Quote,
  type Estimate,
} from '../api/references'

const props = defineProps<{ carrier: Reference; quotes: Quote[] }>()
const emit = defineEmits<{ reload: [directory: Directory] }>()
const catalog = useCatalogStore()
const session = useSessionStore()
const router = useRouter()
const today = new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Shanghai' }).format(new Date())
const draft = ref<Draft<Quote>>()
const busy = ref(false)
const error = ref('')
const message = ref('')
const date = ref(today)
const siteId = ref(catalog.available[0]?.id ?? 0)
const service = ref('')
const weight = ref('1')
const lines = ref<Quote[]>([])
const estimate = ref<Estimate>()
const selected = computed(() => lines.value.find((row) => row.serviceCode === service.value))
let request = 0
function siteName(id: number) {
  return catalog.data.sites.find((site) => site.id === id)?.name
}
function edit(row?: Quote, newVersion = false) {
  error.value = ''
  message.value = ''
  draft.value = row
    ? {
        ...row,
        id: newVersion ? undefined : row.id,
        version: newVersion ? undefined : row.version,
        effectiveOn: newVersion ? today : row.effectiveOn,
        enabled: newVersion || row.enabled,
      }
    : {
        carrierId: props.carrier.id,
        marketplaceId: siteId.value,
        serviceCode: '',
        pricePerKg: '',
        fixedFee: '0',
        enabled: true,
        effectiveOn: today,
      }
}
async function failed(cause: unknown) {
  error.value = cause instanceof Error ? cause.message : '请求失败，请重试'
  await session.refresh()
  if (!session.user) await router.replace('/login')
  else if (session.user.roleCode !== 'ADMIN') await router.replace('/')
}
async function loadLines(preferred = service.value) {
  const current = ++request
  lines.value = []
  estimate.value = undefined
  if (!date.value || !siteId.value || !props.carrier.enabled) return
  try {
    const options = await references.lines(props.carrier.id, siteId.value, date.value)
    if (current !== request) return
    lines.value = options
    service.value =
      options.find((q) => q.serviceCode === preferred)?.serviceCode ?? options[0]?.serviceCode ?? ''
  } catch (cause) {
    if (current === request) await failed(cause)
  }
}
watch([siteId, date, () => props.carrier.enabled], () => loadLines(), { immediate: true })
watch([weight, service], () => {
  estimate.value = undefined
})

async function save() {
  if (!draft.value || !session.state || busy.value) return
  busy.value = true
  error.value = ''
  const line = draft.value
  try {
    await references.saveQuote(line, session.state.csrfToken)
    emit('reload', await references.all())
    draft.value = undefined
    message.value = '报价已保存'
    siteId.value = line.marketplaceId
    service.value = line.serviceCode.toUpperCase()
    await loadLines()
  } catch (cause) {
    await failed(cause)
  } finally {
    busy.value = false
  }
}
async function calculate() {
  if (!session.state || busy.value || !selected.value) return
  error.value = ''
  message.value = ''
  estimate.value = undefined
  busy.value = true
  try {
    estimate.value = await references.estimate(
      {
        carrierId: props.carrier.id,
        marketplaceId: siteId.value,
        serviceCode: service.value,
        date: date.value,
        weightKg: weight.value,
      },
      session.state.csrfToken,
    )
  } catch (cause) {
    await failed(cause)
    await loadLines()
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <section>
    <div class="row">
      <h2>
        运费参考价 <small>{{ carrier.name }}</small>
      </h2>
      <button v-if="carrier.enabled && catalog.available.length" :disabled="busy" @click="edit()">
        ＋ 添加线路
      </button>
    </div>
    <p class="hint">参考价仅用于试算，实扣金额按账单填写。</p>
    <p v-if="!carrier.enabled">物流商已停用，历史报价保留。</p>
    <p v-else-if="!catalog.available.length">
      请先<RouterLink to="/settings/sites">启用目的站点</RouterLink>。
    </p>
    <form v-else-if="draft" @submit.prevent="save">
      <fieldset :disabled="busy">
        <div class="pair">
          <label
            >目的站点<select v-model="draft.marketplaceId" required :disabled="!!draft.id">
              <option v-for="site in catalog.available" :key="site.id" :value="site.id">
                {{ site.name }}
              </option>
            </select></label
          >
          <label
            >线路名称 / 代码<input
              v-model.trim="draft.serviceCode"
              maxlength="64"
              required
              :readonly="!!draft.id"
              placeholder="例如 美国专线"
          /></label>
          <label
            >单价（元/kg）<input
              v-model.trim="draft.pricePerKg"
              required
              inputmode="decimal"
              pattern="[0-9]{1,15}(\.[0-9]{1,4})?"
              placeholder="最多 4 位小数"
          /></label>
          <label
            >固定费（元/票）<input
              v-model.trim="draft.fixedFee"
              required
              inputmode="decimal"
              pattern="[0-9]{1,15}(\.[0-9]{1,4})?"
          /></label>
          <label
            >生效日期<input v-model="draft.effectiveOn" type="date" :readonly="!!draft.id" required
          /></label>
          <div class="toggles">
            <label><input v-model="draft.enabled" type="checkbox" />启用报价</label>
          </div>
        </div>
        <div class="actions">
          <button type="button" @click="draft = undefined">取消</button
          ><button class="primary">保存报价</button>
        </div>
      </fieldset>
    </form>
    <form v-else-if="quotes.length" @submit.prevent="calculate">
      <fieldset :disabled="busy">
        <div class="pair">
          <label
            >目的站点<select v-model="siteId">
              <option v-for="site in catalog.available" :key="site.id" :value="site.id">
                {{ site.name }}
              </option>
            </select></label
          >
          <label>试算日期<input v-model="date" type="date" required /></label>
          <label
            >可用线路<select v-model="service" :disabled="!lines.length">
              <option v-for="q in lines" :key="q.id" :value="q.serviceCode">
                {{ q.serviceCode }}
              </option>
            </select></label
          >
          <label
            >计费重量（kg）<input
              v-model.trim="weight"
              required
              inputmode="decimal"
              pattern="[0-9]{1,7}(\.[0-9]{1,4})?"
          /></label>
        </div>
        <div class="row">
          <small>{{
            selected
              ? selected.pricePerKg + ' 元/kg ＋ ' + selected.fixedFee + ' 元/票'
              : '所选日期和站点暂无可用线路'
          }}</small><button class="primary" :disabled="!selected">试算运费</button>
        </div>
        <p v-if="estimate" class="preview">
          预估运费 <strong>¥{{ estimate.amount }}</strong> · 每票
        </p>
      </fieldset>
    </form>
    <p v-if="error" role="alert">{{ error }}</p>
    <p v-if="message" role="status">{{ message }}</p>
    <template v-if="quotes.length">
      <h3>线路报价记录</h3>
      <div v-for="q in quotes" :key="q.id" class="row line">
        <div>
          <strong>{{ siteName(q.marketplaceId) }} · {{ q.serviceCode }}</strong>
          {{ q.enabled ? '' : '已停用' }}
          <small>{{ q.effectiveOn }} 起 · {{ q.pricePerKg }} 元/kg ＋ {{ q.fixedFee }} 元/票</small>
        </div>
        <div
          v-if="carrier.enabled && catalog.available.some((site) => site.id === q.marketplaceId)"
          class="row"
        >
          <button :disabled="busy" @click="edit(q, true)">新增版本</button>
          <button :disabled="busy" @click="edit(q)">编辑</button>
        </div>
      </div>
    </template>
  </section>
</template>
<style scoped>
fieldset {
  display: grid;
  gap: 15px;
  grid-template-columns: minmax(0, 1fr);
}
h3 {
  margin: 0;
}
.line {
  border-top: 1px solid #e0e9ef;
  padding-top: 12px;
  overflow-wrap: anywhere;
}
.line small {
  display: block;
  margin-top: 5px;
}
.line button {
  padding: 5px 8px;
  min-height: 32px;
}
.preview strong {
  color: #00796e;
  font-size: 19px;
}
</style>
