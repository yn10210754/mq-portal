import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '../stores/auth'

const routes = [
  {
    path: '/login',
    name: 'login',
    component: () => import('../views/Login.vue'),
    meta: { public: true, title: '登录' },
  },
  {
    path: '/',
    component: () => import('../layout/MainLayout.vue'),
    redirect: '/topics',
    children: [
      { path: 'topics', name: 'topics', component: () => import('../views/TopicList.vue'), meta: { title: 'Topic 管理' } },
      { path: 'consumers', name: 'consumers', component: () => import('../views/ConsumerList.vue'), meta: { title: '消费组管理' } },
      { path: 'messages', name: 'messages', component: () => import('../views/MessageCenter.vue'), meta: { title: '消息中心' } },
      { path: 'monitor', name: 'monitor', component: () => import('../views/Monitor.vue'), meta: { title: '监控大盘' } },
      { path: 'audit', name: 'audit', component: () => import('../views/AuditLogs.vue'), meta: { title: '审计日志' } },
    ],
  },
  { path: '/:pathMatch(.*)*', redirect: '/' },
]

const router = createRouter({
  history: createWebHistory(),
  routes,
})

router.beforeEach((to) => {
  const auth = useAuthStore()
  if (to.meta.public) {
    return auth.isLoggedIn && to.path === '/login' ? '/' : true
  }
  if (!auth.isLoggedIn) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  return true
})

router.afterEach((to) => {
  document.title = to.meta.title ? `${to.meta.title} - MQ Portal` : 'MQ Portal'
})

export default router
