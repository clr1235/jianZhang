<script setup lang="ts">
import { blankVariant, type Draft } from '../api/products'
import ProductRulePanel from './ProductRulePanel.vue'
const draft = defineModel<Draft>({ required: true })
defineProps<{ busy: boolean; error: string; scopeName: string }>()
defineEmits<{ save: []; cancel: [] }>()
</script>
<template>
  <form @submit.prevent="$emit('save')">
    <section>
      <div class="row">
        <h2>{{ draft.id ? '编辑商品' : '新增商品' }}</h2>
        <small>{{ scopeName }}</small>
      </div>
      <div class="identity">
        <label
          >商品名称<input
            v-model.trim="draft.name"
            required
            maxlength="160"
            placeholder="例如 保温杯"
        /></label>
        <div class="toggles">
          <label><input v-model="draft.enabled" type="checkbox" />启用商品</label>
        </div>
      </div>
    </section>
    <section>
      <div class="row">
        <h2>销售 SKU 与变体</h2>
        <button type="button" class="on" @click="draft.variants.push(blankVariant())">
          ＋ 添加变体
        </button>
      </div>
      <small>同一店铺和站点内，销售 SKU 不能重复。固定款可不填属性。</small>
      <div
        v-for="(variant, index) in draft.variants"
        :key="variant.id ?? 'new' + index"
        class="variant"
      >
        <div class="identity">
          <label
            >销售 SKU<input
              v-model.trim="variant.sku"
              required
              maxlength="100"
              placeholder="亚马逊卖家 SKU"
          /></label>
          <div class="toggles">
            <label><input v-model="variant.enabled" type="checkbox" />启用变体</label>
            <button
              v-if="!variant.id && draft.variants.length > 1"
              type="button"
              @click="draft.variants.splice(index, 1)"
            >
              移除变体
            </button>
          </div>
        </div>
        <div v-for="(attr, i) in variant.attributes" :key="i" class="attribute">
          <label
            >属性名称<input
              v-model.trim="attr.name"
              required
              maxlength="40"
              placeholder="例如 容量"
          /></label>
          <label
            >属性值<input
              v-model.trim="attr.value"
              required
              maxlength="160"
              placeholder="例如 500 mL"
          /></label>
          <button type="button" @click="variant.attributes.splice(i, 1)">移除</button>
        </div>
        <div>
          <button
            class="on"
            type="button"
            @click="variant.attributes.push({ name: '', value: '' })"
          >
            ＋ 自定义属性
          </button>
        </div>
      </div>
    </section>
    <ProductRulePanel v-model="draft" />
    <section class="footer">
      <p v-if="error" role="alert">{{ error }}</p>
      <div class="actions">
        <button type="button" :disabled="busy" @click="$emit('cancel')">取消</button
        ><button class="primary" :disabled="busy">{{ draft.id ? '保存修改' : '保存商品' }}</button>
      </div>
    </section>
  </form>
</template>
<style scoped>
form {
  max-width: 960px;
  margin: 0 auto;
}
.footer .actions {
  border: 0;
  padding: 0;
}
.variant {
  display: grid;
  gap: 14px;
  border-top: 1px solid #e2ebef;
  padding-top: 16px;
}
.identity,
.attribute {
  display: grid;
  align-items: end;
  gap: 12px;
  grid-template-columns: minmax(0, 1fr) auto;
}
.attribute {
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr) auto;
}
.toggles {
  min-height: 42px;
}
@media (max-width: 600px) {
  .identity {
    grid-template-columns: 1fr;
  }
  .attribute {
    gap: 5px;
  }
  .attribute button {
    padding-inline: 6px;
  }
}
</style>
