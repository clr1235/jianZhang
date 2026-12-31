<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import {
  purchases,
  corrected,
  type Candidate,
  type Recognition,
  type ActualItem,
} from '../api/purchases'
import { useSessionStore } from '../stores/session'
const items = defineModel<ActualItem[]>({ required: true })
const props = defineProps<{ history: Recognition[] }>()
const emit = defineEmits<{ pending: [value: boolean] }>()
const session = useSessionStore()
const open = ref(false)
const busy = ref(false)
const text = ref('')
const error = ref('')
const rows = ref<{ initial: Candidate; item: ActualItem }[]>([])
const existing = computed(() => items.value.filter((i) => i.paste || i.original))
const duplicate = computed(() => {
  const seen = new Set([
    ...props.history.map((h) => h.raw),
    ...items.value.map((i) => i.paste?.raw),
  ])
  for (const { initial } of rows.value) {
    if (seen.has(initial.raw)) return true
    seen.add(initial.raw)
  }
  return false
})
watch(
  () => open.value && !!text.value.trim(),
  (pending) => emit('pending', pending),
)
function reviseText() {
  rows.value = []
  error.value = ''
}
function close() {
  open.value = false
  text.value = ''
  error.value = ''
  rows.value = []
}
async function preview() {
  error.value = ''
  if (
    /收件人|收货人|地址|电话|手机|联系人|身份证|运单号|物流单号|订单号|@|1[3-9](?:[ -]?\d){9}|\d{12,}/.test(
      text.value,
    )
  ) {
    error.value = '请移除个人信息和订单号后再识别'
    return
  }
  busy.value = true
  try {
    const result = await purchases.preview(text.value, session.state!.csrfToken)
    const batchId = globalThis.crypto.randomUUID()
    rows.value = result.map((initial, index) => ({
      initial,
      item: {
        name: initial.name,
        quantity: initial.quantity,
        actualSpec: initial.actualSpec,
        salesItemId: null,
        original: initial,
        paste: { batchId, segment: index + 1, raw: initial.raw, action: 'ADD' },
      },
    }))
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '识别失败，请重试'
  } finally {
    busy.value = false
  }
}
function apply(replace: boolean) {
  for (const { item, initial } of rows.value) {
    if (
      !item.name ||
      !Number.isInteger(item.quantity) ||
      Number(item.quantity) < 1 ||
      (initial.sizes.length && !item.actualSpec)
    ) {
      error.value = '请补全商品、正整数数量及原文中的实际尺寸'
      return
    }
    if (corrected(item, initial) && !item.reason) {
      error.value = '修改或补全识别结果后，请填写修正原因'
      return
    }
  }
  if (
    replace &&
    !globalThis.confirm(
      '替换全部 ' + existing.value.length + ' 行粘贴明细？手填行保留，保存后旧记录可追溯。',
    )
  )
    return
  if (!replace && duplicate.value && !globalThis.confirm('发现重复原文，确认仍要新增并累加数量？'))
    return
  const replacingSaved =
    replace && existing.value.some((i) => i.id || i.paste?.action === 'REPLACE')
  const keep = items.value.filter((i) => !replace || !existing.value.includes(i))
  for (const { item } of rows.value) {
    if (replacingSaved && item.paste) item.paste.action = 'REPLACE'
    keep.push(item)
  }
  items.value = keep
  close()
}
</script>
<template>
  <div class="paste">
    <button v-if="!open" type="button" class="on" @click="open = true">粘贴识别</button>
    <template v-else>
      <div class="row">
        <strong>粘贴识别</strong
        ><button type="button" :disabled="busy" @click="close">取消识别</button>
      </div>
      <template v-if="!rows.length">
        <label
          >脱敏商品片段<textarea
            v-model="text"
            :disabled="busy"
            rows="4"
            maxlength="12000"
            placeholder="桌布 规格：米白 140 × 180 cm 数量：2&#10;滤纸 数量：1"
          />
        </label>
        <small
          >每行一件商品，可另起一行写“规格：”或“数量：”。仅粘贴商品信息，请先删除姓名、地址、电话和订单号。</small
        >
        <button type="button" :disabled="!text.trim() || busy" @click="preview">识别并预览</button>
      </template>
      <template v-else>
        <article v-for="({ initial, item }, i) in rows" :key="i" class="pair">
          <div>
            <strong>原文 {{ i + 1 }} · {{ initial.version }}</strong>
            <p>{{ initial.raw }}</p>
            <b v-if="initial.status === 'REVIEW'">待确认 · 请核实缺失或不明确的信息</b>
            <p v-if="initial.sizes.length">尺寸候选 · {{ initial.sizes.join(' / ') }}</p>
            <small
              >初始提取 · {{ initial.name || '商品未知' }} /
              {{ initial.actualSpec || '规格待定' }} / {{ initial.quantity ?? '数量未知' }}</small
            >
          </div>
          <div class="fields">
            <label>候选商品<input v-model.trim="item.name" maxlength="160" /></label>
            <label
              >候选规格<input
                v-model.trim="item.actualSpec"
                maxlength="500"
                placeholder="尺寸请明确单位，无规格可留空"
            /></label>
            <label
              >候选数量（包）<input
                v-model.number="item.quantity"
                type="number"
                min="1"
                max="2147483647"
            /></label>
            <label v-if="corrected(item, initial)"
              >修正原因<input
                v-model.trim="item.reason"
                placeholder="请说明修改依据"
                maxlength="300"
            /></label>
          </div>
        </article>
        <b v-if="duplicate">发现相同原文，请核对是否重复采购。</b>
        <small>应用到当前表单后，请检查明细并保存采购。手填行会保留。</small>
        <div class="row">
          <button type="button" @click="reviseText">修改原文</button>
          <button v-if="existing.length" type="button" @click="apply(true)">
            替换全部粘贴行（{{ existing.length }}）
          </button>
          <button class="primary" type="button" @click="apply(false)">
            确认新增 {{ rows.length }} 行
          </button>
        </div>
      </template>
      <p v-if="error" role="alert">{{ error }}</p>
    </template>
  </div>
</template>
<style scoped>
.paste,
.fields {
  display: grid;
  gap: 12px;
  min-width: 0;
  grid-template-columns: minmax(0, 1fr);
}
.paste > button {
  justify-self: start;
}
textarea {
  font: inherit;
  padding: 12px;
  border: 1px solid #ccdbe3;
  border-radius: 8px;
  max-width: 100%;
  width: 100%;
  resize: vertical;
}
article {
  background: #eff9f6;
  border: 1px solid #cae4dc;
  border-radius: 12px;
  padding: 16px;
  align-items: start;
}
p {
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
b {
  color: #985105;
  font-size: 14px;
}
</style>
