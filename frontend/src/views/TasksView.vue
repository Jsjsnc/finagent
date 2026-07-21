<script setup lang="ts">
import { CalendarDays, ChevronDown, Download, FileSpreadsheet, Filter, LoaderCircle, Plus, Search, SlidersHorizontal, X } from '@lucide/vue'
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'

import { fileApi, taskApi } from '../api'
import { ApiClientError } from '../api/http'
import type { AuditTaskSummaryDto, FileDetailDto, FileSummaryDto } from '../api/types'
import PageHeader from '../components/PageHeader.vue'
import TaskTable from '../components/TaskTable.vue'
import { authStore } from '../stores/auth'
import { toAuditTask } from '../utils/presentation'

const router = useRouter()
const activeFilter = ref('全部任务')
const query = ref('')
const loading = ref(true)
const errorMessage = ref('')
const rawTasks = ref<AuditTaskSummaryDto[]>([])
const createVisible = ref(false)
const createLoading = ref(false)
const createError = ref('')
const taskName = ref('')
const availableFiles = ref<FileSummaryDto[]>([])
const selectedFileId = ref<number | null>(null)
const selectedFile = ref<FileDetailDto | null>(null)
const filters = ['全部任务', '执行中', '等待复核', '已完成', '执行失败']
const tasks = computed(() => rawTasks.value.map((task) => toAuditTask(task)))
const reviewCount = computed(() => tasks.value.filter((task) => task.state === 'WAITING_FOR_HUMAN').length)

const filteredTasks = computed(() => {
  return tasks.value.filter((task) => {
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

const latestVersion = computed(() => selectedFile.value?.versions.find(
  (version) => version.versionNumber === selectedFile.value?.file.latestVersion,
) || selectedFile.value?.versions.at(-1))

async function loadTasks() {
  loading.value = true
  errorMessage.value = ''
  try {
    rawTasks.value = await taskApi.list()
  } catch (error) {
    errorMessage.value = error instanceof ApiClientError ? error.message : '审核任务加载失败'
  } finally {
    loading.value = false
  }
}

async function openCreate() {
  createVisible.value = true
  createError.value = ''
  try {
    availableFiles.value = await fileApi.list()
    if (availableFiles.value.length > 0) selectedFileId.value = availableFiles.value[0].id
  } catch (error) {
    createError.value = error instanceof ApiClientError ? error.message : '文件列表加载失败'
  }
}

watch(selectedFileId, async (fileId) => {
  selectedFile.value = null
  if (!fileId) return
  try {
    selectedFile.value = await fileApi.get(fileId)
  } catch (error) {
    createError.value = error instanceof ApiClientError ? error.message : '文件版本加载失败'
  }
})

async function createTask() {
  if (!latestVersion.value || !taskName.value.trim()) {
    createError.value = '请选择文件并填写任务名称'
    return
  }
  createLoading.value = true
  createError.value = ''
  try {
    const created = await taskApi.create(latestVersion.value.id, taskName.value.trim())
    createVisible.value = false
    await router.push(`/tasks/${created.task.id}`)
  } catch (error) {
    createError.value = error instanceof ApiClientError ? error.message : '审核任务创建失败'
  } finally {
    createLoading.value = false
  }
}

onMounted(loadTasks)
</script>

<template>
  <div class="page tasks-page">
    <PageHeader title="审核任务" description="查看、筛选并跟踪所有财务数据审核任务。">
      <template #actions>
        <button class="button button--secondary"><Download :size="17" />导出记录</button>
        <button v-if="authStore.hasPermission('audit:create')" class="button button--primary" @click="openCreate"><Plus :size="17" />新建审核任务</button>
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
          <span v-if="filter === '等待复核'">{{ reviewCount }}</span>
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

      <div v-if="loading" class="content-state"><LoaderCircle class="spin" :size="22" /><span>正在加载审核任务…</span></div>
      <div v-else-if="errorMessage" class="content-state content-state--error"><span>{{ errorMessage }}</span><button class="text-button" @click="loadTasks">重新加载</button></div>
      <TaskTable v-else-if="filteredTasks.length" :tasks="filteredTasks" />
      <div v-else class="content-state"><span>没有符合当前条件的审核任务</span></div>
      <div class="pagination-bar">
        <span>共 {{ filteredTasks.length }} 项任务</span>
        <div><button disabled>上一页</button><button class="active">1</button><button>下一页</button></div>
      </div>
    </section>

    <Teleport to="body">
      <Transition name="modal-fade">
        <div v-if="createVisible" class="modal-backdrop" @click.self="createVisible = false">
          <section class="review-modal compact-modal" role="dialog" aria-modal="true" aria-labelledby="create-task-title">
            <header><div><span class="modal-icon modal-icon--teal"><Plus :size="20" /></span><div><p>NEW AUDIT</p><h2 id="create-task-title">创建审核任务</h2></div></div><button class="icon-button" @click="createVisible = false"><X :size="19" /></button></header>
            <div class="modal-form-body">
              <label class="field-label"><span>任务名称</span><input v-model="taskName" placeholder="例如：7 月费用报销例行审核" maxlength="255" /></label>
              <label class="field-label"><span>审核文件</span><select v-model="selectedFileId"><option v-for="file in availableFiles" :key="file.id" :value="file.id">{{ file.originalName }} · v{{ file.latestVersion }}</option></select></label>
              <div v-if="latestVersion" class="selected-file-card"><FileSpreadsheet :size="20" /><div><strong>{{ latestVersion.originalName }}</strong><small>不可变版本 v{{ latestVersion.versionNumber }} · SHA-256 {{ latestVersion.sha256.slice(0, 12) }}…</small></div></div>
              <p v-if="createError" class="form-error">{{ createError }}</p>
            </div>
            <footer><button class="button button--secondary" @click="createVisible = false">取消</button><button class="button button--primary" :disabled="createLoading" @click="createTask"><LoaderCircle v-if="createLoading" class="spin" :size="16" />创建任务</button></footer>
          </section>
        </div>
      </Transition>
    </Teleport>
  </div>
</template>
