<script setup lang="ts">
import { computed, ref } from 'vue'
import { useCatalogStore } from '../stores/catalog'
import type { Account, Directory, Grant, Details, Role } from '../api/members'
const props = defineProps<{ user?: Account; directory: Directory; busy: boolean }>()
const emit = defineEmits<{ save: [login: string, details: Details]; cancel: [] }>()
const catalog = useCatalogStore()
const login = ref(props.user?.loginName ?? '')
const name = ref(props.user?.displayName ?? '')
const role = ref<Role>(props.user?.roleCode ?? 'OPERATOR')
const choices = ref(
  catalog.data.stores.map((store) => {
    const current = props.directory.assignments.find(
      (row) => row.userId === props.user?.id && row.storeId === store.id,
    )
    return {
      store,
      checked: !!current,
      grant: {
        storeId: store.id,
        canViewProfit: current?.canViewProfit ?? false,
        canExport: current?.canExport ?? false,
        canVoid: current?.canVoid ?? false,
      } satisfies Grant,
    }
  }),
)
const selected = computed(() => choices.value.filter((row) => row.checked))
function save() {
  emit('save', login.value, {
    displayName: name.value,
    roleCode: role.value,
    grants: role.value === 'ADMIN' ? [] : selected.value.map((row) => row.grant),
  })
}
</script>
<template>
  <section>
    <div class="row">
      <h2>{{ user ? '编辑成员' : '邀请成员' }}</h2>
      <button :disabled="busy" @click="emit('cancel')">返回用户管理</button>
    </div>
    <form @submit.prevent="save">
      <fieldset :disabled="busy">
        <div class="fields">
          <label
            >姓名<input v-model.trim="name" maxlength="64" required placeholder="成员显示名称"
          /></label>
          <label
            >登录名<input
              v-model.trim="login"
              maxlength="64"
              required
              :readonly="!!user"
              placeholder="成员登录时使用"
          /></label>
          <label
            >角色<select v-model="role">
              <option value="OPERATOR">运营成员</option>
              <option value="ADMIN">管理员</option>
            </select></label
          >
        </div>
        <template v-if="role === 'OPERATOR'">
          <h3>
            负责店铺 <small>已选 {{ selected.length }} 家</small>
          </h3>
          <p class="hint">
            同一家店铺可以由多人负责。成员仅可查看和修改本人创建的订单，附加权限按店铺独立设置。
          </p>
          <p v-if="!choices.length">还没有店铺，可先邀请成员，稍后再授权。</p>
          <div
            v-for="row in choices"
            :key="row.store.id"
            class="permission"
            :class="{ granted: row.checked }"
          >
            <label
              ><input
                v-model="row.checked"
                type="checkbox"
                :disabled="!row.store.enabled && !row.checked"
              />{{ row.store.name }} <small v-if="!row.store.enabled">已停用</small></label
            >
            <div class="toggles">
              <label
                ><input
                  v-model="row.grant.canViewProfit"
                  type="checkbox"
                  :disabled="!row.checked || !row.store.enabled"
                />查看本人利润</label
              >
              <label
                ><input
                  v-model="row.grant.canExport"
                  type="checkbox"
                  :disabled="!row.checked || !row.store.enabled"
                />导出本人订单</label
              >
              <label
                ><input
                  v-model="row.grant.canVoid"
                  type="checkbox"
                  :disabled="!row.checked || !row.store.enabled"
                />作废本人订单</label
              >
            </div>
          </div>
        </template>
        <p v-else class="warning">
          管理员可以管理全部成员和新旧店铺，查看和修改所有人的订单。请确认需要授予此权限。
        </p>
        <small>{{
          user ? '保存后该成员的旧会话将失效。' : '成员通过一次性邀请自行设置密码。'
        }}</small>
        <div class="actions">
          <button type="button" @click="emit('cancel')">取消</button
          ><button class="primary">{{ user ? '保存授权' : '生成邀请' }}</button>
        </div>
      </fieldset>
    </form>
  </section>
</template>
<style scoped>
fieldset {
  display: grid;
  gap: 16px;
}
.fields {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 15px;
}
h3 {
  margin: 8px 0 0;
}
.permission {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px;
  border: 1px solid #dbe6eb;
  border-radius: 10px;
  padding: 16px;
}
.granted {
  background: #f0faf7;
  border-color: #85cfc0;
}
.permission label {
  display: flex;
  align-items: center;
  gap: 7px;
  overflow-wrap: anywhere;
}
.warning {
  color: #93590a;
  background: #fff7e7;
  padding: 16px;
}
@media (max-width: 720px) {
  .fields {
    grid-template-columns: 1fr;
  }
}
</style>
