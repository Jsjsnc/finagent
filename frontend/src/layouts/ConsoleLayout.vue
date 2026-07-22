<script setup lang="ts">
import {
  Bell,
  Bot,
  ChevronDown,
  CircleHelp,
  Command,
  Files,
  LayoutDashboard,
  ListChecks,
  LogOut,
  Menu,
  ScrollText,
  BookOpenCheck,
  Search,
  Settings,
  ShieldCheck,
  X,
} from '@lucide/vue'
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { useRouter } from 'vue-router'

import BrandMark from '../components/BrandMark.vue'
import { taskApi } from '../api'
import type { AuditTaskSummaryDto } from '../api/types'
import { authStore } from '../stores/auth'

const route = useRoute()
const router = useRouter()
const mobileOpen = ref(false)
const rawTasks = ref<AuditTaskSummaryDto[]>([])
const reviewCount = computed(() => rawTasks.value.filter((task) => task.currentState === 'WAITING_FOR_HUMAN').length)

const navItems = computed(() => [
  { label: '审核工作台', path: '/', icon: LayoutDashboard },
  { label: '审核任务', path: '/tasks', icon: ListChecks, badge: reviewCount.value ? String(reviewCount.value) : undefined },
  { label: '财务文件', path: '/files', icon: Files },
  { label: '制度中心', path: '/policies', icon: BookOpenCheck },
  { label: '审计日志', path: '/logs', icon: ScrollText },
])

const pageTitle = computed(() => {
  const names: Record<string, string> = {
    dashboard: '审核工作台',
    tasks: '审核任务',
    'task-detail': '任务详情',
    files: '财务文件',
    logs: '审计日志',
    policies: '制度中心',
    access: '权限管理',
    settings: '系统设置',
  }
  return names[String(route.name)] ?? 'FinAgent'
})

const isActive = (path: string) => {
  if (path === '/') return route.path === '/'
  return route.path.startsWith(path)
}

const logout = async () => {
  authStore.logout()
  await router.push('/login')
}

onMounted(async () => {
  try {
    rawTasks.value = await taskApi.list()
  } catch {
    rawTasks.value = []
  }
})
</script>

<template>
  <div class="console-shell">
    <div v-if="mobileOpen" class="sidebar-scrim" @click="mobileOpen = false"></div>
    <aside class="sidebar" :class="{ 'sidebar--open': mobileOpen }">
      <div class="sidebar__brand">
        <BrandMark light />
        <button class="sidebar__close" aria-label="关闭导航" @click="mobileOpen = false"><X :size="20" /></button>
      </div>

      <nav class="main-nav" aria-label="主导航">
        <p class="nav-label">工作空间</p>
        <RouterLink
          v-for="item in navItems"
          :key="item.path"
          :to="item.path"
          class="nav-item"
          :class="{ 'nav-item--active': isActive(item.path) }"
          @click="mobileOpen = false"
        >
          <component :is="item.icon" :size="19" :stroke-width="1.8" />
          <span>{{ item.label }}</span>
          <small v-if="item.badge">{{ item.badge }}</small>
        </RouterLink>

        <p class="nav-label nav-label--second">系统</p>
        <RouterLink v-if="authStore.hasPermission('admin:user')" class="nav-item" to="/access" @click="mobileOpen = false">
          <ShieldCheck :size="19" :stroke-width="1.8" />
          <span>权限管理</span>
        </RouterLink>
        <RouterLink v-if="authStore.hasPermission('setting:read')" class="nav-item" to="/settings" @click="mobileOpen = false">
          <Settings :size="19" :stroke-width="1.8" />
          <span>系统设置</span>
        </RouterLink>
      </nav>

      <div class="agent-status-card">
        <div class="agent-status-card__head">
          <span><Bot :size="18" /></span>
          <i></i>
        </div>
        <strong>平台会话已验证</strong>
        <p>JWT 身份与 RBAC 权限已载入</p>
        <div><span>组织</span><b>#{{ authStore.user.value?.organizationId ?? '—' }}</b></div>
      </div>

      <button class="sidebar-user sidebar-user--button" @click="logout">
        <span class="avatar">{{ authStore.user.value?.displayName?.slice(0, 1) ?? 'U' }}</span>
        <div>
          <strong>{{ authStore.user.value?.displayName ?? '当前用户' }}</strong>
          <small>{{ authStore.user.value?.roles?.join(' · ') || '已认证用户' }}</small>
        </div>
        <LogOut :size="16" />
      </button>
    </aside>

    <section class="workspace">
      <header class="topbar">
        <div class="topbar__leading">
          <button class="mobile-menu" aria-label="打开导航" @click="mobileOpen = true"><Menu :size="21" /></button>
          <span class="topbar__context">费用报销合规预审</span>
          <span class="topbar__divider">/</span>
          <strong>{{ pageTitle }}</strong>
        </div>
        <div class="topbar__actions">
          <button class="global-search">
            <Search :size="17" />
            <span>搜索任务、文件或报告</span>
            <kbd><Command :size="12" /> K</kbd>
          </button>
          <button class="icon-button" aria-label="帮助"><CircleHelp :size="19" /></button>
          <button class="icon-button notification-button" aria-label="通知"><Bell :size="19" /><i></i></button>
        </div>
      </header>
      <main class="workspace__content">
        <RouterView />
      </main>
    </section>
  </div>
</template>
