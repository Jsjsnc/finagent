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
  History,
  Info,
  LoaderCircle,
  MessageSquareText,
  Play,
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
import type { AgentExecutionDto, AgentToolCallDto, AuditReportDto, AuditTaskDetailDto } from '../api/types'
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
const activeTab = ref<'trajectory' | 'evidence' | 'report'>('trajectory')
const reviewOpen = ref(false)
const reviewAction = ref<'APPROVE' | 'REJECT'>('APPROVE')
const reviewComment = ref('')
const reviewSubmitted = ref(false)
const resumePolling = ref(false)
const loading = ref(true)
const actionLoading = ref(false)
const errorMessage = ref('')
const detail = ref<AuditTaskDetailDto | null>(null)
const execution = ref<AgentExecutionDto | null>(null)
const report = ref<AuditReportDto | null>(null)
const rawToolCalls = ref<AgentToolCallDto[]>([])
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
const canStart = computed(() => !execution.value && detail.value?.task.currentState === 'UPLOADED' && authStore.hasPermission('audit:create'))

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
  if (!detail.value || !reviewComment.value.trim()) return
  actionLoading.value = true
  try {
    await reviewApi.submit(taskId.value, reviewAction.value, reviewComment.value.trim(), detail.value.task.version)
    resumePolling.value = true
    reviewSubmitted.value = true
    reviewOpen.value = false
    await loadAll(false)
  } catch (error) {
    errorMessage.value = error instanceof ApiClientError ? error.message : '人工复核提交失败'
  } finally {
    actionLoading.value = false
  }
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
      <CheckCircle2 :size="18" />复核意见已记录，Agent 将从检查点恢复并继续生成报告。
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
        <button v-else-if="canReview && !reviewSubmitted" class="button button--primary button--review" @click="reviewOpen = true"><UserRoundCheck :size="17" />处理人工复核</button>
        <button v-else-if="reviewSubmitted" class="button button--success" disabled><Check :size="17" />已提交复核</button>
      </div>
    </header>

    <section class="task-summary-strip">
      <div><span>涉及金额</span><strong>{{ task.amount }}</strong></div>
      <div><span>数据记录</span><strong>{{ report?.rowCount ?? '—' }} <small v-if="report">行</small></strong></div>
      <div><span>识别异常</span><strong class="text-danger">{{ task.anomalyCount ?? '—' }} <small v-if="task.anomalyCount !== null">项</small></strong></div>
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
      <button :class="{ active: activeTab === 'trajectory' }" @click="activeTab = 'trajectory'"><Bot :size="17" />Agent 执行轨迹 <span>{{ toolRuns.length }}</span></button>
      <button :class="{ active: activeTab === 'evidence' }" @click="activeTab = 'evidence'"><SearchCheck :size="17" />异常与证据 <span>{{ evidence.length }}</span></button>
      <button :class="{ active: activeTab === 'report' }" @click="activeTab = 'report'"><FileText :size="17" />审核报告</button>
    </nav>

    <section v-if="activeTab === 'trajectory'" class="detail-content-grid">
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
          <div><p class="panel-kicker">DECISION REQUIRED</p><h3>高风险人工复核</h3></div>
          <p>Agent 已暂停当前 Run。需要有 <strong>audit:review</strong> 权限的人员提交决定，Java 才会发布恢复命令。</p>
          <div class="review-reason"><span>等待原因</span><strong>{{ execution?.waitReason || '业务状态要求人工复核' }}</strong><strong>任务版本 {{ detail?.task.version }}</strong></div>
          <button v-if="canReview" class="button button--primary button--full" @click="reviewOpen = true">开始复核 <ArrowRight :size="17" /></button>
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
        <div class="report-paper__toolbar"><div><span class="report-status report-status--ready"><FileCheck2 :size="15" />报告已持久化</span><small>版本 {{ report.versionNumber }} · {{ formatDateTime(report.createdAt) }}</small></div></div>
        <div class="report-document">
          <div class="report-document__brand"><span>FINAGENT</span><small>智能财务审核报告</small></div>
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

    <Teleport to="body">
      <Transition name="modal-fade">
        <div v-if="reviewOpen" class="modal-backdrop" @click.self="reviewOpen = false">
          <section class="review-modal" role="dialog" aria-modal="true" aria-labelledby="review-title">
            <header><div><span class="modal-icon"><UserRoundCheck :size="21" /></span><div><p>HUMAN REVIEW</p><h2 id="review-title">提交人工复核意见</h2></div></div><button class="icon-button" @click="reviewOpen = false"><X :size="19" /></button></header>
            <div class="modal-risk-summary"><AlertTriangle :size="19" /><p>当前任务风险等级为 <strong>{{ task.risk || '待判定' }}</strong>，识别异常 {{ task.anomalyCount ?? '—' }} 项。你的决定会写入审计日志，并作为 Agent 恢复执行的输入。</p></div>
            <div class="decision-options">
              <button :class="{ selected: reviewAction === 'APPROVE' }" @click="reviewAction = 'APPROVE'"><span><Check :size="18" /></span><div><strong>批准并继续</strong><small>确认风险已核对，允许 Agent 生成报告</small></div></button>
              <button :class="{ selected: reviewAction === 'REJECT', reject: true }" @click="reviewAction = 'REJECT'"><span><X :size="18" /></span><div><strong>拒绝并终止</strong><small>任务进入 CANCELLED，保留当前执行现场</small></div></button>
            </div>
            <label class="review-comment"><span>复核意见 <b>必填</b></span><textarea v-model="reviewComment" rows="4"></textarea><small>{{ reviewComment.length }} / 1000</small></label>
            <div class="review-audit-note"><Fingerprint :size="16" /><span>操作将记录当前用户、时间、任务版本与 Correlation ID</span></div>
            <footer><button class="button button--secondary" @click="reviewOpen = false">取消</button><button class="button button--primary" :disabled="!reviewComment.trim() || actionLoading" @click="submitReview"><LoaderCircle v-if="actionLoading" class="spin" :size="16" />确认提交 <ArrowRight v-if="!actionLoading" :size="16" /></button></footer>
          </section>
        </div>
      </Transition>
    </Teleport>
  </div>
</template>
