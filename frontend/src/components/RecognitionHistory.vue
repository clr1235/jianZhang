<script setup lang="ts">
import type { Recognition } from '../api/purchases'
defineProps<{ history: Recognition[] }>()
const actions = { ADD: '新增', REPLACE: '替换', CORRECT: '修正', REMOVE: '移出当前明细' }
</script>
<template>
  <details>
    <summary>识别与修正记录（{{ history.length }}）</summary>
    <article v-for="(entry, index) in history" :key="index">
      <strong>实购行 #{{ entry.itemId }} · {{ actions[entry.action] }} · {{ entry.actor }}</strong>
      <small
        >{{
          new Date(entry.recordedAt).toLocaleString('zh-CN', { timeZone: 'Asia/Shanghai' })
        }}
        北京时间</small
      >
      <template v-if="entry.raw">
        <p>原文 · {{ entry.raw }}</p>
        <p>
          初识别 · {{ entry.version }} · {{ entry.status === 'REVIEW' ? '待确认' : '已提取' }} ·
          {{ entry.initialName || '未识别商品' }} / {{ entry.initialSpec || '未确定规格' }} /
          {{ entry.initialQuantity ?? '未确定' }} 包
        </p>
      </template>
      <p>
        实购 · {{ entry.name }} / {{ entry.actualSpec || '未填规格' }} / {{ entry.quantity }} 包
      </p>
      <p v-if="entry.reason">修正原因 · {{ entry.reason }}</p>
    </article>
  </details>
</template>
<style scoped>
summary {
  cursor: pointer;
  color: #087769;
  font-weight: 600;
}
article {
  margin-top: 12px;
  padding: 14px;
  background: #f3f7fb;
  border-radius: 10px;
  overflow-wrap: anywhere;
}
small {
  display: block;
  margin-top: 6px;
}
p {
  white-space: pre-wrap;
  margin: 8px 0 0;
}
</style>
