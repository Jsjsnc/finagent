import { apiDownload, apiRequest, correlationId } from './http'
import type {
  AgentExecutionDto,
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
}

export const reviewApi = {
  submit: (taskId: number, action: 'APPROVE' | 'REJECT', comment: string, expectedVersion: number) =>
    apiRequest<HumanReviewResponseDto>(`/audit-tasks/${taskId}/human-reviews`, {
      method: 'POST',
      body: JSON.stringify({ action, comment, expectedVersion }),
      headers: { 'X-Correlation-ID': correlationId() },
    }),
}

export const reportApi = {
  latest: (taskId: number) => apiRequest<AuditReportDto>(`/audit-tasks/${taskId}/reports/latest`),
}

export const logApi = {
  list: () => apiRequest<OperationLogDto[]>('/operation-logs'),
}
