<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  members,
  inviteUrl,
  localTime,
  describeChanges,
  type Account,
  type Directory,
  type Ticket,
  type Details,
  type Audit,
} from '../api/members'
import type { PageResult } from '../api/contracts'
import { useSessionStore } from '../stores/session'
import { useCatalogStore } from '../stores/catalog'
import SettingsNav from '../components/SettingsNav.vue'
import MemberEditor from '../components/MemberEditor.vue'

const router = useRouter()
const session = useSessionStore()
const catalog = useCatalogStore()
const directory = ref<Directory>({ accounts: [], assignments: [] })
const audit = ref<PageResult<Audit>>()
const edit = ref<Account>()
const editing = ref(false)
const ticket = ref<Ticket>()
const recipient = ref('')
const busy = ref(false)
const error = ref('')
const note = ref('')
const search = ref('')
const filtered = computed(() =>
  directory.value.accounts.filter((user) =>
    (user.displayName + ' ' + user.loginName)
      .toLowerCase()
      .includes(search.value.trim().toLowerCase()),
  ),
)
const statuses = { ACTIVE: '启用', DISABLED: '停用', INVITED: '待激活' }
const actions: Record<string, string> = {
  INVITE: '创建邀请',
  ACTIVATE: '激活账号',
  REISSUE: '重发邀请',
  ENABLE: '启用账号',
  DISABLE: '停用账号',
  GRANT: '授权店铺',
  REVOKE: '撤销授权',
  CHANGE_ACCESS: '调整权限',
  EDIT_MEMBER: '编辑成员',
}
function grant(user: Account, store: number) {
  return directory.value.assignments.find((row) => row.userId === user.id && row.storeId === store)
}
function cancel() {
  editing.value = false
  error.value = ''
}
function begin(user?: Account) {
  edit.value = user
  editing.value = true
  ticket.value = undefined
  error.value = ''
  note.value = ''
}
async function run(task: (csrf: string) => Promise<void>) {
  if (busy.value || !session.state) return
  busy.value = true
  error.value = ''
  note.value = ''
  try {
    await task(session.state.csrfToken)
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '请求失败，请刷新重试'
    await session.refresh()
    if (!session.user) await router.replace('/login')
    else if (session.user.roleCode !== 'ADMIN') await router.replace('/')
  } finally {
    busy.value = false
  }
}
async function reload() {
  directory.value = await members.list()
  editing.value = false
  audit.value = undefined
}
function save(login: string, details: Details) {
  return run(async (csrf) => {
    if (edit.value) {
      const changed = edit.value.roleCode !== details.roleCode && edit.value.status === 'INVITED'
      await members.update(edit.value, details, csrf)
      note.value = changed
        ? '角色已变更，原邀请已失效，请重新生成邀请。'
        : '授权已保存，成员需重新登录。'
    } else {
      recipient.value = login
      ticket.value = await members.invite(login, details, csrf)
    }
    await reload()
  })
}
function toggle(user: Account) {
  const enabling = user.status === 'DISABLED'
  if (!globalThis.confirm('确认' + (enabling ? '启用' : '停用') + '“' + user.displayName + '”？'))
    return
  return run(async (csrf) => {
    ticket.value = undefined
    await members.toggle(user, csrf)
    await reload()
    note.value = enabling
      ? '已启用，待激活成员请重新生成邀请。'
      : '账号已停用，原会话及邀请已失效。'
  })
}
function reissue(user: Account) {
  if (!globalThis.confirm('生成新邀请后，先前的链接将失效。确认继续？')) return
  return run(async (csrf) => {
    recipient.value = user.loginName
    ticket.value = await members.reissue(user, csrf)
    await reload()
  })
}
function historyPage(page: number) {
  return run(async () => {
    ticket.value = undefined
    audit.value = await members.history(page)
  })
}
async function copy() {
  if (!ticket.value) return
  try {
    await globalThis.navigator.clipboard.writeText(inviteUrl(ticket.value.token))
    note.value = '邀请链接已复制'
  } catch {
    note.value = '请手动复制上方完整链接。'
  }
}
onMounted(() => run(reload))
</script>

<template>
  <div class="settings members">
    <SettingsNav />
    <div class="heading row">
      <h1>{{ audit ? '授权记录' : '用户管理' }}</h1>
      <div v-if="!editing" class="row">
        <button v-if="audit" :disabled="busy" @click="run(reload)">返回用户管理</button>
        <template v-else>
          <button :disabled="busy" @click="historyPage(1)">授权记录</button>
          <button class="primary" :disabled="busy" @click="begin()">＋ 邀请成员</button>
        </template>
      </div>
    </div>
    <section v-if="ticket" class="ticket">
      <div class="row">
        <h2>邀请已生成 · {{ recipient }}</h2>
        <button @click="ticket = undefined">关闭</button>
      </div>
      <p>
        请将登录名和一次性链接私下发给本人。链接有效至
        {{ localTime(ticket.expiresAt) }}，关闭后无法再次查看。
      </p>
      <div class="copy">
        <input aria-label="邀请链接" :value="inviteUrl(ticket.token)" readonly /><button
          class="primary"
          @click="copy"
        >
          复制链接
        </button>
      </div>
    </section>
    <p v-if="note" role="status">{{ note }}</p>
    <p v-if="error" role="alert">{{ error }}</p>
    <MemberEditor
      v-if="editing"
      :busy="busy"
      :user="edit"
      :directory="directory"
      @save="save"
      @cancel="cancel"
    />
    <section v-else-if="audit">
      <div class="scroll">
        <table>
          <thead>
            <tr>
              <th>操作时间</th>
              <th>成员</th>
              <th>操作</th>
              <th>店铺与权限</th>
              <th>操作人</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="(event, index) in audit.items" :key="index">
              <td>{{ localTime(event.occurredAt) }}</td>
              <td>{{ event.member }}</td>
              <td>{{ actions[event.action] ?? event.action }}</td>
              <td>{{ event.storeName }} {{ describeChanges(event) }}</td>
              <td>{{ event.actor }}</td>
            </tr>
          </tbody>
        </table>
      </div>
      <div class="actions">
        <small>共 {{ audit.total }} 条 · 第 {{ audit.page }} 页</small>
        <button :disabled="busy || audit.page <= 1" @click="historyPage(audit.page - 1)">
          上一页
        </button>
        <button
          :disabled="busy || audit.page * audit.size >= audit.total"
          @click="historyPage(audit.page + 1)"
        >
          下一页
        </button>
      </div>
    </section>
    <section v-else>
      <div class="row">
        <h2>
          团队成员 <small>{{ directory.accounts.length }} 人</small>
        </h2>
        <input
          v-model="search"
          type="search"
          placeholder="搜索姓名或登录名"
          aria-label="搜索成员"
        />
      </div>
      <div class="scroll">
        <table>
          <thead>
            <tr>
              <th>姓名 / 登录名</th>
              <th>角色</th>
              <th v-for="store in catalog.data.stores" :key="store.id">
                {{ store.name }}{{ store.enabled ? '' : '（停用）' }}
              </th>
              <th>状态</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="user in filtered" :key="user.id">
              <td>
                <strong>{{ user.displayName }}</strong><small>{{ user.loginName }}</small>
              </td>
              <td>{{ user.roleCode === 'ADMIN' ? '管理员' : '运营成员' }}</td>
              <td v-for="store in catalog.data.stores" :key="store.id">
                <span v-if="user.roleCode === 'ADMIN'" class="badge admin">全部订单</span>
                <span v-else-if="grant(user, store.id)" class="badge">本人订单</span
                ><small v-else>未授权</small>
              </td>
              <td>
                <span :class="{ on: user.status === 'ACTIVE' }">{{ statuses[user.status] }}</span>
                <small v-if="user.status === 'INVITED'">{{
                  user.expiresAt && Date.parse(user.expiresAt) > Date.now()
                    ? '有效至 ' + localTime(user.expiresAt)
                    : '需重发邀请'
                }}</small>
              </td>
              <td>
                <small v-if="user.id === session.user?.id">当前账号</small>
                <div v-else class="options">
                  <button :disabled="busy" @click="begin(user)">编辑授权</button>
                  <button v-if="user.status === 'INVITED'" :disabled="busy" @click="reissue(user)">
                    重发邀请
                  </button>
                  <button :disabled="busy" @click="toggle(user)">
                    {{ user.status === 'DISABLED' ? '启用' : '停用' }}
                  </button>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <p v-if="!filtered.length && !busy">暂无匹配的成员</p>
      <p class="hint">
        同一店铺可由多位成员负责。运营成员仅可查看和修改自己创建的订单。停用账号保留授权记录，无法登录。
      </p>
    </section>
  </div>
</template>
<style scoped>
.members section {
  margin-bottom: 16px;
}
.members input[type='search'] {
  width: min(100%, 260px);
}
.members .ticket {
  background: #edfbf6;
  border-color: #94d5c7;
}
.copy {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  gap: 10px;
}
.scroll {
  overflow-x: auto;
}
table {
  border-collapse: collapse;
  width: 100%;
  text-align: left;
  white-space: nowrap;
}
th {
  background: #f3f7fa;
  color: #4e627a;
  font-weight: 600;
}
td,
th {
  padding: 16px 12px;
  border-bottom: 1px solid #e6eef3;
}
td small {
  display: block;
  margin-top: 3px;
}
.badge {
  display: inline-block;
  background: #e4f7ef;
  color: #007869;
  padding: 5px 10px;
  border-radius: 7px;
  font-size: 13px;
}
.admin {
  background: #eaf1ff;
  color: #345e99;
}
.options {
  display: flex;
  gap: 14px;
}
.options button {
  color: #00796e;
  padding: 0;
  border: none;
}
.members > p {
  margin: 12px 0;
}
</style>
