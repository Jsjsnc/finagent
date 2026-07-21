export type RiskLevel = 'LOW' | 'MEDIUM' | 'HIGH'

export type AuditState =
  | 'UPLOADED'
  | 'PARSED'
  | 'VALIDATED'
  | 'ANALYZED'
  | 'POLICY_CHECKED'
  | 'WAITING_FOR_HUMAN'
  | 'REPORT_GENERATED'
  | 'COMPLETED'
  | 'CANCELLED'
  | 'FAILED'

export interface AuditTask {
  id: number
  code: string
  name: string
  fileName: string
  fileVersion: number
  department: string
  period: string
  state: AuditState
  risk: RiskLevel | null
  anomalyCount: number | null
  amount: string
  owner: string
  updatedAt: string
  progress: number
}

export interface ToolRun {
  name: string
  label: string
  description: string
  status: 'SUCCESS' | 'FAILED' | 'RUNNING' | 'WAITING' | 'SKIPPED'
  duration: string
  result: string
  input?: string
}

export interface Evidence {
  id: number
  type: 'RULE' | 'HISTORY' | 'SOURCE'
  title: string
  source: string
  excerpt: string
  severity: RiskLevel
}

export interface FinancialFile {
  id: number
  name: string
  code: string
  latestVersion: number
  size: string
  owner: string
  department: string
  updatedAt: string
  status: 'READY' | 'PROCESSING' | 'FAILED'
  versions: number
}

export interface OperationLog {
  id: number
  actor: string
  action: string
  resource: string
  resourceId: string
  result: 'SUCCESS' | 'FAILED'
  ip: string
  time: string
  correlationId: string
}
