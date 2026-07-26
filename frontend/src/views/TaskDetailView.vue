<script setup lang="ts">
import {
  AlertTriangle,
  ArrowLeft,
  ArrowRight,
  Bot,
  Check,
  CheckCircle2,
  ChevronDown,
  Circle,
  Clock3,
  Copy,
  Database,
  Download,
  ExternalLink,
  FileCheck2,
  FileSpreadsheet,
  FileText,
  Fingerprint,
  Info,
  LoaderCircle,
  MessageSquareText,
  Play,
  Printer,
  RotateCcw,
  SearchCheck,
  ShieldAlert,
  Sparkles,
  UserRoundCheck,
  X,
  XCircle,
} from '@lucide/vue'
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'

import { executionApi, fileApi, reportApi, reviewApi, taskApi } from '../api'
import { ApiClientError } from '../api/http'
import type { AgentExecutionDto, AgentFindingDto, AgentReviewContextDto, AgentToolCallDto, AuditReportDto, AuditTaskDetailDto } from '../api/types'
import RiskBadge from '../components/RiskBadge.vue'
import StateBadge from '../components/StateBadge.vue'
import { authStore } from '../stores/auth'
import type { AuditTask, Evidence, ToolRun } from '../types/domain'
import {
  buildAuditLifecycle,
  formatDateTime,
  formatTime,
  shouldPollAgentExecution,
  toAuditTask,
} from '../utils/presentation'

const route = useRoute()
const activeTab = ref<'review' | 'trajectory' | 'evidence' | 'report'>('trajectory')
const reviewComment = ref('')
const reviewDecisions = ref<Record<string, 'CONFIRMED' | 'FALSE_POSITIVE'>>({})
const selectedFindingId = ref<string | null>(null)
const anomalyRowsOnly = ref(true)
const undecidedOnly = ref(false)
const reviewSubmitted = ref(false)
const resumePolling = ref(false)
const loading = ref(true)
const actionLoading = ref(false)
const errorMessage = ref('')
const detail = ref<AuditTaskDetailDto | null>(null)
const execution = ref<AgentExecutionDto | null>(null)
const report = ref<AuditReportDto | null>(null)
const rawToolCalls = ref<AgentToolCallDto[]>([])
const reviewContext = ref<AgentReviewContextDto | null>(null)
let pollTimer: number | undefined

const taskId = computed(() => Number(route.params.id))
const emptyTask: AuditTask = {
  id: 0,
  code: 'TASK-000000',
  name: '',
  fileName: '',
  fileVersion: 0,
  department: '',
  period: '',
  state: 'UPLOADED',
  risk: null,
  anomalyCount: null,
  amount: '—',
  owner: '',
  updatedAt: '',
  progress: 0,
}
const task = computed(() => detail.value ? toAuditTask(detail.value.task, report.value) : emptyTask)

const steps = computed(() => {
  if (!detail.value) return []
  return buildAuditLifecycle(
    detail.value.task.currentState,
    detail.value.stateHistory,
    execution.value?.riskLevel || detail.value.task.riskLevel,
  ).map((step) => ({
    ...step,
    time: step.reachedAt ? formatTime(step.reachedAt) : step.status === 'active' ? '当前状态' : '—',
  }))
})

const toolDefinitions: Record<string, { label: string; description: string }> = {
  parse_excel: { label: '解析 Excel', description: '识别工作表、表头与财务数据记录' },
  validate_schema: { label: '字段校验', description: '按照费用数据契约校验必填字段与类型' },
  clean_data: { label: '数据清洗', description: '在内存副本中标准化日期、金额与字段值' },
  detect_anomaly: { label: '异常识别', description: '执行财务规则与异常检测' },
  detect_rule_anomalies: { label: '异常识别', description: '执行财务规则与异常检测' },
  query_history: { label: '查询历史', description: '查询当前组织的历史审核结果' },
  retrieve_policy: { label: '检索制度', description: '检索财务制度并返回可引用依据' },
  generate_explanation: { label: '生成解释', description: '组织异常原因、历史对比与制度依据' },
  generate_report: { label: '生成报告', description: '生成结构化审核报告与证据引用' },
}

const toolRuns = computed<ToolRun[]>(() => rawToolCalls.value.map((call) => {
  const definition = toolDefinitions[call.toolName] || { label: call.toolName, description: '执行 Agent 白名单工具' }
  return {
    name: call.toolName,
    label: definition.label,
    description: definition.description,
    status: call.status === 'SUCCEEDED' ? 'SUCCESS' : 'FAILED',
    duration: `${(call.durationMs ?? 0).toFixed(0)} ms`,
    result: call.error?.message || (call.outputRef ? `输出工件：${call.outputRef}` : '工具执行完成'),
  }
}))

const totalDuration = computed(() => rawToolCalls.value.reduce((sum, call) => sum + (call.durationMs ?? 0), 0))
const evidence = computed<Evidence[]>(() => (report.value?.evidence || []).map((item) => ({
  id: item.sequence,
  type: item.evidenceType.includes('POLICY') ? 'RULE' : item.evidenceType.includes('HISTORY') ? 'HISTORY' : 'SOURCE',
  title: item.title,
  source: item.sourceRef,
  excerpt: item.excerpt,
  severity: report.value?.riskLevel || 'MEDIUM',
})))
const isReviewRequired = computed(() => detail.value?.task.currentState === 'WAITING_FOR_HUMAN')
const canReview = computed(() => isReviewRequired.value && authStore.hasPermission('audit:review'))
const canCompleteComplianceReview = computed(() => canReview.value && ['COMPLIANCE_REVIEW_REQUIRED', 'HIGH_RISK_REVIEW'].includes(execution.value?.waitReason || ''))
const canStart = computed(() => !execution.value && detail.value?.task.currentState === 'UPLOADED' && authStore.hasPermission('audit:create'))
const reviewFindings = computed(() => reviewContext.value?.findings || [])
const previewColumns = computed(() => reviewContext.value?.parsed?.columns.map((key, index) => ({ key, label: reviewContext.value?.parsed?.sourceColumns[index] || key })) || [])
const anomalyRowNumbers = computed(() => new Set(reviewFindings.value.flatMap((item) => item.relatedRows.length ? item.relatedRows : item.rowNumber ? [item.rowNumber] : [])))
const previewRows = computed(() => {
  const rows = reviewContext.value?.parsed?.rows || []
  return anomalyRowsOnly.value && anomalyRowNumbers.value.size
    ? rows.filter((row) => anomalyRowNumbers.value.has(row.sourceRow))
    : rows
})
const selectedFinding = computed(() => reviewFindings.value.find((item) => item.findingId === selectedFindingId.value) || reviewFindings.value[0] || null)
const filteredFindings = computed(() => (
  undecidedOnly.value
    ? reviewFindings.value.filter((item) => !item.findingId || !reviewDecisions.value[item.findingId])
    : reviewFindings.value
))
const decidedCount = computed(() => reviewFindings.value.filter((item) => item.findingId && reviewDecisions.value[item.findingId]).length)
const selectedFindingIndex = computed(() => reviewFindings.value.findIndex((item) => item.findingId === selectedFinding.value?.findingId))
const filteredFindingIndex = computed(() => filteredFindings.value.findIndex((item) => item.findingId === selectedFinding.value?.findingId))
const selectedRowNumbers = computed(() => new Set(
  selectedFinding.value
    ? (selectedFinding.value.relatedRows.length
        ? selectedFinding.value.relatedRows
        : selectedFinding.value.rowNumber
          ? [selectedFinding.value.rowNumber]
          : [])
    : [],
))
const allFindingsDecided = computed(() => reviewFindings.value.length > 0 && reviewFindings.value.every((item) => item.findingId && reviewDecisions.value[item.findingId]))
const visibleAnomalyCount = computed(() => (
  report.value?.anomalyCount ?? (reviewFindings.value.length || null)
))

function ignoreOptional(error: unknown) {
  return error instanceof ApiClientError && [404, 409].includes(error.status)
}

async function loadExecutionDetails() {
  try {
    execution.value = await executionApi.get(taskId.value)
  } catch (error) {
    if (!ignoreOptional(error)) throw error
    execution.value = null
    rawToolCalls.value = []
    report.value = null
    return
  }
  if (execution.value.agentRunId) {
    try {
      rawToolCalls.value = (await executionApi.toolCalls(taskId.value)).items
    } catch (error) {
      if (!ignoreOptional(error)) throw error
    }
    try {
      reviewContext.value = await executionApi.reviewContext(taskId.value)
      if (!selectedFindingId.value) selectedFindingId.value = reviewContext.value.findings[0]?.findingId || null
    } catch (error) {
      if (!ignoreOptional(error)) throw error
      reviewContext.value = null
    }
  }
  try {
    report.value = await reportApi.latest(taskId.value)
  } catch (error) {
    if (!ignoreOptional(error)) throw error
    report.value = null
  }
}

async function loadAll(showLoader = true) {
  if (showLoader) loading.value = true
  errorMessage.value = ''
  try {
    detail.value = await taskApi.get(taskId.value)
    await loadExecutionDetails()
    if (isReviewRequired.value && reviewContext.value) activeTab.value = 'review'
    schedulePolling()
  } catch (error) {
    errorMessage.value = error instanceof ApiClientError ? error.message : '任务详情加载失败'
  } finally {
    loading.value = false
  }
}

function schedulePolling() {
  if (pollTimer) window.clearTimeout(pollTimer)
  const status = execution.value?.status
  if (shouldPollAgentExecution(status, resumePolling.value)) {
    pollTimer = window.setTimeout(() => loadAll(false), 2000)
  } else if (status && ['COMPLETED', 'FAILED', 'CANCELLED'].includes(status)) {
    resumePolling.value = false
  }
}

async function startAgent() {
  actionLoading.value = true
  try {
    execution.value = await executionApi.start(taskId.value)
    await loadAll(false)
  } catch (error) {
    errorMessage.value = error instanceof ApiClientError ? error.message : 'Agent 启动失败'
  } finally {
    actionLoading.value = false
  }
}

async function submitReview() {
  if (!detail.value || !reviewComment.value.trim() || !allFindingsDecided.value) return
  actionLoading.value = true
  try {
    await reviewApi.submit(
      taskId.value,
      reviewComment.value.trim(),
      detail.value.task.version,
      reviewFindings.value.map((item) => ({
        findingId: item.findingId as string,
        decision: reviewDecisions.value[item.findingId as string],
      })),
    )
    resumePolling.value = true
    reviewSubmitted.value = true
    await loadAll(false)
  } catch (error) {
    errorMessage.value = error instanceof ApiClientError ? error.message : '人工复核提交失败'
  } finally {
    actionLoading.value = false
  }
}

async function openReview() {
  if (reviewContext.value) {
    activeTab.value = 'review'
    return
  }

  actionLoading.value = true
  errorMessage.value = ''
  try {
    reviewContext.value = await executionApi.reviewContext(taskId.value)
    selectedFindingId.value = reviewContext.value.findings[0]?.findingId || null
    activeTab.value = 'review'
  } catch (error) {
    errorMessage.value = error instanceof ApiClientError
      ? error.message
      : '原始数据与人工复核上下文加载失败'
  } finally {
    actionLoading.value = false
  }
}

function selectFinding(item: AgentFindingDto) {
  selectedFindingId.value = item.findingId
  const sourceRow = item.rowNumber || item.relatedRows[0]
  if (sourceRow) {
    window.setTimeout(() => document.getElementById(`expense-row-${sourceRow}`)?.scrollIntoView({ block: 'center', behavior: 'smooth' }), 0)
  }
}

function selectPreviousFinding() {
  if (!filteredFindings.value.length) return
  const index = filteredFindingIndex.value
  selectFinding(filteredFindings.value[index > 0 ? index - 1 : 0])
}

function selectNextFinding() {
  if (!filteredFindings.value.length) return
  const index = filteredFindingIndex.value
  selectFinding(filteredFindings.value[index >= 0 && index < filteredFindings.value.length - 1 ? index + 1 : filteredFindings.value.length - 1])
}

function setUndecidedOnly(value: boolean) {
  undecidedOnly.value = value
  if (value && selectedFinding.value?.findingId && reviewDecisions.value[selectedFinding.value.findingId]) {
    const firstPending = reviewFindings.value.find((item) => !item.findingId || !reviewDecisions.value[item.findingId])
    if (firstPending) selectFinding(firstPending)
  }
}

function decideCurrent(decision: 'CONFIRMED' | 'FALSE_POSITIVE') {
  const current = selectedFinding.value
  if (!current?.findingId) return
  const currentIndex = reviewFindings.value.findIndex((item) => item.findingId === current.findingId)
  reviewDecisions.value[current.findingId] = decision

  const nextPending = [
    ...reviewFindings.value.slice(currentIndex + 1),
    ...reviewFindings.value.slice(0, currentIndex),
  ].find((item) => !item.findingId || !reviewDecisions.value[item.findingId])
  if (nextPending) selectFinding(nextPending)
}

function closeReview() {
  activeTab.value = 'trajectory'
}

function cellFlagged(rowNumber: number, field: string) {
  return reviewFindings.value.some((item) => item.field === field && (item.rowNumber === rowNumber || item.relatedRows.includes(rowNumber)))
}

function printReport() {
  activeTab.value = 'report'
  window.setTimeout(() => window.print(), 50)
}

async function downloadSource() {
  if (!detail.value) return
  try {
    const file = await fileApi.get(detail.value.task.fileId)
    const version = file.versions.find((item) => item.id === detail.value?.task.fileVersionId)
    if (!version) throw new Error('找不到任务绑定的文件版本')
    const blob = await fileApi.download(version.downloadUrl)
    const url = URL.createObjectURL(blob)
    const anchor = document.createElement('a')
    anchor.href = url
    anchor.download = version.originalName
    anchor.click()
    URL.revokeObjectURL(url)
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '源文件下载失败'
  }
}

onMounted(() => loadAll())
onBeforeUnmount(() => { if (pollTimer) window.clearTimeout(pollTimer) })
</script>

<template>
  <div class="page task-detail-page">
    <div v-if="reviewSubmitted" class="success-toast">
      <CheckCircle2 :size="18" />逐项复核结论已记录，Agent 正从检查点恢复并生成最终报告。
      <button @click="reviewSubmitted = false"><X :size="15" /></button>
    </div>

    <div v-if="loading" class="content-state detail-loading"><LoaderCircle class="spin" :size="24" />正在加载任务、Agent 执行和报告…</div>
    <div v-else-if="errorMessage && !detail" class="content-state content-state--error detail-loading"><span>{{ errorMessage }}</span><button class="text-button" @click="loadAll()">重新加载</button></div>

    <template v-else>
    <div v-if="errorMessage" class="inline-error"><XCircle :size="16" />{{ errorMessage }}<button @click="errorMessage = ''">关闭</button></div>

    <div class="detail-breadcrumb">
      <RouterLink to="/tasks"><ArrowLeft :size="16" />审核任务</RouterLink>
      <span>/</span><span>{{ task.code }}</span>
    </div>

    <header class="task-hero">
      <div class="task-hero__main">
        <div class="task-hero__meta"><RiskBadge :level="task.risk" dot /><StateBadge :state="task.state" /><span>{{ task.code }}</span></div>
        <h1>{{ task.name }}</h1>
        <p>{{ task.fileName }} <span>·</span> v{{ task.fileVersion }} <span>·</span> {{ task.period }}</p>
      </div>
      <div class="task-hero__actions">
        <button class="button button--secondary" @click="downloadSource"><Download :size="17" />下载源文件</button>
        <button v-if="canStart" class="button button--primary" :disabled="actionLoading" @click="startAgent"><Play :size="17" />启动智能审核</button>
        <button v-else-if="canReview && !reviewSubmitted" class="button button--primary button--review" :disabled="actionLoading" @click="openReview"><LoaderCircle v-if="actionLoading" class="spin" :size="17" /><UserRoundCheck v-else :size="17" />{{ actionLoading ? '正在载入复核数据…' : '查看原始数据并复核' }}</button>
        <button v-else-if="reviewSubmitted" class="button button--success" disabled><Check :size="17" />已提交复核</button>
      </div>
    </header>

    <section class="task-summary-strip">
      <div><span>涉及金额</span><strong>{{ task.amount }}</strong></div>
      <div><span>数据记录</span><strong>{{ report?.rowCount ?? '—' }} <small v-if="report">行</small></strong></div>
      <div><span>识别异常</span><strong class="text-danger">{{ visibleAnomalyCount ?? '—' }} <small v-if="visibleAnomalyCount !== null">项</small></strong></div>
      <div><span>任务发起人</span><strong><i class="avatar avatar--small">{{ task.owner.slice(0, 1) }}</i>{{ task.owner }}</strong></div>
      <div><span>Agent Run ID</span><button class="copy-value">{{ execution?.agentRunId ? `${execution.agentRunId.slice(0, 13)}…` : '尚未创建' }}<Copy v-if="execution?.agentRunId" :size="13" /></button></div>
    </section>

    <section class="panel state-machine-panel">
      <div class="panel__header">
        <div><p class="panel-kicker">AUDIT LIFECYCLE</p><h3>审核状态机</h3></div>
        <div class="live-indicator"><i></i>最后更新于 {{ formatTime(detail?.task.updatedAt) }}</div>
      </div>
      <div class="state-stepper">
        <div v-for="(step, index) in steps" :key="step.key" class="state-step" :class="step.status">
          <div class="state-step__track">
            <span><Check v-if="step.status === 'completed'" :size="13" /><UserRoundCheck v-else-if="step.status === 'active' && step.key === 'WAITING_FOR_HUMAN'" :size="14" /><Circle v-else :size="10" /></span>
            <i v-if="index < steps.length - 1"></i>
          </div>
          <strong>{{ step.label }}</strong>
          <small>{{ step.time }}</small>
        </div>
      </div>
    </section>

    <nav class="detail-tabs">
      <button v-if="reviewContext" :class="{ active: activeTab === 'review' }" @click="activeTab = 'review'"><FileSpreadsheet :size="17" />原始数据与复核 <span>{{ reviewFindings.length }}</span></button>
      <button :class="{ active: activeTab === 'trajectory' }" @click="activeTab = 'trajectory'"><Bot :size="17" />Agent 执行轨迹 <span>{{ toolRuns.length }}</span></button>
      <button :class="{ active: activeTab === 'evidence' }" @click="activeTab = 'evidence'"><SearchCheck :size="17" />异常与证据 <span>{{ evidence.length }}</span></button>
      <button :class="{ active: activeTab === 'report' }" @click="activeTab = 'report'"><FileText :size="17" />审核报告</button>
    </nav>

    <section v-if="activeTab === 'review' && reviewContext" class="human-review-workspace" aria-label="人工复核工作台">
      <header class="review-workbench-header">
        <div class="review-workbench-title">
          <span class="review-workbench-title__icon"><FileSpreadsheet :size="20" /></span>
          <div>
            <p>HUMAN REVIEW DESK</p>
            <h2>费用合规人工复核</h2>
            <small>{{ reviewContext.fileName }} · {{ reviewContext.parsed?.sheetName || '原始报销数据' }}</small>
          </div>
        </div>
        <div class="review-workbench-progress">
          <div><span>复核进度</span><strong>{{ decidedCount }} / {{ reviewFindings.length }}</strong></div>
          <i><b :style="{ width: `${reviewFindings.length ? decidedCount / reviewFindings.length * 100 : 0}%` }"></b></i>
        </div>
        <div class="review-workbench-actions">
          <button
            class="review-mode-toggle"
            :class="{ active: undecidedOnly }"
            :aria-pressed="undecidedOnly"
            @click="setUndecidedOnly(!undecidedOnly)"
          >
            仅看未处理
            <span>{{ reviewFindings.length - decidedCount }}</span>
          </button>
          <button class="review-download-button" @click="downloadSource"><Download :size="16" />下载原文件</button>
          <button class="review-close-button" aria-label="退出复核工作台" @click="closeReview"><X :size="20" /></button>
        </div>
      </header>

      <div class="review-workbench-body">
        <article class="source-data-panel">
          <div class="review-pane-header">
            <div>
              <span>不可变源数据</span>
              <strong>{{ reviewContext.parsed?.sheetName || '原始报销数据' }}</strong>
            </div>
            <div class="source-table-actions">
              <button :class="{ active: anomalyRowsOnly }" @click="anomalyRowsOnly = true">仅看异常行</button>
              <button :class="{ active: !anomalyRowsOnly }" @click="anomalyRowsOnly = false">全部数据</button>
            </div>
          </div>
          <div class="source-integrity-bar">
            <Fingerprint :size="15" />
            <span>{{ reviewContext.fileName }}</span>
            <code>SHA-256 {{ reviewContext.fileSha256.slice(0, 16) }}…</code>
            <strong>只读预览</strong>
          </div>
          <div v-if="reviewContext.parsed" class="expense-sheet-wrap">
            <table class="expense-sheet">
              <thead>
                <tr>
                  <th>原始行</th>
                  <th v-for="column in previewColumns" :key="column.key">{{ column.label }}<small>{{ column.key }}</small></th>
                </tr>
              </thead>
              <tbody>
                <tr
                  v-for="row in previewRows"
                  :id="`expense-row-${row.sourceRow}`"
                  :key="row.sourceRow"
                  :class="{
                    'expense-row--flagged': anomalyRowNumbers.has(row.sourceRow),
                    'expense-row--selected': selectedRowNumbers.has(row.sourceRow),
                  }"
                >
                  <th>{{ row.sourceRow }}</th>
                  <td
                    v-for="column in previewColumns"
                    :key="column.key"
                    :class="{
                      'expense-cell--flagged': cellFlagged(row.sourceRow, column.key),
                      'expense-cell--selected': selectedFinding?.field === column.key && selectedRowNumbers.has(row.sourceRow),
                    }"
                  >
                    {{ row.values[column.key] ?? '—' }}
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
          <div v-else class="content-state">当前等待原因是字段结构问题，仍可下载不可变源文件核对。</div>
        </article>

        <aside class="review-inspector">
          <div v-if="selectedFinding" class="review-inspector__scroll">
            <article class="current-finding-card">
              <div class="current-finding-card__top">
                <div>
                  <span>当前异常</span>
                  <strong>#{{ selectedFindingIndex + 1 }} / {{ reviewFindings.length }}</strong>
                </div>
                <RiskBadge :level="execution?.riskLevel || task.risk" />
              </div>
              <div class="current-finding-code">
                <span>{{ selectedFinding.code }}</span>
                <b>{{ selectedFinding.cellReference || `第 ${selectedFinding.rowNumber || '—'} 行` }}</b>
              </div>
              <h3>{{ selectedFinding.message }}</h3>
              <p v-if="reviewContext.explanation?.summary" class="current-finding-explanation">{{ reviewContext.explanation.summary }}</p>

              <dl class="finding-value-grid">
                <div><dt>原始值</dt><dd>{{ selectedFinding.value ?? '空值' }}</dd></div>
                <div><dt>合规要求</dt><dd>{{ selectedFinding.expectedValue ?? '按已发布制度核验' }}</dd></div>
                <div><dt>定位字段</dt><dd>{{ selectedFinding.field || '字段结构' }}</dd></div>
                <div><dt>涉及原始行</dt><dd>{{ selectedFinding.relatedRows.length ? selectedFinding.relatedRows.join('、') : selectedFinding.rowNumber || '—' }}</dd></div>
              </dl>

              <div v-if="canCompleteComplianceReview" class="current-finding-actions">
                <button
                  class="verdict-button verdict-button--confirm"
                  :class="{ active: selectedFinding.findingId && reviewDecisions[selectedFinding.findingId] === 'CONFIRMED' }"
                  @click="decideCurrent('CONFIRMED')"
                >
                  <Check :size="18" />
                  <span><strong>确认异常</strong><small>纳入最终合规预审结论</small></span>
                </button>
                <button
                  class="verdict-button verdict-button--false"
                  :class="{ active: selectedFinding.findingId && reviewDecisions[selectedFinding.findingId] === 'FALSE_POSITIVE' }"
                  @click="decideCurrent('FALSE_POSITIVE')"
                >
                  <X :size="18" />
                  <span><strong>标记误报</strong><small>保留人工判定与操作记录</small></span>
                </button>
              </div>
            </article>

            <section class="review-policy-section">
              <div class="review-policy-section__title">
                <div><span>POLICY BASIS</span><h3>引用的财务制度</h3></div>
                <small>{{ reviewContext.policy?.citations.length || 0 }} 条依据</small>
              </div>
              <div v-if="reviewContext.policy?.citations.length" class="decision-policy-list">
                <article v-for="item in reviewContext.policy.citations" :key="item.citationId">
                  <span>{{ item.policyTitle }}</span>
                  <strong>{{ item.sectionTitle }}</strong>
                  <p>{{ item.excerpt }}</p>
                  <code>{{ item.citationId }}</code>
                </article>
              </div>
              <p v-else class="decision-empty">当前没有匹配的已发布制度条款，请在制度中心补充。</p>
            </section>
          </div>
          <div v-else class="review-inspector-empty">
            <CheckCircle2 :size="28" />
            <h3>没有待复核异常</h3>
            <p>当前任务未返回可供人工判定的异常项。</p>
          </div>
        </aside>
      </div>

      <footer class="review-workbench-footer">
        <div class="review-navigation">
          <button :disabled="filteredFindingIndex <= 0" @click="selectPreviousFinding"><ArrowLeft :size="16" />上一项</button>
          <span v-if="filteredFindings.length">
            {{ undecidedOnly ? `未处理 ${Math.max(filteredFindingIndex, 0) + 1} / ${filteredFindings.length}` : `第 ${selectedFindingIndex + 1} / ${reviewFindings.length} 项` }}
          </span>
          <span v-else>全部异常已判定</span>
          <button :disabled="filteredFindingIndex < 0 || filteredFindingIndex >= filteredFindings.length - 1" @click="selectNextFinding">下一项<ArrowRight :size="16" /></button>
        </div>
        <label v-if="canCompleteComplianceReview" class="review-footer-comment">
          <span>总体复核意见 <b>必填</b></span>
          <textarea v-model="reviewComment" rows="2" maxlength="1000" placeholder="说明核验结论及在原报销系统中的后续处理建议…"></textarea>
          <small>{{ reviewComment.length }} / 1000</small>
        </label>
        <div v-if="canCompleteComplianceReview" class="review-submit-area">
          <button class="button button--primary" :disabled="!reviewComment.trim() || !allFindingsDecided || actionLoading" @click="submitReview">
            <LoaderCircle v-if="actionLoading" class="spin" :size="17" />
            <UserRoundCheck v-else :size="17" />
            完成复核并生成报告
          </button>
          <small>不代表完成报销审批、付款或入账</small>
        </div>
      </footer>
    </section>

    <section v-else-if="activeTab === 'trajectory'" class="detail-content-grid">
      <article class="panel tool-trajectory-panel">
        <div class="panel__header">
          <div><p class="panel-kicker">LANGGRAPH EXECUTION</p><h3>工具调用路径</h3></div>
          <span class="execution-time"><Clock3 :size="15" />工具总耗时 {{ totalDuration.toFixed(0) }} ms</span>
        </div>
        <div class="trajectory-intro">
          <span><Sparkles :size="18" /></span>
          <p><strong>真实执行轨迹</strong> 以下记录由 Python Agent 持久化，并通过 Java 的组织权限校验后返回；失败重试会以独立 attempt 展示。</p>
        </div>
        <div v-if="toolRuns.length" class="tool-list">
          <div v-for="(tool, index) in toolRuns" :key="tool.name" class="tool-run" :class="{ 'tool-run--waiting': tool.status === 'WAITING' }">
            <div class="tool-run__sequence"><span>{{ index + 1 }}</span><i v-if="index < toolRuns.length - 1"></i></div>
            <div class="tool-run__body">
              <div class="tool-run__head">
                <div><code>{{ tool.name }}</code><strong>{{ tool.label }}</strong></div>
                <span v-if="tool.status === 'SUCCESS'" class="tool-status tool-status--success"><CheckCircle2 :size="13" />成功 · {{ tool.duration }}</span>
                <span v-else class="tool-status tool-status--failed"><XCircle :size="13" />失败 · {{ tool.duration }}</span>
              </div>
              <p>{{ tool.description }}</p>
              <div class="tool-result"><span>RESULT</span>{{ tool.result }}</div>
            </div>
          </div>
        </div>
        <div v-else class="content-state tool-empty-state"><span>{{ execution ? 'Agent Run 暂无工具调用记录' : '任务尚未启动 Agent 执行' }}</span><button v-if="canStart" class="button button--primary" @click="startAgent"><Play :size="16" />启动智能审核</button></div>
      </article>

      <aside class="detail-side-column">
        <article v-if="isReviewRequired" class="panel attention-card">
          <div class="attention-card__icon"><ShieldAlert :size="22" /></div>
          <div><p class="panel-kicker">DECISION REQUIRED</p><h3>费用异常人工复核</h3></div>
          <p>Agent 已完成预审并发现合规异常。复核人员需要核对原始行、异常原因和制度依据后逐项判定。</p>
          <div class="review-reason"><span>等待原因</span><strong>{{ execution?.waitReason || '业务状态要求人工复核' }}</strong><strong>任务版本 {{ detail?.task.version }}</strong></div>
          <button v-if="canReview" class="button button--primary button--full" :disabled="actionLoading" @click="openReview"><LoaderCircle v-if="actionLoading" class="spin" :size="17" />{{ actionLoading ? '正在载入复核数据…' : '查看原始数据并复核' }}<ArrowRight v-if="!actionLoading" :size="17" /></button>
          <p v-else class="permission-note">当前账号缺少 audit:review 权限</p>
        </article>

        <article class="panel execution-meta-card">
          <div class="panel__header"><h3>执行信息</h3><button class="icon-button icon-button--table"><RotateCcw :size="15" /></button></div>
          <dl>
            <div><dt>执行状态</dt><dd><span class="mini-dot mini-dot--amber"></span>{{ execution?.status || '尚未启动' }}</dd></div>
            <div><dt>工作流版本</dt><dd>finance-audit-v1</dd></div>
            <div><dt>风险等级</dt><dd>{{ execution?.riskLevel || '待判定' }}</dd></div>
            <div><dt>当前阶段</dt><dd>{{ execution?.stage || task.state }}</dd></div>
            <div><dt>检查点</dt><dd><Fingerprint :size="14" />{{ execution?.agentRunId ? 'Run 已持久化' : '等待创建' }}</dd></div>
            <div><dt>Correlation ID</dt><dd class="mono">{{ execution?.correlationId ? `${execution.correlationId.slice(0, 13)}…` : '—' }}</dd></div>
          </dl>
        </article>
      </aside>
    </section>

    <section v-else-if="activeTab === 'evidence'" class="evidence-layout">
      <article class="panel evidence-summary-panel">
        <div class="panel__header"><div><p class="panel-kicker">RISK FINDINGS</p><h3>异常项与审计证据</h3></div><button class="filter-button">按风险排序<ChevronDown :size="14" /></button></div>
        <div class="anomaly-overview">
          <div><span>报告风险</span><strong>{{ report?.riskLevel || task.risk || '待判定' }}</strong><i :class="report?.riskLevel === 'HIGH' ? 'danger' : 'warning'"></i></div><div><span>异常数量</span><strong>{{ report?.anomalyCount ?? '—' }}</strong></div><div><span>审核总额</span><strong>{{ task.amount }}</strong><small>来自持久化报告</small></div>
        </div>
        <div v-if="evidence.length" class="evidence-list">
          <article v-for="item in evidence" :key="item.id" class="evidence-item">
            <div class="evidence-item__top"><RiskBadge :level="item.severity" /><span>{{ item.type === 'RULE' ? '制度依据' : item.type === 'HISTORY' ? '历史对比' : '源文件证据' }}</span></div>
            <h4>{{ item.title }}</h4>
            <p>{{ item.excerpt }}</p>
            <button><FileCheck2 :size="15" />{{ item.source }}<ExternalLink :size="13" /></button>
          </article>
        </div>
        <div v-else class="content-state">当前任务还没有可展示的持久化报告证据</div>
      </article>
      <aside class="detail-side-column">
        <article class="panel source-preview-card">
          <div class="panel__header"><h3>绑定源文件</h3><span class="version-chip">v{{ task.fileVersion }}</span></div>
          <div class="bound-file-summary"><FileSpreadsheet :size="24" /><strong>{{ task.fileName }}</strong><small>文件 ID {{ detail?.task.fileId }} · 版本 ID {{ detail?.task.fileVersionId }}</small></div>
          <button class="button button--secondary button--full" @click="downloadSource">下载不可变源文件 <Download :size="15" /></button>
        </article>
        <article class="panel evidence-chain-card"><div class="panel__header"><h3>证据链</h3><CheckCircle2 :size="18" /></div><p>{{ evidence.length }} 条证据由 Java 随报告版本持久化，包含来源引用和原文摘录。</p><div><span>制度条款</span><strong>{{ evidence.filter((item) => item.type === 'RULE').length }}</strong></div><div><span>历史记录</span><strong>{{ evidence.filter((item) => item.type === 'HISTORY').length }}</strong></div><div><span>源数据定位</span><strong>{{ evidence.filter((item) => item.type === 'SOURCE').length }}</strong></div></article>
      </aside>
    </section>

    <section v-else class="report-layout">
      <article v-if="report" class="panel report-paper">
        <div class="report-paper__toolbar"><div><span class="report-status report-status--ready"><FileCheck2 :size="15" />报告已持久化</span><small>版本 {{ report.versionNumber }} · {{ formatDateTime(report.createdAt) }}</small></div><button class="button button--secondary print-report-button" @click="printReport"><Printer :size="16" />打印 / 保存 PDF</button></div>
        <div class="report-document">
          <div class="report-document__brand"><span>FINAGENT</span><small>企业费用报销合规预审报告</small></div>
          <h2>{{ report.title }}</h2>
          <p class="report-number">TASK {{ report.taskId }} · 报告版本 {{ report.versionNumber }} · {{ report.contentSha256.slice(0, 16) }}…</p>
          <div class="report-callout"><AlertTriangle :size="20" /><p><strong>审核结论：{{ report.auditPassed ? '通过' : '未通过' }} · {{ report.riskLevel }}</strong>{{ report.executiveSummary }}</p></div>
          <pre class="report-markdown">{{ report.markdown }}</pre>
        </div>
      </article>
      <article v-else class="panel report-empty-panel"><FileText :size="28" /><h3>报告尚未生成</h3><p>Agent 完成分析并通过必要的人工复核后，报告会按版本持久化在 Java 业务服务。</p></article>
      <aside class="detail-side-column"><article class="panel report-meta-card"><div class="panel__header"><h3>报告元数据</h3><Info :size="17" /></div><dl><div><dt>报告版本</dt><dd>{{ report ? `v${report.versionNumber}` : '—' }}</dd></div><div><dt>内容哈希</dt><dd class="mono">{{ report ? `${report.contentSha256.slice(0, 12)}…` : '—' }}</dd></div><div><dt>生成方式</dt><dd>{{ report ? `${report.provider} / ${report.model}` : '—' }}</dd></div><div><dt>引用证据</dt><dd>{{ evidence.length }} 条</dd></div><div><dt>Agent Run</dt><dd class="mono">{{ report ? `${report.agentRunId.slice(0, 12)}…` : '—' }}</dd></div></dl></article><article class="panel report-note-card"><MessageSquareText :size="20" /><h3>报告版本不可覆盖</h3><p>每次生成都会保留报告版本、SHA-256、模型标识和证据引用，便于审计复核。</p></article></aside>
    </section>
    </template>

  </div>
</template>
