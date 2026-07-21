<script setup lang="ts">
import { CalendarDays, ChevronDown, Download, Filter, Plus, Search, SlidersHorizontal } from '@lucide/vue'
import { computed, ref } from 'vue'

import PageHeader from '../components/PageHeader.vue'
import TaskTable from '../components/TaskTable.vue'
import { tasks } from '../data/demo'

const activeFilter = ref('全部任务')
const query = ref('')
const filters = ['全部任务', '执行中', '等待复核', '已完成', '执行失败']

const filteredTasks = computed(() => {
  return tasks.filter((task) => {
    const matchesQuery = `${task.name}${task.code}${task.fileName}`.toLowerCase().includes(query.value.toLowerCase())
    const matchesStatus =
      activeFilter.value === '全部任务' ||
      (activeFilter.value === '执行中' && !['COMPLETED', 'FAILED', 'WAITING_FOR_HUMAN'].includes(task.state)) ||
      (activeFilter.value === '等待复核' && task.state === 'WAITING_FOR_HUMAN') ||
      (activeFilter.value === '已完成' && task.state === 'COMPLETED') ||
      (activeFilter.value === '执行失败' && task.state === 'FAILED')
    return matchesQuery && matchesStatus
  })
})
</script>

<template>
  <div class="page tasks-page">
    <PageHeader title="审核任务" description="查看、筛选并跟踪所有财务数据审核任务。">
      <template #actions>
        <button class="button button--secondary"><Download :size="17" />导出记录</button>
        <button class="button button--primary"><Plus :size="17" />新建审核任务</button>
      </template>
    </PageHeader>

    <section class="panel list-panel">
      <div class="segmented-tabs" role="tablist">
        <button
          v-for="filter in filters"
          :key="filter"
          :class="{ active: activeFilter === filter }"
          @click="activeFilter = filter"
        >
          {{ filter }}
          <span v-if="filter === '等待复核'">2</span>
        </button>
      </div>

      <div class="list-toolbar">
        <label class="input-with-icon task-search">
          <Search :size="17" />
          <input v-model="query" type="search" placeholder="搜索任务名称、编号或文件" />
        </label>
        <div class="list-toolbar__filters">
          <button class="filter-button"><Filter :size="16" />风险等级<ChevronDown :size="14" /></button>
          <button class="filter-button"><CalendarDays :size="16" />更新时间<ChevronDown :size="14" /></button>
          <button class="filter-button filter-button--icon" aria-label="筛选设置"><SlidersHorizontal :size="17" /></button>
        </div>
      </div>

      <TaskTable :tasks="filteredTasks" />
      <div class="pagination-bar">
        <span>共 {{ filteredTasks.length }} 项任务</span>
        <div><button disabled>上一页</button><button class="active">1</button><button>下一页</button></div>
      </div>
    </section>
  </div>
</template>
