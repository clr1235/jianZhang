import { createRouter, createWebHashHistory } from 'vue-router'
import { useSessionStore } from './stores/session'
import { useCatalogStore } from './stores/catalog'
import AuthForm from './views/AuthForm.vue'
import WorkspaceLayout from './views/WorkspaceLayout.vue'
import WorkspaceHome from './views/WorkspaceHome.vue'

export const router = createRouter({
  history: createWebHashHistory(),
  routes: [
    { path: '/activate', component: () => import('./views/ActivateView.vue') },
    { path: '/login', component: AuthForm },
    {
      path: '/',
      component: WorkspaceLayout,
      children: [
        { path: '', component: WorkspaceHome },
        { path: 'purchases', component: () => import('./views/PurchasesView.vue') },
        { path: 'sales', component: () => import('./views/SalesListView.vue') },
        { path: 'sales/:id(\\d+)', component: () => import('./views/OrderDetailView.vue') },
        { path: 'sales/new', component: () => import('./views/NewOrderView.vue') },
        { path: 'products', component: () => import('./views/ProductsView.vue') },
        ...(['stores', 'sites'] as const).map((kind) => ({
          path: 'settings/' + kind,
          component: () => import('./views/SettingsView.vue'),
          props: { kind },
          meta: { admin: true },
        })),
        {
          path: 'settings/rates',
          component: () => import('./views/RatesView.vue'),
          meta: { admin: true },
        },
        {
          path: 'settings/accounts',
          component: () => import('./views/AccountsView.vue'),
          meta: { admin: true },
        },
        {
          path: 'settings/references',
          component: () => import('./views/ReferencesView.vue'),
          meta: { admin: true },
        },
        {
          path: 'settings/members',
          component: () => import('./views/MembersView.vue'),
          meta: { admin: true },
        },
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
  if (session.offline || to.path === '/activate') return true
  if (!session.user && to.path !== '/login') return '/login'
  if (session.user && to.path === '/login') return '/'
  if (to.meta.admin && session.user?.roleCode !== 'ADMIN') return '/'
  if (session.user) await useCatalogStore().load()
})
