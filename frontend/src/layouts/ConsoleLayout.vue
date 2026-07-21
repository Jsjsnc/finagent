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
  Menu,
  ScrollText,
  Search,
  Settings,
  ShieldCheck,
  X,
} from '@lucide/vue'
import { computed, ref } from 'vue'
import { useRoute } from 'vue-router'

import BrandMark from '../components/BrandMark.vue'

const route = useRoute()
const mobileOpen = ref(false)

const navItems = [
  { label: '审核工作台', path: '/', icon: LayoutDashboard },
  { label: '审核任务', path: '/tasks', icon: ListChecks, badge: '2' },
  { label: '财务文件', path: '/files', icon: Files },
  { label: '审计日志', path: '/logs', icon: ScrollText },
]

const pageTitle = computed(() => {
  const names: Record<string, string> = {
    dashboard: '审核工作台',
    tasks: '审核任务',
    'task-detail': '任务详情',
    files: '财务文件',
    logs: '审计日志',
  }
  return names[String(route.name)] ?? 'FinAgent'
})

const isActive = (path: string) => {
  if (path === '/') return route.path === '/'
  return route.path.startsWith(path)
}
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
        <a class="nav-item nav-item--muted" href="#">
          <ShieldCheck :size="19" :stroke-width="1.8" />
          <span>权限管理</span>
        </a>
        <a class="nav-item nav-item--muted" href="#">
          <Settings :size="19" :stroke-width="1.8" />
          <span>系统设置</span>
        </a>
      </nav>

      <div class="agent-status-card">
        <div class="agent-status-card__head">
          <span><Bot :size="18" /></span>
          <i></i>
        </div>
        <strong>Agent 服务在线</strong>
        <p>LangGraph 工作流运行正常</p>
        <div><span>队列延迟</span><b>42 ms</b></div>
      </div>

      <div class="sidebar-user">
        <span class="avatar">陈</span>
        <div>
          <strong>陈思远</strong>
          <small>财务审核员</small>
        </div>
        <ChevronDown :size="16" />
      </div>
    </aside>

    <section class="workspace">
      <header class="topbar">
        <div class="topbar__leading">
          <button class="mobile-menu" aria-label="打开导航" @click="mobileOpen = true"><Menu :size="21" /></button>
          <span class="topbar__context">财务智能审核</span>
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
