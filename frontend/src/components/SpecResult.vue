<script setup lang="ts">
import { results, type History } from '../api/specChecks'
defineProps<{ entry: History }>()
</script>
<template>
  <div class="report">
    <div class="row">
      <strong :class="entry.snapshot.result">本行{{ results[entry.snapshot.result] }}</strong
      ><small
        >#{{ entry.id }} · {{ entry.actor }} ·
        {{ new Date(entry.checkedAt).toLocaleString('zh-CN', { timeZone: 'Asia/Shanghai' }) }}
        北京时间</small
      >
    </div>
    <small
      >{{ entry.snapshot.product }} · {{ entry.snapshot.shares }} 份 ×
      {{ entry.snapshot.salePieces }} 件 / 份 · 销售版本 {{ entry.orderVersion }} · 采购版本
      {{ entry.purchaseVersion }}</small
    >
    <small v-for="(value, key) in entry.snapshot.requirements" :key="key">
      {{ key }} · {{ value }}
    </small>
    <div v-for="item in entry.snapshot.items" :key="item.itemId" class="checked">
      <strong>{{ item.product }} · {{ item.packs }} 包 × {{ item.packPieces }} 件 / 包</strong>
      <small>
        {{ item.verified ? '商品已核实' : '商品待核实' }}
        <span v-if="item.source"> · {{ item.source.supplier }} {{ item.source.domesticSku }}</span>
        <span v-if="item.actualSpec"> · {{ item.actualSpec }}</span>
      </small>
      <div
        v-for="field in item.fields"
        :key="field.attribute"
        :class="['comparison', field.result]"
      >
        <b>{{ field.attribute }}</b><span>要求 {{ field.expected }}</span
        ><span>实购 {{ field.actual || '未识别' }}</span
        ><span>{{ field.message }}</span
        ><b>{{ results[field.result] }}</b>
      </div>
    </div>
    <div :class="['comparison', entry.snapshot.quantity.result]">
      <b>件数合计</b><span>要求 {{ entry.snapshot.quantity.expected }}</span
      ><span>实购 {{ entry.snapshot.quantity.actual }}</span
      ><span>{{ entry.snapshot.quantity.message }}</span
      ><b>{{ results[entry.snapshot.quantity.result] }}</b>
    </div>
  </div>
</template>
<style scoped>
.report,
.checked {
  display: grid;
  gap: 8px;
  min-width: 0;
  overflow-wrap: anywhere;
}
.report {
  background: white;
  padding: 14px;
  border: 1px solid #dce7ed;
  border-radius: 10px;
}
.checked {
  padding-top: 10px;
  border-top: 1px solid #e3ecee;
}
.comparison {
  display: grid;
  grid-template-columns: 1fr 1fr 1fr 1.6fr auto;
  gap: 8px;
  padding: 9px;
  border-radius: 6px;
  font-size: 13px;
}
.PASS {
  color: #036457;
}
.REVIEW {
  color: #8b520a;
  background: #fff4dc;
}
.MISMATCH {
  color: #a22727;
  background: #ffeded;
}
@media (max-width: 750px) {
  .comparison {
    grid-template-columns: 1fr 1fr;
  }
}
</style>
