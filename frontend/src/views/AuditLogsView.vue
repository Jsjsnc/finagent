<script setup lang="ts">
import { CheckCircle2, ChevronDown, Copy, Download, LoaderCircle, Search, XCircle } from '@lucide/vue'
import { computed, onMounted, ref } from 'vue'

import { logApi } from '../api'
import { ApiClientError } from '../api/http'
import type { OperationLogDto } from '../api/types'
import PageHeader from '../components/PageHeader.vue'
import { toOperationLog } from '../utils/presentation'

const loading = ref(true)
const errorMessage = ref('')
const rawLogs = ref<OperationLogDto[]>([])
const operationLogs = computed(() => rawLogs.value.map(toOperationLog))

async function loadLogs() {
  loading.value = true
  errorMessage.value = ''
  try {
    rawLogs.value = await logApi.list()
  } catch (error) {
    errorMessage.value = error instanceof ApiClientError ? error.message : '审计日志加载失败'
  } finally {
    loading.value = false
  }
}

onMounted(loadLogs)
</script>

<template>
  <div class="page logs-page">
    <PageHeader title="审计日志" description="记录关键业务操作、Agent 执行与失败现场，支持全链路追踪。">
      <template #actions><button class="button button--secondary"><Download :size="17" />导出日志</button></template>
    </PageHeader>

    <section class="log-integrity-banner">
      <span><CheckCircle2 :size="21" /></span>
      <div><strong>操作记录已载入</strong><p>{{ rawLogs.length }} 条日志来自 Java 业务服务，可通过 Correlation ID 追踪跨服务请求</p></div>
      <small>TRACEABLE EVENTS</small>
    </section>

    <section class="panel list-panel">
      <div class="list-toolbar">
        <label class="input-with-icon log-search"><Search :size="17" /><input type="search" placeholder="搜索操作者、资源编号或 Correlation ID" /></label>
        <div class="list-toolbar__filters"><button class="filter-button">全部操作类型<ChevronDown :size="14" /></button><button class="filter-button">全部结果<ChevronDown :size="14" /></button></div>
      </div>
      <div v-if="loading" class="content-state"><LoaderCircle class="spin" :size="22" />正在加载审计日志…</div>
      <div v-else-if="errorMessage" class="content-state content-state--error"><span>{{ errorMessage }}</span><button class="text-button" @click="loadLogs">重新加载</button></div>
      <div v-else-if="operationLogs.length" class="table-wrap">
        <table class="data-table log-table">
          <thead><tr><th>时间</th><th>操作者</th><th>操作</th><th>资源</th><th>结果</th><th>Correlation ID</th><th>来源</th></tr></thead>
          <tbody>
            <tr v-for="log in operationLogs" :key="log.id">
              <td class="muted log-time">{{ log.time }}</td>
              <td><strong>{{ log.actor }}</strong></td>
              <td>{{ log.action }}</td>
              <td><div class="log-resource"><span>{{ log.resource }}</span><small>{{ log.resourceId }}</small></div></td>
              <td>
                <span class="result-badge" :class="`result-badge--${log.result.toLowerCase()}`">
                  <CheckCircle2 v-if="log.result === 'SUCCESS'" :size="14" />
                  <XCircle v-else :size="14" />
                  {{ log.result === 'SUCCESS' ? '成功' : '失败' }}
                </span>
              </td>
              <td><button class="correlation-id">{{ log.correlationId }}<Copy :size="13" /></button></td>
              <td class="muted">{{ log.ip }}</td>
            </tr>
          </tbody>
        </table>
      </div>
      <div v-else class="content-state">暂无操作日志</div>
      <div class="pagination-bar"><span>共 {{ operationLogs.length }} 条日志</span><div><button disabled>上一页</button><button class="active">1</button><button disabled>下一页</button></div></div>
    </section>
  </div>
</template>
