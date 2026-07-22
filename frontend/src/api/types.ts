import type { AuditState, RiskLevel } from '../types/domain'

export interface AuthenticatedUserDto {
  id: number
  username: string
  displayName: string
  organizationId: number
  roles: string[]
  permissions: string[]
}

export interface LoginResponseDto {
  accessToken: string
  tokenType: string
  expiresInSeconds: number
  user: AuthenticatedUserDto
}

export interface ApiErrorDto {
  timestamp?: string
  status?: number
  code?: string
  message?: string
  path?: string
  fieldErrors?: Record<string, string>
}

export interface AuditTaskSummaryDto {
  id: number
  taskName: string
  fileId: number
  fileVersionId: number
  fileVersionNumber: number
  originalFileName: string
  currentState: AuditState
  riskLevel: RiskLevel | null
  version: number
  createdBy: number
  createdByName: string
  createdAt: string
  updatedAt: string
}

export interface TaskStateHistoryDto {
  id: number
  fromState: AuditState | null
  toState: AuditState
  reasonCode: string
  detail: string | null
  actorType: 'USER' | 'AGENT' | 'SYSTEM'
  actorId: string
  createdAt: string
}

export interface AuditTaskDetailDto {
  task: AuditTaskSummaryDto
  stateHistory: TaskStateHistoryDto[]
}

export interface FileSummaryDto {
  id: number
  originalName: string
  status: string
  latestVersion: number
  ownerUserId: number
  createdAt: string
  updatedAt: string
}

export interface FileVersionDto {
  id: number
  versionNumber: number
  originalName: string
  sha256: string
  sizeBytes: number
  contentType: string
  createdBy: number
  createdAt: string
  downloadUrl: string
}

export interface FileDetailDto {
  file: FileSummaryDto
  versions: FileVersionDto[]
}

export interface FileUploadResponseDto {
  uploadAttemptId: number
  fileId: number
  fileVersionId: number
  versionNumber: number
  originalName: string
  sha256: string
  sizeBytes: number
  contentType: string
}

export interface FileUploadAttemptDto {
  id: number
  userId: number
  requestedFileId: number | null
  resultFileId: number | null
  resultFileVersionId: number | null
  originalName: string
  contentType: string
  reportedSizeBytes: number
  status: string
  errorCode: string | null
  errorMessage: string | null
  startedAt: string
  completedAt: string | null
}

export type AgentExecutionStatus =
  | 'PENDING'
  | 'RUNNING'
  | 'WAITING_FOR_HUMAN'
  | 'COMPLETED'
  | 'FAILED'
  | 'CANCELLED'

export interface AgentExecutionDto {
  id: number
  auditTaskId: number
  requestMessageId: string
  agentRunId: string | null
  status: AgentExecutionStatus
  stage: Exclude<AuditState, 'WAITING_FOR_HUMAN' | 'COMPLETED' | 'FAILED' | 'CANCELLED'>
  riskLevel: RiskLevel | null
  auditPassed: boolean | null
  waitReason: string | null
  errorCode: string | null
  errorMessage: string | null
  correlationId: string
  version: number
  requestedAt: string
  updatedAt: string
  completedAt: string | null
}

export interface AgentToolCallDto {
  sequence: number
  toolName: string
  attempt: number
  status: 'SUCCEEDED' | 'FAILED'
  durationMs: number
  inputRef: string
  outputRef: string | null
  error: { code: string; message: string; retryable: boolean } | null
  startedAt: string
  finishedAt: string
}

export interface AgentToolCallListDto {
  runId: string
  items: AgentToolCallDto[]
}

export interface AgentFindingDto {
  code: string
  severity: 'INFO' | 'WARNING' | 'ERROR' | 'BLOCKER'
  message: string
  rowNumber: number | null
  field: string | null
  value: unknown
  findingId: string | null
  sheetName: string | null
  cellReference: string | null
  relatedRows: number[]
  expectedValue: unknown
}

export interface AgentReviewContextDto {
  fileName: string
  fileSha256: string
  parsed: {
    sheetName: string
    sourceColumns: string[]
    columns: string[]
    rows: Array<{ sourceRow: number; values: Record<string, unknown> }>
  } | null
  validationIssues: AgentFindingDto[]
  findings: AgentFindingDto[]
  history: {
    records: Array<{
      taskId: number
      taskName: string
      riskLevel: RiskLevel | null
      finalState: string
      reportVersion: number
      totalAmount: number
      anomalyCount: number
      completedAt: string
    }>
  } | null
  policy: {
    citations: Array<{
      citationId: string
      policyId: string
      policyTitle: string
      sectionId: string
      sectionTitle: string
      excerpt: string
      score: number
    }>
  } | null
  explanation: { summary: string } | null
}

export interface ReportEvidenceDto {
  sequence: number
  evidenceType: string
  sourceRef: string
  title: string
  excerpt: string
}

export interface AuditReportDto {
  id: number
  taskId: number
  versionNumber: number
  title: string
  executiveSummary: string
  riskLevel: RiskLevel
  auditPassed: boolean
  rowCount: number
  totalAmount: number
  anomalyCount: number
  markdown: string
  contentSha256: string
  provider: string
  model: string
  agentRunId: string
  evidence: ReportEvidenceDto[]
  createdAt: string
}

export interface OperationLogDto {
  id: number
  userId: number | null
  username: string | null
  operationType: string
  resourceType: string
  resourceId: string
  result: string
  detail: Record<string, unknown>
  correlationId: string | null
  createdAt: string
}

export interface HumanReviewResponseDto {
  id: number
  taskId: number
  commandMessageId: string
  action: 'APPROVE' | 'REJECT' | 'COMPLETE_REVIEW'
  comment: string
  reviewerId: number
  reviewerName: string
  correlationId: string
  createdAt: string
}

export interface PolicyVersionDto {
  id: number
  versionNumber: number
  contentMarkdown: string
  effectiveFrom: string | null
  expiresOn: string | null
  changeSummary: string | null
  createdBy: number
  createdByName: string
  createdAt: string
}

export interface PolicyDocumentDto {
  id: number
  policyCode: string
  title: string
  category: string
  status: 'DRAFT' | 'PUBLISHED' | 'INACTIVE'
  currentVersionNumber: number
  version: number
  createdAt: string
  updatedAt: string
  versions: PolicyVersionDto[]
}

export interface ComplianceSettingDto {
  key: string
  displayName: string
  value: string
  valueType: 'INTEGER' | 'DECIMAL' | 'STRING'
  description: string | null
  updatedBy: number | null
  updatedByName: string | null
  version: number
  updatedAt: string
}

export interface AccessPermissionDto {
  code: string
  name: string
  description: string | null
}

export interface AccessRoleDto {
  id: number
  code: string
  name: string
  description: string | null
  permissions: AccessPermissionDto[]
}

export interface AccessUserDto {
  id: number
  username: string
  displayName: string
  email: string | null
  status: string
  roles: string[]
  version: number
}
