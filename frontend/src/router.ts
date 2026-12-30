import { createRouter, createWebHashHistory } from 'vue-router'
import { useSessionStore } from './stores/session'
import AuthForm from './views/AuthForm.vue'
import WorkspaceLayout from './views/WorkspaceLayout.vue'
import WorkspaceHome from './views/WorkspaceHome.vue'

export const router = createRouter({
  history: createWebHashHistory(),
  routes: [
    { path: '/login', component: AuthForm },
    {
      path: '/',
      component: WorkspaceLayout,
      children: [
        { path: '', component: WorkspaceHome },
        { path: 'account', component: AuthForm },
      ],
    },
    { path: '/:pathMatch(.*)*', redirect: '/' },
  ],
})

router.beforeEach(async (to, from) => {
  const session = useSessionStore()
  if (session.user && from.path !== to.path) session.clearFeedback()
  await session.refresh()
  if (session.offline) return true
  if (!session.user && to.path !== '/login') return '/login'
  if (session.user && to.path === '/login') return '/'
})
