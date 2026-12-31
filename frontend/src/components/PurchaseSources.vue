<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import type { Entry } from '../api/products'
import { references, type Reference } from '../api/references'
import { purchaseSources, sourceDraft, type Source, type SourceDraft } from '../api/purchaseSources'
import { useSessionStore } from '../stores/session'
import PurchaseSourceForm from './PurchaseSourceForm.vue'
const props = defineProps<{ product: Entry; scopeName: string }>()
defineEmits<{ close: [] }>()
const session = useSessionStore()
const admin = computed(() => session.user?.roleCode === 'ADMIN')
const api = purchaseSources(props.product.variant.id!)
const sources = ref<Source[]>([])
const platforms = ref<Reference[]>([])
const draft = ref<SourceDraft>()
const original = computed(() => sources.value.find((s) => s.id === draft.value?.id))
const busy = ref(false)
const error = ref('')
const notice = ref('')
const ready = ref(false)
async function run(task: () => Promise<void>) {
  if (busy.value) return
  busy.value = true
  notice.value = ''
  error.value = ''
  try {
    await task()
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '请求失败，请刷新重试'
  } finally {
    busy.value = false
  }
}
function load() {
  return run(async () => {
    const [list, options] = await Promise.all([api.list(), references.options()])
    sources.value = list
    platforms.value = options.filter((item) => item.kind === 'PLATFORM')
    ready.value = true
  })
}
onMounted(load)
function edit(source?: Source) {
  const platform = platforms.value.find((p) => p.preferred) ?? platforms.value[0]
  if (!platform) return
  draft.value = sourceDraft(platform.id, source)
  notice.value = ''
  error.value = ''
}
async function refresh(message: string) {
  draft.value = undefined
  notice.value = message
  ready.value = false
  sources.value = await api.list()
  ready.value = true
}
function save() {
  return run(async () => {
    if (!draft.value) return
    await api.save(draft.value, admin.value, session.state!.csrfToken)
    await refresh(admin.value ? '采购来源已保存' : '建议已提交，管理员确认后可供店铺选用')
  })
}
function prefer(source: Source) {
  return run(async () => {
    const next = sourceDraft(source.details.platformId, source)
    next.preferred = true
    await api.save(next, true, session.state!.csrfToken)
    await refresh('默认来源已更新')
  })
}
function disable(source: Source) {
  return run(async () => {
    await api.disable(source, session.state!.csrfToken)
    await refresh('来源已停用')
  })
}
</script>
<template>
  <div class="sources">
    <div class="row">
      <h1>采购对应关系</h1>
      <button :disabled="busy" @click="$emit('close')">返回商品档案</button>
    </div>
    <section>
      <div class="row">
        <h2>{{ product.name }} · {{ product.variant.sku }}</h2>
        <small>{{ scopeName }}</small>
      </div>
      <div class="row">
        <div class="chips">
          <strong class="on">亚马逊销售规格</strong>
          <span v-for="(value, key) in product.variant.attributes" :key="key"
            >{{ key }} · {{ value }}</span
          >
          <small v-if="!Object.keys(product.variant.attributes).length">无自定义属性</small>
        </div>
        <button v-if="platforms.length" class="primary" :disabled="busy || !!draft" @click="edit()">
          {{ admin ? '＋ 新增采购来源' : '＋ 建议新来源' }}
        </button>
      </div>
      <p v-if="ready && !platforms.length" class="hint">
        <RouterLink v-if="admin" to="/settings/references">请先在常用资料中启用采购平台</RouterLink
        ><template v-else>请联系管理员启用采购平台</template>
      </p>
      <template v-if="ready">
        <div
          v-for="source in sources"
          :key="source.id"
          class="source"
          :class="{ preferred: source.preferred }"
        >
          <div>
            <strong>{{ source.details.supplier }}</strong>
            <small
              >{{ source.platformName }} · {{ source.details.domesticSku || '未填国内 SKU' }}</small
            >
            <span v-if="!source.platformEnabled">平台已停用</span>
            <span v-else-if="source.status === 'PENDING'" class="pending">待审核</span>
            <span v-else-if="source.status === 'DISABLED'">已停用</span>
            <span v-else-if="source.preferred" class="on">★ 默认来源</span>
          </div>
          <div>
            {{ source.details.recommendedSpec || '未填推荐规格' }}
            <small
              >每份 {{ source.details.salePieces }} 件 · 每包
              {{ source.details.packPieces }} 件</small
            >
            <small v-for="(alias, i) in source.aliases" :key="i"
              >{{ alias.attribute }} · {{ alias.domesticValue }} → {{ alias.salesValue }}</small
            >
          </div>
          <strong>{{
            source.details.referencePrice
              ? '¥' + source.details.referencePrice + ' / 包'
              : '暂无参考价'
          }}</strong>
          <div class="controls">
            <a
              v-if="source.details.purchaseUrl"
              :href="source.details.purchaseUrl"
              target="_blank"
              rel="noopener noreferrer"
              >打开链接 ↗</a
            >
            <template v-if="admin">
              <button
                v-if="source.status === 'CONFIRMED' && !source.preferred && source.platformEnabled"
                :disabled="busy || !!draft"
                @click="prefer(source)"
              >
                设为默认
              </button>
              <button
                v-if="source.platformEnabled"
                :disabled="busy || !!draft"
                @click="edit(source)"
              >
                {{
                  source.status === 'PENDING'
                    ? '审核'
                    : source.status === 'DISABLED'
                      ? '重新启用'
                      : '编辑'
                }}
              </button>
              <button
                v-if="source.status !== 'DISABLED'"
                :disabled="busy || !!draft"
                @click="disable(source)"
              >
                停用
              </button>
            </template>
          </div>
        </div>
        <p v-if="!sources.length" class="hint">此 SKU 暂无可用采购来源。</p>
      </template>
      <p class="hint">推荐规格和单价仅供参考。实际采购信息以国内采购订单为准。</p>
      <p v-if="notice" role="status">{{ notice }}</p>
    </section>
    <PurchaseSourceForm
      v-if="draft"
      v-model="draft"
      :admin="admin"
      :original="original"
      :platforms="platforms"
      :attributes="product.variant.attributes"
      :busy="busy"
      @save="save"
      @cancel="draft = undefined"
    />
    <p v-if="error" role="alert">
      {{ error }} <button v-if="!ready" @click="load">重新加载</button>
    </p>
  </div>
</template>
<style scoped>
.sources {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 18px;
}
.source {
  display: grid;
  grid-template-columns: 1.1fr 1.5fr 1fr 1.6fr;
  align-items: center;
  gap: 12px;
  border-top: 1px solid #e3ebf1;
  padding: 14px;
  overflow-wrap: anywhere;
}
.source small {
  display: block;
  margin: 6px 0;
}
.preferred {
  background: #eefaf6;
  border-radius: 10px;
}
.pending {
  color: #965500;
}
.controls {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
  justify-content: flex-end;
}
.controls button {
  padding: 5px 9px;
  min-height: 32px;
}
@media (max-width: 1150px) {
  .source {
    grid-template-columns: 1fr 1fr;
  }
  .controls {
    justify-content: flex-start;
  }
}
@media (max-width: 610px) {
  .source {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
