import { createRouter, createWebHistory } from 'vue-router'

import ConsoleLayout from '../layouts/ConsoleLayout.vue'
import AuditLogsView from '../views/AuditLogsView.vue'
import DashboardView from '../views/DashboardView.vue'
import FilesView from '../views/FilesView.vue'
import LoginView from '../views/LoginView.vue'
import TaskDetailView from '../views/TaskDetailView.vue'
import TasksView from '../views/TasksView.vue'

const router = createRouter({
  history: createWebHistory(),
  scrollBehavior: () => ({ top: 0 }),
  routes: [
    { path: '/login', name: 'login', component: LoginView },
    {
      path: '/',
      component: ConsoleLayout,
      children: [
        { path: '', name: 'dashboard', component: DashboardView },
        { path: 'tasks', name: 'tasks', component: TasksView },
        { path: 'tasks/:id', name: 'task-detail', component: TaskDetailView },
        { path: 'files', name: 'files', component: FilesView },
        { path: 'logs', name: 'logs', component: AuditLogsView },
      ],
    },
    { path: '/:pathMatch(.*)*', redirect: '/' },
  ],
})

export default router
