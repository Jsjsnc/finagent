import { apiDownload, apiRequest, correlationId } from './http'
import type {
  AgentExecutionDto,
  AgentReviewContextDto,
  AgentToolCallListDto,
  AuditReportDto,
  AuditTaskDetailDto,
  AuditTaskSummaryDto,
  AuthenticatedUserDto,
  FileDetailDto,
  FileSummaryDto,
  FileUploadAttemptDto,
  FileUploadResponseDto,
  HumanReviewResponseDto,
  LoginResponseDto,
  OperationLogDto,
  PolicyDocumentDto,
  ComplianceSettingDto,
  AccessRoleDto,
  AccessUserDto,
} from './types'

export const authApi = {
  login: (username: string, password: string) =>
    apiRequest<LoginResponseDto>(
      '/auth/login',
      { method: 'POST', body: JSON.stringify({ username, password }) },
      { anonymous: true },
    ),
  me: () => apiRequest<AuthenticatedUserDto>('/auth/me'),
}

export const taskApi = {
  list: () => apiRequest<AuditTaskSummaryDto[]>('/audit-tasks'),
  get: (taskId: number) => apiRequest<AuditTaskDetailDto>(`/audit-tasks/${taskId}`),
  create: (fileVersionId: number, taskName: string) =>
    apiRequest<AuditTaskDetailDto>('/audit-tasks', {
      method: 'POST',
      body: JSON.stringify({ fileVersionId, taskName }),
      headers: { 'X-Correlation-ID': correlationId() },
    }),
}

export const fileApi = {
  list: () => apiRequest<FileSummaryDto[]>('/files'),
  get: (fileId: number) => apiRequest<FileDetailDto>(`/files/${fileId}`),
  attempts: () => apiRequest<FileUploadAttemptDto[]>('/files/upload-attempts'),
  upload: (file: File, fileId?: number) => {
    const body = new FormData()
    body.append('file', file)
    const path = fileId ? `/files/${fileId}/versions` : '/files'
    return apiRequest<FileUploadResponseDto>(path, { method: 'POST', body })
  },
  download: (downloadUrl: string) => apiDownload(downloadUrl.replace(/^\/api\/v1/, '')),
}

export const executionApi = {
  get: (taskId: number) => apiRequest<AgentExecutionDto>(`/audit-tasks/${taskId}/agent-execution`),
  start: (taskId: number) =>
    apiRequest<AgentExecutionDto>(`/audit-tasks/${taskId}/agent-execution`, {
      method: 'POST',
      headers: { 'X-Correlation-ID': correlationId() },
    }),
  toolCalls: async (taskId: number) => {
    type CompatibleToolCall = AgentToolCallListDto['items'][number] & {
      tool_name?: string
      duration_ms?: number
      input_ref?: string
      output_ref?: string | null
      started_at?: string
      finished_at?: string
    }
    const response = await apiRequest<AgentToolCallListDto & { run_id?: string }>(
      `/audit-tasks/${taskId}/agent-execution/tool-calls`,
    )
    return {
      runId: response.runId || response.run_id || '',
      items: (response.items as CompatibleToolCall[]).map((item) => ({
        ...item,
        toolName: item.toolName || item.tool_name || 'unknown_tool',
        durationMs: item.durationMs ?? item.duration_ms ?? 0,
        inputRef: item.inputRef || item.input_ref || '',
        outputRef: item.outputRef ?? item.output_ref ?? null,
        startedAt: item.startedAt || item.started_at || '',
        finishedAt: item.finishedAt || item.finished_at || '',
      })),
    } satisfies AgentToolCallListDto
  },
  reviewContext: async (taskId: number): Promise<AgentReviewContextDto> => {
    type WireIssue = {
      code: string; severity: AgentReviewContextDto['findings'][number]['severity']; message: string
      row_number: number | null; field: string | null; value: unknown; finding_id: string | null
      sheet_name: string | null; cell_reference: string | null; related_rows: number[]; expected_value: unknown
    }
    const raw = await apiRequest<any>(`/audit-tasks/${taskId}/agent-execution/review-context`)
    const issue = (item: WireIssue) => ({
      code: item.code, severity: item.severity, message: item.message,
      rowNumber: item.row_number, field: item.field, value: item.value,
      findingId: item.finding_id, sheetName: item.sheet_name,
      cellReference: item.cell_reference, relatedRows: item.related_rows || [],
      expectedValue: item.expected_value,
    })
    return {
      fileName: raw.file_name,
      fileSha256: raw.file_sha256,
      parsed: raw.parsed ? {
        sheetName: raw.parsed.sheet_name,
        sourceColumns: raw.parsed.source_columns,
        columns: raw.parsed.columns,
        rows: raw.parsed.rows.map((row: any) => ({ sourceRow: row.source_row, values: row.values })),
      } : null,
      validationIssues: (raw.validation_issues || []).map(issue),
      findings: (raw.findings || []).map(issue),
      history: raw.history ? {
        records: raw.history.records.map((item: any) => ({
          taskId: item.task_id, taskName: item.task_name, riskLevel: item.risk_level,
          finalState: item.final_state, reportVersion: item.report_version,
          totalAmount: item.total_amount, anomalyCount: item.anomaly_count,
          completedAt: item.completed_at,
        })),
      } : null,
      policy: raw.policy ? {
        citations: raw.policy.citations.map((item: any) => ({
          citationId: item.citation_id, policyId: item.policy_id,
          policyTitle: item.policy_title, sectionId: item.section_id,
          sectionTitle: item.section_title, excerpt: item.excerpt, score: item.score,
        })),
      } : null,
      explanation: raw.explanation ? { summary: raw.explanation.summary } : null,
    }
  },
}

export const reviewApi = {
  submit: (
    taskId: number,
    comment: string,
    expectedVersion: number,
    findingDecisions: Array<{ findingId: string; decision: 'CONFIRMED' | 'FALSE_POSITIVE'; comment?: string }>,
  ) =>
    apiRequest<HumanReviewResponseDto>(`/audit-tasks/${taskId}/human-reviews`, {
      method: 'POST',
      body: JSON.stringify({ action: 'COMPLETE_REVIEW', comment, expectedVersion, findingDecisions }),
      headers: { 'X-Correlation-ID': correlationId() },
    }),
}

export const reportApi = {
  latest: (taskId: number) => apiRequest<AuditReportDto>(`/audit-tasks/${taskId}/reports/latest`),
}

export const logApi = {
  list: () => apiRequest<OperationLogDto[]>('/operation-logs'),
}

export const policyApi = {
  list: () => apiRequest<PolicyDocumentDto[]>('/policies'),
  create: (payload: Record<string, unknown>) =>
    apiRequest<PolicyDocumentDto>('/policies', { method: 'POST', body: JSON.stringify(payload) }),
  addVersion: (policyId: number, payload: Record<string, unknown>) =>
    apiRequest<PolicyDocumentDto>(`/policies/${policyId}/versions`, {
      method: 'POST', body: JSON.stringify(payload),
    }),
}

export const settingApi = {
  list: () => apiRequest<ComplianceSettingDto[]>('/system-settings/compliance'),
  update: (key: string, value: string, expectedVersion: number) =>
    apiRequest<ComplianceSettingDto>(`/system-settings/compliance/${encodeURIComponent(key)}`, {
      method: 'PUT', body: JSON.stringify({ value, expectedVersion }),
    }),
}

export const accessApi = {
  users: () => apiRequest<AccessUserDto[]>('/access-management/users'),
  roles: () => apiRequest<AccessRoleDto[]>('/access-management/roles'),
  updateRoles: (userId: number, roleCodes: string[], expectedVersion: number) =>
    apiRequest<AccessUserDto>(`/access-management/users/${userId}/roles`, {
      method: 'PUT', body: JSON.stringify({ roleCodes, expectedVersion }),
    }),
}
