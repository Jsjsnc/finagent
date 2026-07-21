<script setup lang="ts">
import { CheckCircle2, ChevronDown, Copy, Download, Search, XCircle } from '@lucide/vue'

import PageHeader from '../components/PageHeader.vue'
import { operationLogs } from '../data/demo'
</script>

<template>
  <div class="page logs-page">
    <PageHeader title="审计日志" description="记录关键业务操作、Agent 执行与失败现场，支持全链路追踪。">
      <template #actions><button class="button button--secondary"><Download :size="17" />导出日志</button></template>
    </PageHeader>

    <section class="log-integrity-banner">
      <span><CheckCircle2 :size="21" /></span>
      <div><strong>审计链路完整</strong><p>最近一次完整性校验：今天 14:35 · 108 条操作记录均可追溯</p></div>
      <small>INTEGRITY VERIFIED</small>
    </section>

    <section class="panel list-panel">
      <div class="list-toolbar">
        <label class="input-with-icon log-search"><Search :size="17" /><input type="search" placeholder="搜索操作者、资源编号或 Correlation ID" /></label>
        <div class="list-toolbar__filters"><button class="filter-button">全部操作类型<ChevronDown :size="14" /></button><button class="filter-button">全部结果<ChevronDown :size="14" /></button></div>
      </div>
      <div class="table-wrap">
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
      <div class="pagination-bar"><span>共 108 条日志</span><div><button disabled>上一页</button><button class="active">1</button><button>2</button><button>3</button><button>下一页</button></div></div>
    </section>
  </div>
</template>
