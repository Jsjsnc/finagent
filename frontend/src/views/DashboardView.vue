<script setup lang="ts">
import {
  Activity,
  ArrowRight,
  Bot,
  ChevronRight,
  CircleCheckBig,
  Clock3,
  FileUp,
  ListChecks,
  LoaderCircle,
  Plus,
  ShieldAlert,
  Sparkles,
} from '@lucide/vue'
import { computed, onMounted, ref } from 'vue'

import { taskApi } from '../api'
import { ApiClientError } from '../api/http'
import type { AuditTaskSummaryDto } from '../api/types'
import MetricCard from '../components/MetricCard.vue'
import PageHeader from '../components/PageHeader.vue'
import RiskBadge from '../components/RiskBadge.vue'
import TaskTable from '../components/TaskTable.vue'
import { stateLabels } from '../data/demo'
import { authStore } from '../stores/auth'
import { toAuditTask } from '../utils/presentation'

const loading = ref(true)
const errorMessage = ref('')
const rawTasks = ref<AuditTaskSummaryDto[]>([])
const tasks = computed(() => rawTasks.value.map((task) => toAuditTask(task)))
const completedCount = computed(() => tasks.value.filter((task) => task.state === 'COMPLETED').length)
const reviewCount = computed(() => tasks.value.filter((task) => task.state === 'WAITING_FOR_HUMAN').length)
const runningCount = computed(() => tasks.value.filter((task) => !['COMPLETED', 'FAILED', 'CANCELLED', 'WAITING_FOR_HUMAN'].includes(task.state)).length)
const failedCount = computed(() => tasks.value.filter((task) => task.state === 'FAILED').length)
const highRiskCount = computed(() => tasks.value.filter((task) => task.risk === 'HIGH').length)
const completionRate = computed(() => tasks.value.length ? (completedCount.value / tasks.value.length) * 100 : 0)
const focusTask = computed(() => tasks.value.find((task) => task.state === 'WAITING_FOR_HUMAN') || tasks.value[0])
const dateLabel = new Intl.DateTimeFormat('zh-CN', { year: 'numeric', month: 'long', day: 'numeric', weekday: 'long' }).format(new Date())

async function loadDashboard() {
  loading.value = true
  errorMessage.value = ''
  try {
    rawTasks.value = await taskApi.list()
  } catch (error) {
    errorMessage.value = error instanceof ApiClientError ? error.message : '工作台数据加载失败'
  } finally {
    loading.value = false
  }
}

onMounted(loadDashboard)
</script>

<template>
  <div class="page dashboard-page">
    <PageHeader
      :eyebrow="dateLabel"
      :title="`你好，${authStore.user.value?.displayName ?? '审核员'}`"
      :description="`这里展示当前组织的真实审核任务，${reviewCount} 项需要人工关注。`"
    >
      <template #actions>
        <RouterLink to="/files" class="button button--secondary"><FileUp :size="17" />上传文件</RouterLink>
        <RouterLink to="/tasks" class="button button--primary"><Plus :size="17" />新建审核</RouterLink>
      </template>
    </PageHeader>

    <section class="metric-grid">
      <MetricCard label="审核任务总数" :value="String(tasks.length)" :detail="`已完成 ${completedCount} 项`" :icon="ListChecks" tone="teal" />
      <MetricCard label="待人工复核" :value="String(reviewCount).padStart(2, '0')" detail="高风险任务必须由人工决定" :icon="Clock3" tone="amber" />
      <MetricCard label="高风险任务" :value="String(highRiskCount)" detail="来自 Agent 实际风险判定" :icon="ShieldAlert" tone="blue" />
      <MetricCard label="任务完成率" :value="`${completionRate.toFixed(1)}%`" detail="按当前组织全部任务计算" :icon="Activity" tone="slate" />
    </section>

    <div v-if="loading" class="content-state dashboard-state"><LoaderCircle class="spin" :size="22" />正在加载工作台…</div>
    <div v-else-if="errorMessage" class="content-state content-state--error dashboard-state"><span>{{ errorMessage }}</span><button class="text-button" @click="loadDashboard">重新加载</button></div>

    <section v-if="!loading && !errorMessage && focusTask" class="dashboard-focus-grid">
      <article class="review-focus-card">
        <div class="review-focus-card__glow"></div>
        <div class="review-focus-card__head">
          <span class="ai-kicker"><Sparkles :size="15" />{{ focusTask.state === 'WAITING_FOR_HUMAN' ? 'HUMAN IN THE LOOP' : 'LATEST AUDIT TASK' }}</span>
          <RiskBadge :level="focusTask.risk" dot />
        </div>
        <div class="review-focus-card__body">
          <p>{{ focusTask.state === 'WAITING_FOR_HUMAN' ? '需要人工复核' : '最近更新任务' }}</p>
          <h2>{{ focusTask.name }}</h2>
          <div class="focus-stats">
            <div><span>源文件</span><strong>{{ focusTask.fileName }}</strong></div>
            <div><span>风险等级</span><strong>{{ focusTask.risk ? `${focusTask.risk}` : '待判定' }}</strong></div>
            <div><span>业务进度</span><strong>{{ focusTask.progress }}%</strong></div>
          </div>
        </div>
        <div class="review-focus-card__footer">
          <div class="focus-path"><span class="focus-path__active">当前状态 · {{ stateLabels[focusTask.state] }}</span><i></i><span>版本 v{{ focusTask.fileVersion }}</span></div>
          <RouterLink :to="`/tasks/${focusTask.id}`" class="button button--light">查看任务 <ArrowRight :size="17" /></RouterLink>
        </div>
      </article>

      <article class="panel workload-panel">
        <div class="panel__header">
          <div><p class="panel-kicker">WORKLOAD</p><h3>审核状态分布</h3></div>
          <button class="text-button">近 30 天 <ChevronRight :size="15" /></button>
        </div>
        <div class="donut-layout">
          <div class="donut" :style="{ background: `conic-gradient(var(--teal-500) 0 ${completionRate}%, #dfe5e9 ${completionRate}% 100%)` }" :aria-label="`任务完成率 ${completionRate.toFixed(1)}%`">
            <div><strong>{{ completionRate.toFixed(1) }}%</strong><span>任务完成率</span></div>
          </div>
          <div class="donut-legend">
            <div><i class="legend-dot legend-dot--teal"></i><span>已完成</span><strong>{{ completedCount }}</strong></div>
            <div><i class="legend-dot legend-dot--amber"></i><span>待复核</span><strong>{{ reviewCount }}</strong></div>
            <div><i class="legend-dot legend-dot--blue"></i><span>执行中</span><strong>{{ runningCount }}</strong></div>
            <div><i class="legend-dot legend-dot--gray"></i><span>失败</span><strong>{{ failedCount }}</strong></div>
          </div>
        </div>
        <div class="agent-note">
          <span><Bot :size="17" /></span>
          <p><strong>数据说明</strong> 当前统计直接来自 Java 业务服务，不包含预设完成率或模拟增长指标。</p>
        </div>
      </article>
    </section>

    <section v-if="!loading && !errorMessage" class="panel recent-tasks-panel">
      <div class="panel__header panel__header--table">
        <div><p class="panel-kicker">RECENT ACTIVITY</p><h3>最近审核任务</h3></div>
        <RouterLink to="/tasks" class="text-button">查看全部 <ArrowRight :size="16" /></RouterLink>
      </div>
      <TaskTable v-if="tasks.length" :tasks="tasks.slice(0, 5)" compact />
      <div v-else class="content-state">暂无审核任务，请先上传文件并创建任务</div>
    </section>
  </div>
</template>
