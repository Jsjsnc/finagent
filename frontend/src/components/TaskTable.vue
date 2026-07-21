<script setup lang="ts">
import { ArrowUpRight, MoreHorizontal } from '@lucide/vue'

import type { AuditTask } from '../types/domain'
import RiskBadge from './RiskBadge.vue'
import StateBadge from './StateBadge.vue'

defineProps<{ tasks: AuditTask[]; compact?: boolean }>()
</script>

<template>
  <div class="table-wrap">
    <table class="data-table task-table">
      <thead>
        <tr>
          <th>审核任务</th>
          <th>风险等级</th>
          <th>当前状态</th>
          <th>异常</th>
          <th>负责人</th>
          <th>更新时间</th>
          <th class="align-right">操作</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="task in tasks" :key="task.id">
          <td>
            <RouterLink :to="`/tasks/${task.id}`" class="task-cell">
              <span class="task-cell__name">{{ task.name }}</span>
              <span class="task-cell__meta">{{ task.code }} · {{ task.department }}</span>
            </RouterLink>
          </td>
          <td><RiskBadge :level="task.risk" dot /></td>
          <td><StateBadge :state="task.state" /></td>
          <td>
            <strong :class="{ 'text-danger': (task.anomalyCount ?? 0) > 4 }">{{ task.anomalyCount ?? '—' }}</strong>
            <span v-if="task.anomalyCount !== null" class="muted"> 项</span>
          </td>
          <td><span class="table-person">{{ task.owner.slice(0, 1) }}</span>{{ task.owner }}</td>
          <td class="muted">{{ task.updatedAt }}</td>
          <td class="align-right">
            <RouterLink :to="`/tasks/${task.id}`" class="icon-button icon-button--table" aria-label="查看任务">
              <ArrowUpRight :size="17" />
            </RouterLink>
            <button class="icon-button icon-button--table" aria-label="更多操作">
              <MoreHorizontal :size="18" />
            </button>
          </td>
        </tr>
      </tbody>
    </table>
  </div>
</template>
