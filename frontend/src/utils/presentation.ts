import type {
  AuditReportDto,
  AuditTaskSummaryDto,
  AgentExecutionStatus,
  OperationLogDto,
  TaskStateHistoryDto,
} from '../api/types'
import type { AuditState, AuditTask, OperationLog, RiskLevel } from '../types/domain'

const progressByState: Record<string, number> = {
  UPLOADED: 12,
  PARSED: 25,
  VALIDATED: 38,
  ANALYZED: 55,
  POLICY_CHECKED: 70,
  WAITING_FOR_HUMAN: 78,
  REPORT_GENERATED: 92,
  COMPLETED: 100,
  CANCELLED: 100,
  FAILED: 100,
}

const lifecycleLabels: Record<AuditState, string> = {
  UPLOADED: '文件上传',
  PARSED: '解析完成',
  VALIDATED: '字段校验',
  ANALYZED: '异常分析',
  POLICY_CHECKED: '制度核对',
  WAITING_FOR_HUMAN: '人工复核',
  REPORT_GENERATED: '生成报告',
  COMPLETED: '任务完成',
  CANCELLED: '任务终止',
  FAILED: '执行失败',
}

const plannedTails: Partial<Record<AuditState, AuditState[]>> = {
  UPLOADED: ['PARSED', 'VALIDATED', 'ANALYZED', 'POLICY_CHECKED', 'REPORT_GENERATED', 'COMPLETED'],
  PARSED: ['VALIDATED', 'ANALYZED', 'POLICY_CHECKED', 'REPORT_GENERATED', 'COMPLETED'],
  VALIDATED: ['ANALYZED', 'POLICY_CHECKED', 'REPORT_GENERATED', 'COMPLETED'],
  ANALYZED: ['POLICY_CHECKED', 'REPORT_GENERATED', 'COMPLETED'],
  WAITING_FOR_HUMAN: ['POLICY_CHECKED', 'REPORT_GENERATED', 'COMPLETED'],
  POLICY_CHECKED: ['REPORT_GENERATED', 'COMPLETED'],
  REPORT_GENERATED: ['COMPLETED'],
}

export interface AuditLifecycleStep {
  key: AuditState
  label: string
  reachedAt: string | null
  status: 'completed' | 'active' | 'pending'
}

export function shouldPollAgentExecution(
  status: AgentExecutionStatus | undefined,
  resumeRequested: boolean,
): boolean {
  if (!status) return false
  return ['PENDING', 'RUNNING'].includes(status) ||
    (resumeRequested && status === 'WAITING_FOR_HUMAN')
}

export function buildAuditLifecycle(
  currentState: AuditState,
  history: TaskStateHistoryDto[],
  riskLevel: RiskLevel | null,
): AuditLifecycleStep[] {
  const observedStates: AuditState[] = []
  for (const item of history) {
    if (!observedStates.includes(item.toState)) observedStates.push(item.toState)
  }
  if (!observedStates.includes(currentState)) observedStates.push(currentState)

  const plannedTail = [...(plannedTails[currentState] || [])]
  if (currentState === 'ANALYZED' && riskLevel === 'HIGH') {
    plannedTail.unshift('WAITING_FOR_HUMAN')
  }

  const displayStates = [...observedStates]
  for (const state of plannedTail) {
    if (!displayStates.includes(state)) displayStates.push(state)
  }

  return displayStates.map((state) => {
    const reached = [...history].reverse().find((item) => item.toState === state)
    return {
      key: state,
      label: lifecycleLabels[state],
      reachedAt: reached?.createdAt || null,
      status: state === currentState ? 'active' : observedStates.includes(state) ? 'completed' : 'pending',
    }
  })
}

export function formatDateTime(value?: string | null): string {
  if (!value) return '—'
  return new Intl.DateTimeFormat('zh-CN', {
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  }).format(new Date(value))
}

export function formatTime(value?: string | null): string {
  if (!value) return '—'
  return new Intl.DateTimeFormat('zh-CN', {
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
    hour12: false,
  }).format(new Date(value))
}

export function formatMoney(value?: number | null): string {
  if (value === undefined || value === null) return '—'
  return new Intl.NumberFormat('zh-CN', {
    style: 'currency',
    currency: 'CNY',
    minimumFractionDigits: 2,
  }).format(value)
}

export function formatBytes(value?: number | null): string {
  if (value === undefined || value === null) return '—'
  if (value < 1024) return `${value} B`
  if (value < 1024 * 1024) return `${(value / 1024).toFixed(1)} KB`
  return `${(value / 1024 / 1024).toFixed(1)} MB`
}

export function taskCode(id: number): string {
  return `TASK-${String(id).padStart(6, '0')}`
}

export function toAuditTask(dto: AuditTaskSummaryDto, report?: AuditReportDto | null): AuditTask {
  return {
    id: dto.id,
    code: taskCode(dto.id),
    name: dto.taskName,
    fileName: dto.originalFileName,
    fileVersion: dto.fileVersionNumber,
    department: `文件 #${dto.fileId}`,
    period: '—',
    state: dto.currentState,
    risk: (report?.riskLevel || dto.riskLevel) as RiskLevel | null,
    anomalyCount: report?.anomalyCount ?? null,
    amount: formatMoney(report?.totalAmount),
    owner: dto.createdByName,
    updatedAt: formatDateTime(dto.updatedAt),
    progress: progressByState[dto.currentState] ?? 0,
  }
}

const operationLabels: Record<string, string> = {
  FILE_UPLOAD: '上传财务文件',
  FILE_VERSION_UPLOAD: '上传文件新版本',
  AUDIT_TASK_CREATE: '创建审核任务',
  AUDIT_TASK_TRANSITION: '更新任务状态',
  AGENT_EXECUTION_DISPATCH: '启动智能审核',
  HUMAN_REVIEW_SUBMIT: '提交人工复核',
}

export function toOperationLog(dto: OperationLogDto): OperationLog {
  return {
    id: dto.id,
    actor: dto.username || 'System / Agent',
    action: operationLabels[dto.operationType] || dto.operationType,
    resource: dto.resourceType,
    resourceId: dto.resourceId,
    result: dto.result === 'SUCCESS' ? 'SUCCESS' : 'FAILED',
    ip: dto.userId ? `用户 #${dto.userId}` : 'service',
    time: formatDateTime(dto.createdAt),
    correlationId: dto.correlationId || '—',
  }
}
