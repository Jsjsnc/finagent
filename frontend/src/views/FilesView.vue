<script setup lang="ts">
import { CheckCircle2, ChevronDown, CloudUpload, FileSpreadsheet, History, LoaderCircle, Plus, RefreshCw, Search, UploadCloud, XCircle } from '@lucide/vue'
import { computed, onMounted, ref } from 'vue'

import { fileApi } from '../api'
import { ApiClientError } from '../api/http'
import type { FileSummaryDto, FileUploadAttemptDto } from '../api/types'
import PageHeader from '../components/PageHeader.vue'
import { authStore } from '../stores/auth'
import { formatBytes, formatDateTime } from '../utils/presentation'

const uploadVisible = ref(false)
const attemptsVisible = ref(false)
const loading = ref(true)
const uploading = ref(false)
const errorMessage = ref('')
const uploadMessage = ref('')
const rawFiles = ref<FileSummaryDto[]>([])
const attempts = ref<FileUploadAttemptDto[]>([])
const fileInput = ref<HTMLInputElement | null>(null)
const versionTarget = ref<FileSummaryDto | null>(null)

const failedAttempts = computed(() => attempts.value.filter((attempt) => attempt.status !== 'SUCCEEDED').length)
const versionCount = computed(() => rawFiles.value.reduce((sum, file) => sum + file.latestVersion, 0))

async function loadData() {
  loading.value = true
  errorMessage.value = ''
  try {
    const [files, uploadAttempts] = await Promise.all([fileApi.list(), fileApi.attempts()])
    rawFiles.value = files
    attempts.value = uploadAttempts
  } catch (error) {
    errorMessage.value = error instanceof ApiClientError ? error.message : '财务文件加载失败'
  } finally {
    loading.value = false
  }
}

function chooseFile(target?: FileSummaryDto) {
  versionTarget.value = target || null
  fileInput.value?.click()
}

async function handleFile(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file) return
  uploading.value = true
  uploadMessage.value = ''
  errorMessage.value = ''
  try {
    const response = await fileApi.upload(file, versionTarget.value?.id)
    uploadMessage.value = `${response.originalName} 已保存为不可变版本 v${response.versionNumber}`
    uploadVisible.value = false
    await loadData()
  } catch (error) {
    errorMessage.value = error instanceof ApiClientError ? error.message : '文件上传失败'
  } finally {
    uploading.value = false
    input.value = ''
    versionTarget.value = null
  }
}

onMounted(loadData)
</script>

<template>
  <div class="page files-page">
    <PageHeader title="财务文件" description="集中管理审核源文件、不可变版本及历史上传记录。">
      <template #actions>
        <button class="button button--secondary" @click="attemptsVisible = !attemptsVisible"><History :size="17" />上传记录</button>
        <button v-if="authStore.hasPermission('file:upload')" class="button button--primary" @click="uploadVisible = !uploadVisible"><Plus :size="17" />上传财务文件</button>
      </template>
    </PageHeader>

    <Transition name="slide-fade">
      <section v-if="uploadVisible" class="upload-panel">
        <div class="upload-zone" @click="chooseFile()">
          <span><CloudUpload :size="25" /></span>
          <div><strong>拖拽 Excel 文件到这里，或点击选择文件</strong><p>支持 .xlsx / .xls，单个文件不超过 20 MB；源文件将以只读版本保存。</p></div>
          <button class="button button--secondary" :disabled="uploading" @click.stop="chooseFile()"><LoaderCircle v-if="uploading" class="spin" :size="16" />选择文件</button>
        </div>
      </section>
    </Transition>

    <input ref="fileInput" class="visually-hidden" type="file" accept=".xlsx,.xls,.csv" @change="handleFile" />
    <div v-if="uploadMessage" class="inline-success"><CheckCircle2 :size="16" />{{ uploadMessage }}</div>
    <div v-if="errorMessage" class="inline-error"><XCircle :size="16" />{{ errorMessage }}<button @click="loadData">重新加载</button></div>

    <Transition name="slide-fade">
      <section v-if="attemptsVisible" class="panel upload-attempts-panel">
        <div class="panel__header"><div><p class="panel-kicker">UPLOAD HISTORY</p><h3>最近上传记录</h3></div><button class="icon-button icon-button--table" @click="loadData"><RefreshCw :size="16" /></button></div>
        <div v-if="attempts.length" class="attempt-list"><div v-for="attempt in attempts.slice(0, 6)" :key="attempt.id"><span :class="attempt.status === 'SUCCEEDED' ? 'attempt-success' : 'attempt-failed'">{{ attempt.status === 'SUCCEEDED' ? '成功' : '失败' }}</span><strong>{{ attempt.originalName }}</strong><small>{{ formatBytes(attempt.reportedSizeBytes) }} · {{ formatDateTime(attempt.startedAt) }}</small><em v-if="attempt.errorMessage">{{ attempt.errorMessage }}</em></div></div>
        <div v-else class="content-state">暂无上传记录</div>
      </section>
    </Transition>

    <section class="file-stat-grid">
      <article><span class="file-stat-icon"><FileSpreadsheet :size="21" /></span><div><p>文件总数</p><strong>{{ rawFiles.length }}</strong><small>共 {{ versionCount }} 个不可变版本</small></div></article>
      <article><span class="file-stat-icon file-stat-icon--teal"><UploadCloud :size="21" /></span><div><p>成功上传</p><strong>{{ attempts.length - failedAttempts }}</strong><small>保留 SHA-256 与版本记录</small></div></article>
      <article><span class="file-stat-icon file-stat-icon--amber"><History :size="21" /></span><div><p>失败记录</p><strong>{{ failedAttempts }}</strong><small>可在上传记录中追溯原因</small></div></article>
    </section>

    <section class="panel list-panel files-list-panel">
      <div class="panel__header panel__header--file">
        <div><p class="panel-kicker">SOURCE ASSETS</p><h3>文件与版本</h3></div>
        <div class="file-toolbar">
          <label class="input-with-icon"><Search :size="17" /><input type="search" placeholder="搜索文件" /></label>
          <button class="filter-button">全部部门<ChevronDown :size="14" /></button>
        </div>
      </div>
      <div v-if="loading" class="content-state"><LoaderCircle class="spin" :size="22" /><span>正在加载财务文件…</span></div>
      <div v-else-if="!rawFiles.length" class="content-state">暂无财务文件，请先上传审核源文件</div>
      <div v-else class="table-wrap">
        <table class="data-table file-table">
          <thead><tr><th>文件</th><th>最新版本</th><th>状态</th><th>版本详情</th><th>上传人</th><th>更新时间</th><th class="align-right">操作</th></tr></thead>
          <tbody>
            <tr v-for="file in rawFiles" :key="file.id">
              <td>
                <div class="file-cell">
                  <span class="excel-icon">X</span>
                  <div><strong>{{ file.originalName }}</strong><small>FILE-{{ String(file.id).padStart(6, '0') }}</small></div>
                </div>
              </td>
              <td><span class="version-chip">v{{ file.latestVersion }}</span><small class="version-count">{{ file.latestVersion }} 个版本</small></td>
              <td><span class="result-badge result-badge--success"><CheckCircle2 :size="14" />{{ file.status }}</span></td>
              <td class="muted">详情可查看</td>
              <td><span class="table-person">{{ String(file.ownerUserId).slice(-1) }}</span>用户 #{{ file.ownerUserId }}</td>
              <td class="muted">{{ formatDateTime(file.updatedAt) }}</td>
              <td class="align-right"><button v-if="authStore.hasPermission('file:upload')" class="text-button table-action" @click="chooseFile(file)">上传新版本</button></td>
            </tr>
          </tbody>
        </table>
      </div>
      <div class="pagination-bar"><span>共 {{ rawFiles.length }} 个文件</span><div><button disabled>上一页</button><button class="active">1</button><button disabled>下一页</button></div></div>
    </section>
  </div>
</template>
