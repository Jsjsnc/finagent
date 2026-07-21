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
  Plus,
  ShieldAlert,
  Sparkles,
} from '@lucide/vue'

import MetricCard from '../components/MetricCard.vue'
import PageHeader from '../components/PageHeader.vue'
import RiskBadge from '../components/RiskBadge.vue'
import TaskTable from '../components/TaskTable.vue'
import { tasks } from '../data/demo'
</script>

<template>
  <div class="page dashboard-page">
    <PageHeader
      eyebrow="Monday · July 21"
      title="下午好，陈思远"
      description="这里是今日财务审核概览，2 项任务需要你的关注。"
    >
      <template #actions>
        <RouterLink to="/files" class="button button--secondary"><FileUp :size="17" />上传文件</RouterLink>
        <RouterLink to="/tasks" class="button button--primary"><Plus :size="17" />新建审核</RouterLink>
      </template>
    </PageHeader>

    <section class="metric-grid">
      <MetricCard label="本月审核任务" value="38" detail="已完成 31 项" trend="+12.5%" :icon="ListChecks" tone="teal" />
      <MetricCard label="待人工复核" value="02" detail="1 项已等待超过 2 小时" :icon="Clock3" tone="amber" />
      <MetricCard label="识别异常" value="47" detail="高风险异常 9 项" trend="+6.8%" :icon="ShieldAlert" tone="blue" />
      <MetricCard label="自动完成率" value="81.6%" detail="较上月提升 4.2%" trend="↑ 4.2%" :icon="Activity" tone="slate" />
    </section>

    <section class="dashboard-focus-grid">
      <article class="review-focus-card">
        <div class="review-focus-card__glow"></div>
        <div class="review-focus-card__head">
          <span class="ai-kicker"><Sparkles :size="15" /> HUMAN IN THE LOOP</span>
          <RiskBadge level="HIGH" dot />
        </div>
        <div class="review-focus-card__body">
          <p>需要人工复核</p>
          <h2>华东区 6 月费用报销专项审核</h2>
          <div class="focus-stats">
            <div><span>涉及金额</span><strong>¥ 1,284,630.50</strong></div>
            <div><span>异常项目</span><strong>7 项</strong></div>
            <div><span>Agent 进度</span><strong>7 / 8 工具</strong></div>
          </div>
        </div>
        <div class="review-focus-card__footer">
          <div class="focus-path">
            <span class="focus-path__done"><CircleCheckBig :size="15" /></span>
            <i></i>
            <span class="focus-path__done"><CircleCheckBig :size="15" /></span>
            <i></i>
            <span class="focus-path__active">人工复核</span>
            <i></i>
            <span>生成报告</span>
          </div>
          <RouterLink to="/tasks/3" class="button button--light">进入复核 <ArrowRight :size="17" /></RouterLink>
        </div>
      </article>

      <article class="panel workload-panel">
        <div class="panel__header">
          <div><p class="panel-kicker">WORKLOAD</p><h3>审核状态分布</h3></div>
          <button class="text-button">近 30 天 <ChevronRight :size="15" /></button>
        </div>
        <div class="donut-layout">
          <div class="donut" aria-label="审核完成率 81.6%">
            <div><strong>81.6%</strong><span>自动完成率</span></div>
          </div>
          <div class="donut-legend">
            <div><i class="legend-dot legend-dot--teal"></i><span>已完成</span><strong>31</strong></div>
            <div><i class="legend-dot legend-dot--amber"></i><span>待复核</span><strong>2</strong></div>
            <div><i class="legend-dot legend-dot--blue"></i><span>执行中</span><strong>4</strong></div>
            <div><i class="legend-dot legend-dot--gray"></i><span>失败</span><strong>1</strong></div>
          </div>
        </div>
        <div class="agent-note">
          <span><Bot :size="17" /></span>
          <p><strong>Agent 洞察</strong> 本月自动完成率较上月提升，主要来自低风险任务直通策略。</p>
        </div>
      </article>
    </section>

    <section class="panel recent-tasks-panel">
      <div class="panel__header panel__header--table">
        <div><p class="panel-kicker">RECENT ACTIVITY</p><h3>最近审核任务</h3></div>
        <RouterLink to="/tasks" class="text-button">查看全部 <ArrowRight :size="16" /></RouterLink>
      </div>
      <TaskTable :tasks="tasks.slice(0, 5)" compact />
    </section>
  </div>
</template>
