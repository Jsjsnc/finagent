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
import { computed, ref } from 'vue'
import { useRoute } from 'vue-router'

import RiskBadge from '../components/RiskBadge.vue'
import StateBadge from '../components/StateBadge.vue'
import { evidence, tasks, toolRuns } from '../data/demo'

const route = useRoute()
const activeTab = ref<'trajectory' | 'evidence' | 'report'>('trajectory')
const reviewOpen = ref(false)
const reviewAction = ref<'APPROVE' | 'REJECT'>('APPROVE')
const reviewComment = ref('已核对相关审批附件与业务说明，同意 Agent 的高风险判断并继续生成报告。')
const reviewSubmitted = ref(false)

const task = computed(() => tasks.find((item) => item.id === Number(route.params.id)) ?? tasks[0])

const steps = [
  { key: 'UPLOADED', label: '文件上传', time: '14:21:06' },
  { key: 'PARSED', label: '解析完成', time: '14:30:37' },
  { key: 'VALIDATED', label: '字段校验', time: '14:30:38' },
  { key: 'ANALYZED', label: '异常分析', time: '14:30:41' },
  { key: 'POLICY_CHECKED', label: '制度核对', time: '14:30:42' },
  { key: 'WAITING_FOR_HUMAN', label: '人工复核', time: '等待中' },
  { key: 'REPORT_GENERATED', label: '生成报告', time: '—' },
  { key: 'COMPLETED', label: '任务完成', time: '—' },
]

const submitReview = () => {
  reviewSubmitted.value = true
  reviewOpen.value = false
}
</script>

<template>
  <div class="page task-detail-page">
    <div v-if="reviewSubmitted" class="success-toast">
      <CheckCircle2 :size="18" />复核意见已记录，Agent 将从检查点恢复并继续生成报告。
      <button @click="reviewSubmitted = false"><X :size="15" /></button>
    </div>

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
        <button class="button button--secondary"><Download :size="17" />下载源文件</button>
        <button v-if="!reviewSubmitted" class="button button--primary button--review" @click="reviewOpen = true"><UserRoundCheck :size="17" />处理人工复核</button>
        <button v-else class="button button--success" disabled><Check :size="17" />已提交复核</button>
      </div>
    </header>

    <section class="task-summary-strip">
      <div><span>涉及金额</span><strong>{{ task.amount }}</strong></div>
      <div><span>数据记录</span><strong>1,268 <small>行</small></strong></div>
      <div><span>识别异常</span><strong class="text-danger">{{ task.anomalyCount }} <small>项</small></strong></div>
      <div><span>任务发起人</span><strong><i class="avatar avatar--small">陈</i>{{ task.owner }}</strong></div>
      <div><span>Agent Run ID</span><button class="copy-value">0e3d589f-a336…<Copy :size="13" /></button></div>
    </section>

    <section class="panel state-machine-panel">
      <div class="panel__header">
        <div><p class="panel-kicker">AUDIT LIFECYCLE</p><h3>审核状态机</h3></div>
        <div class="live-indicator"><i></i>最后更新于 14:32:18</div>
      </div>
      <div class="state-stepper">
        <div v-for="(step, index) in steps" :key="step.key" class="state-step" :class="{ completed: index < 5, active: index === 5, pending: index > 5 }">
          <div class="state-step__track">
            <span><Check v-if="index < 5" :size="13" /><UserRoundCheck v-else-if="index === 5" :size="14" /><Circle v-else :size="10" /></span>
            <i v-if="index < steps.length - 1"></i>
          </div>
          <strong>{{ step.label }}</strong>
          <small>{{ step.time }}</small>
        </div>
      </div>
    </section>

    <nav class="detail-tabs">
      <button :class="{ active: activeTab === 'trajectory' }" @click="activeTab = 'trajectory'"><Bot :size="17" />Agent 执行轨迹 <span>8</span></button>
      <button :class="{ active: activeTab === 'evidence' }" @click="activeTab = 'evidence'"><SearchCheck :size="17" />异常与证据 <span>7</span></button>
      <button :class="{ active: activeTab === 'report' }" @click="activeTab = 'report'"><FileText :size="17" />审核报告</button>
    </nav>

    <section v-if="activeTab === 'trajectory'" class="detail-content-grid">
      <article class="panel tool-trajectory-panel">
        <div class="panel__header">
          <div><p class="panel-kicker">LANGGRAPH EXECUTION</p><h3>工具调用路径</h3></div>
          <span class="execution-time"><Clock3 :size="15" />总耗时 7.78s</span>
        </div>
        <div class="trajectory-intro">
          <span><Sparkles :size="18" /></span>
          <p><strong>动态决策路径</strong> Agent 在检测到 7 项异常并判定为高风险后，主动查询历史记录与财务制度，随后暂停并请求人工复核。</p>
        </div>
        <div class="tool-list">
          <div v-for="(tool, index) in toolRuns" :key="tool.name" class="tool-run" :class="{ 'tool-run--waiting': tool.status === 'WAITING' }">
            <div class="tool-run__sequence"><span>{{ index + 1 }}</span><i v-if="index < toolRuns.length - 1"></i></div>
            <div class="tool-run__body">
              <div class="tool-run__head">
                <div><code>{{ tool.name }}</code><strong>{{ tool.label }}</strong></div>
                <span v-if="tool.status === 'SUCCESS'" class="tool-status tool-status--success"><CheckCircle2 :size="13" />成功 · {{ tool.duration }}</span>
                <span v-else class="tool-status tool-status--waiting"><Clock3 :size="13" />等待复核</span>
              </div>
              <p>{{ tool.description }}</p>
              <div class="tool-result"><span>RESULT</span>{{ tool.result }}</div>
            </div>
          </div>
        </div>
      </article>

      <aside class="detail-side-column">
        <article class="panel attention-card">
          <div class="attention-card__icon"><ShieldAlert :size="22" /></div>
          <div><p class="panel-kicker">DECISION REQUIRED</p><h3>高风险人工复核</h3></div>
          <p>系统识别出超审批限额和疑似拆分报销，需要有 <strong>audit:review</strong> 权限的人员确认。</p>
          <div class="review-reason"><span>触发原因</span><strong>高风险规则命中 ≥ 2</strong><strong>异常金额占比 18.4%</strong></div>
          <button class="button button--primary button--full" @click="reviewOpen = true">开始复核 <ArrowRight :size="17" /></button>
        </article>

        <article class="panel execution-meta-card">
          <div class="panel__header"><h3>执行信息</h3><button class="icon-button icon-button--table"><RotateCcw :size="15" /></button></div>
          <dl>
            <div><dt>执行状态</dt><dd><span class="mini-dot mini-dot--amber"></span>等待人工输入</dd></div>
            <div><dt>工作流版本</dt><dd>finance-audit-v1</dd></div>
            <div><dt>决策模型</dt><dd>deterministic-template-v1</dd></div>
            <div><dt>消息队列</dt><dd>RabbitMQ · 已消费</dd></div>
            <div><dt>检查点</dt><dd><Fingerprint :size="14" />已持久化</dd></div>
            <div><dt>Correlation ID</dt><dd class="mono">0e3d589f-a336…</dd></div>
          </dl>
        </article>
      </aside>
    </section>

    <section v-else-if="activeTab === 'evidence'" class="evidence-layout">
      <article class="panel evidence-summary-panel">
        <div class="panel__header"><div><p class="panel-kicker">RISK FINDINGS</p><h3>异常项与审计证据</h3></div><button class="filter-button">按风险排序<ChevronDown :size="14" /></button></div>
        <div class="anomaly-overview">
          <div><span>高风险</span><strong>3</strong><i class="danger"></i></div><div><span>中风险</span><strong>4</strong><i class="warning"></i></div><div><span>异常金额</span><strong>¥ 236,450</strong><small>占总额 18.4%</small></div>
        </div>
        <div class="evidence-list">
          <article v-for="item in evidence" :key="item.id" class="evidence-item">
            <div class="evidence-item__top"><RiskBadge :level="item.severity" /><span>{{ item.type === 'RULE' ? '制度依据' : item.type === 'HISTORY' ? '历史对比' : '源文件证据' }}</span></div>
            <h4>{{ item.title }}</h4>
            <p>{{ item.excerpt }}</p>
            <button><FileCheck2 :size="15" />{{ item.source }}<ExternalLink :size="13" /></button>
          </article>
        </div>
      </article>
      <aside class="detail-side-column">
        <article class="panel source-preview-card">
          <div class="panel__header"><h3>源文件定位</h3><span class="version-chip">v3</span></div>
          <div class="spreadsheet-preview">
            <div class="sheet-toolbar"><FileSpreadsheet :size="16" /><span>费用明细</span><small>第 326–329 行</small></div>
            <div class="sheet-grid"><span>326</span><b>华庭餐饮</b><b>¥ 9,800</b><i>缺少审批</i><span>327</span><b>华庭餐饮</b><b>¥ 9,600</b><i>缺少审批</i><span>329</span><b>华庭餐饮</b><b>¥ 9,200</b><i>缺少审批</i></div>
          </div>
          <button class="button button--secondary button--full">在源文件中查看 <ExternalLink :size="15" /></button>
        </article>
        <article class="panel evidence-chain-card"><div class="panel__header"><h3>证据链完整性</h3><CheckCircle2 :size="18" /></div><p>4 条核心证据均已保存来源、摘录与序号，可随审核报告独立复核。</p><div><span>制度条款</span><strong>2</strong></div><div><span>历史记录</span><strong>1</strong></div><div><span>源数据定位</span><strong>1</strong></div></article>
      </aside>
    </section>

    <section v-else class="report-layout">
      <article class="panel report-paper">
        <div class="report-paper__toolbar"><div><span class="report-status"><FileCheck2 :size="15" />等待生成最终版</span><small>预览内容基于当前 Agent 结果</small></div><button class="button button--secondary"><Download :size="16" />导出报告</button></div>
        <div class="report-document">
          <div class="report-document__brand"><span>FINAGENT</span><small>智能财务审核报告</small></div>
          <h2>华东区 6 月费用报销专项审核报告</h2>
          <p class="report-number">报告编号 AUD-2026-0719-003 · 版本 1.0 DRAFT</p>
          <div class="report-callout"><AlertTriangle :size="20" /><p><strong>审核结论：高风险，需人工确认</strong>本次审核共处理 1,268 条费用记录，识别 7 项异常，其中 3 项为高风险。</p></div>
          <h3>一、执行摘要</h3><p>审核发现部分业务招待费存在接近审批限额的连续报销记录，且对应审批链信息缺失。结合近 180 天历史记录与现行财务制度，存在疑似拆分报销及授权审批不完整的风险。</p>
          <h3>二、关键发现</h3><ol><li><strong>疑似拆分报销：</strong>同一申请人于 24 小时内向同一供应商提交 3 笔费用，合计 28,600 元。</li><li><strong>审批链缺失：</strong>源文件第 326、327、329 行缺少分管领导审批信息。</li><li><strong>差旅标准超限：</strong>4 笔住宿费用超出适用城市标准，未附特殊情况说明。</li></ol>
          <h3>三、建议措施</h3><p>建议人工复核相关业务附件与审批记录；确认三笔连续报销的业务独立性；补充超标住宿的书面说明后再决定是否通过。</p>
        </div>
      </article>
      <aside class="detail-side-column"><article class="panel report-meta-card"><div class="panel__header"><h3>报告元数据</h3><Info :size="17" /></div><dl><div><dt>报告版本</dt><dd>v1 · DRAFT</dd></div><div><dt>内容哈希</dt><dd class="mono">1d745579…c236c4e</dd></div><div><dt>生成方式</dt><dd>确定性模板</dd></div><div><dt>引用证据</dt><dd>4 条</dd></div><div><dt>审核人</dt><dd>等待人工复核</dd></div></dl></article><article class="panel report-note-card"><MessageSquareText :size="20" /><h3>为什么是草稿？</h3><p>高风险任务必须经过人工复核。复核通过后，Agent 从 LangGraph 检查点恢复，生成并持久化最终报告。</p></article></aside>
    </section>

    <Teleport to="body">
      <Transition name="modal-fade">
        <div v-if="reviewOpen" class="modal-backdrop" @click.self="reviewOpen = false">
          <section class="review-modal" role="dialog" aria-modal="true" aria-labelledby="review-title">
            <header><div><span class="modal-icon"><UserRoundCheck :size="21" /></span><div><p>HUMAN REVIEW</p><h2 id="review-title">提交人工复核意见</h2></div></div><button class="icon-button" @click="reviewOpen = false"><X :size="19" /></button></header>
            <div class="modal-risk-summary"><AlertTriangle :size="19" /><p>此任务包含 <strong>3 项高风险异常</strong>。你的决定会写入审计日志，并作为 Agent 恢复执行的输入。</p></div>
            <div class="decision-options">
              <button :class="{ selected: reviewAction === 'APPROVE' }" @click="reviewAction = 'APPROVE'"><span><Check :size="18" /></span><div><strong>批准并继续</strong><small>确认风险已核对，允许 Agent 生成报告</small></div></button>
              <button :class="{ selected: reviewAction === 'REJECT', reject: true }" @click="reviewAction = 'REJECT'"><span><X :size="18" /></span><div><strong>拒绝并终止</strong><small>任务进入 CANCELLED，保留当前执行现场</small></div></button>
            </div>
            <label class="review-comment"><span>复核意见 <b>必填</b></span><textarea v-model="reviewComment" rows="4"></textarea><small>{{ reviewComment.length }} / 1000</small></label>
            <div class="review-audit-note"><Fingerprint :size="16" /><span>操作将记录当前用户、时间、任务版本与 Correlation ID</span></div>
            <footer><button class="button button--secondary" @click="reviewOpen = false">取消</button><button class="button button--primary" :disabled="!reviewComment.trim()" @click="submitReview">确认提交 <ArrowRight :size="16" /></button></footer>
          </section>
        </div>
      </Transition>
    </Teleport>
  </div>
</template>
