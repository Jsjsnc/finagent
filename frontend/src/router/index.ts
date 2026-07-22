import { createRouter, createWebHistory } from 'vue-router'

import ConsoleLayout from '../layouts/ConsoleLayout.vue'
import AuditLogsView from '../views/AuditLogsView.vue'
import AccessManagementView from '../views/AccessManagementView.vue'
import DashboardView from '../views/DashboardView.vue'
import FilesView from '../views/FilesView.vue'
import LoginView from '../views/LoginView.vue'
import PolicyCenterView from '../views/PolicyCenterView.vue'
import SystemSettingsView from '../views/SystemSettingsView.vue'
import TaskDetailView from '../views/TaskDetailView.vue'
import TasksView from '../views/TasksView.vue'
import { authStore } from '../stores/auth'

const router = createRouter({
  history: createWebHistory(),
  scrollBehavior: () => ({ top: 0 }),
  routes: [
    { path: '/login', name: 'login', component: LoginView, meta: { public: true } },
    {
      path: '/',
      component: ConsoleLayout,
      meta: { requiresAuth: true },
      children: [
        { path: '', name: 'dashboard', component: DashboardView },
        { path: 'tasks', name: 'tasks', component: TasksView },
        { path: 'tasks/:id', name: 'task-detail', component: TaskDetailView },
        { path: 'files', name: 'files', component: FilesView },
        { path: 'logs', name: 'logs', component: AuditLogsView },
        { path: 'policies', name: 'policies', component: PolicyCenterView },
        { path: 'access', name: 'access', component: AccessManagementView },
        { path: 'settings', name: 'settings', component: SystemSettingsView },
      ],
    },
    { path: '/:pathMatch(.*)*', redirect: '/' },
  ],
})

router.beforeEach(async (to) => {
  await authStore.ensureSession()
  const isPublic = to.matched.some((record) => record.meta.public)
  const requiresAuth = to.matched.some((record) => record.meta.requiresAuth)

  if (isPublic && authStore.isAuthenticated.value) {
    const redirect = typeof to.query.redirect === 'string' ? to.query.redirect : '/'
    return redirect
  }
  if (requiresAuth && !authStore.isAuthenticated.value) {
    return { name: 'login', query: { redirect: to.fullPath } }
  }
  return true
})

export default router
