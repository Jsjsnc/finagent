import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiClientError } from '../api/http'
import TaskDetailView from './TaskDetailView.vue'

const apiMocks = vi.hoisted(() => ({
  getTask: vi.fn(),
  getExecution: vi.fn(),
  getToolCalls: vi.fn(),
  getReviewContext: vi.fn(),
  getLatestReport: vi.fn(),
}))

vi.mock('vue-router', () => ({
  useRoute: () => ({ params: { id: '10' } }),
}))

vi.mock('../stores/auth', () => ({
  authStore: {
    hasPermission: () => true,
  },
}))

vi.mock('../api', () => ({
  taskApi: { get: apiMocks.getTask },
  executionApi: {
    get: apiMocks.getExecution,
    toolCalls: apiMocks.getToolCalls,
    reviewContext: apiMocks.getReviewContext,
    start: vi.fn(),
  },
  reportApi: { latest: apiMocks.getLatestReport },
  fileApi: { download: vi.fn() },
  reviewApi: { submit: vi.fn() },
}))

describe('TaskDetailView human review', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('keeps the review context when the final report does not exist yet', async () => {
    apiMocks.getTask.mockResolvedValue({
      task: {
        id: 10,
        taskName: '高风险费用复核',
        fileId: 3,
        fileVersionId: 8,
        fileVersionNumber: 1,
        originalFileName: 'expense-review.xlsx',
        currentState: 'WAITING_FOR_HUMAN',
        riskLevel: 'HIGH',
        version: 6,
        createdBy: 1,
        createdByName: '系统管理员',
        createdAt: '2026-07-23T12:00:00Z',
        updatedAt: '2026-07-23T12:01:00Z',
      },
      stateHistory: [{
        id: 1,
        fromState: 'POLICY_CHECKED',
        toState: 'WAITING_FOR_HUMAN',
        reasonCode: 'COMPLIANCE_REVIEW_REQUIRED',
        detail: '发现费用合规异常',
        actorType: 'AGENT',
        actorId: 'agent',
        createdAt: '2026-07-23T12:01:00Z',
      }],
    })
    apiMocks.getExecution.mockResolvedValue({
      id: 5,
      auditTaskId: 10,
      requestMessageId: 'request-1',
      agentRunId: 'run-10',
      status: 'WAITING_FOR_HUMAN',
      stage: 'POLICY_CHECKED',
      riskLevel: 'HIGH',
      auditPassed: false,
      waitReason: 'COMPLIANCE_REVIEW_REQUIRED',
      errorCode: null,
      errorMessage: null,
      correlationId: 'correlation-1',
      version: 4,
      requestedAt: '2026-07-23T12:00:00Z',
      updatedAt: '2026-07-23T12:01:00Z',
      completedAt: null,
    })
    apiMocks.getToolCalls.mockResolvedValue({ runId: 'run-10', items: [] })
    apiMocks.getReviewContext.mockResolvedValue({
      fileName: 'expense-review.xlsx',
      fileSha256: 'a'.repeat(64),
      parsed: {
        sheetName: '费用明细',
        sourceColumns: ['金额'],
        columns: ['amount'],
        rows: [{ sourceRow: 2, values: { amount: 12000 } }],
      },
      validationIssues: [],
      findings: [{
        code: 'HIGH_AMOUNT',
        severity: 'ERROR',
        message: '单笔金额超过大额费用阈值',
        rowNumber: 2,
        field: 'amount',
        value: 12000,
        findingId: 'finding-1',
        sheetName: '费用明细',
        cellReference: 'A2',
        relatedRows: [2],
        expectedValue: '小于 10000',
      }],
      history: { records: [] },
      policy: { citations: [] },
      explanation: { summary: '需要人工复核' },
    })
    apiMocks.getLatestReport.mockRejectedValue(new ApiClientError(404, {
      code: 'REPORT_NOT_FOUND',
      message: '报告尚未生成',
    }))

    const wrapper = mount(TaskDetailView, {
      global: {
        stubs: {
          RouterLink: { template: '<a><slot /></a>' },
        },
      },
    })
    await flushPromises()

    expect(apiMocks.getReviewContext).toHaveBeenCalledWith(10)
    expect(apiMocks.getLatestReport).toHaveBeenCalledWith(10)
    expect(wrapper.find('.human-review-workspace').exists()).toBe(true)
    expect(wrapper.text()).toContain('expense-review.xlsx')
    expect(wrapper.text()).toContain('单笔金额超过大额费用阈值')
  })

  it('moves to the next finding after a verdict and can filter completed findings', async () => {
    apiMocks.getTask.mockResolvedValue({
      task: {
        id: 10,
        taskName: '批量异常费用复核',
        fileId: 3,
        fileVersionId: 8,
        fileVersionNumber: 1,
        originalFileName: 'expense-review.xlsx',
        currentState: 'WAITING_FOR_HUMAN',
        riskLevel: 'HIGH',
        version: 6,
        createdBy: 1,
        createdByName: '系统管理员',
        createdAt: '2026-07-23T12:00:00Z',
        updatedAt: '2026-07-23T12:01:00Z',
      },
      stateHistory: [],
    })
    apiMocks.getExecution.mockResolvedValue({
      id: 5,
      auditTaskId: 10,
      requestMessageId: 'request-1',
      agentRunId: 'run-10',
      status: 'WAITING_FOR_HUMAN',
      stage: 'POLICY_CHECKED',
      riskLevel: 'HIGH',
      auditPassed: false,
      waitReason: 'COMPLIANCE_REVIEW_REQUIRED',
      errorCode: null,
      errorMessage: null,
      correlationId: 'correlation-1',
      version: 4,
      requestedAt: '2026-07-23T12:00:00Z',
      updatedAt: '2026-07-23T12:01:00Z',
      completedAt: null,
    })
    apiMocks.getToolCalls.mockResolvedValue({ runId: 'run-10', items: [] })
    apiMocks.getReviewContext.mockResolvedValue({
      fileName: 'expense-review.xlsx',
      fileSha256: 'a'.repeat(64),
      parsed: {
        sheetName: '费用明细',
        sourceColumns: ['金额', '发票号'],
        columns: ['amount', 'invoice_number'],
        rows: [
          { sourceRow: 2, values: { amount: 12000, invoice_number: 'INV-001' } },
          { sourceRow: 3, values: { amount: 500, invoice_number: '' } },
        ],
      },
      validationIssues: [],
      findings: [
        {
          code: 'HIGH_AMOUNT',
          severity: 'ERROR',
          message: '单笔金额超过大额费用阈值',
          rowNumber: 2,
          field: 'amount',
          value: 12000,
          findingId: 'finding-1',
          sheetName: '费用明细',
          cellReference: 'A2',
          relatedRows: [2],
          expectedValue: '小于 10000',
        },
        {
          code: 'MISSING_INVOICE',
          severity: 'ERROR',
          message: '缺少有效发票号码',
          rowNumber: 3,
          field: 'invoice_number',
          value: '',
          findingId: 'finding-2',
          sheetName: '费用明细',
          cellReference: 'B3',
          relatedRows: [3],
          expectedValue: '提供有效发票号码',
        },
      ],
      history: { records: [] },
      policy: { citations: [] },
      explanation: { summary: '需要逐项核对源数据。' },
    })
    apiMocks.getLatestReport.mockRejectedValue(new ApiClientError(404, {
      code: 'REPORT_NOT_FOUND',
      message: '报告尚未生成',
    }))

    const wrapper = mount(TaskDetailView, {
      global: {
        stubs: {
          RouterLink: { template: '<a><slot /></a>' },
        },
      },
    })
    await flushPromises()

    expect(wrapper.find('.current-finding-card').text()).toContain('HIGH_AMOUNT')
    await wrapper.find('.verdict-button--confirm').trigger('click')
    await flushPromises()
    expect(wrapper.find('.current-finding-card').text()).toContain('MISSING_INVOICE')
    expect(wrapper.find('.review-workbench-progress').text()).toContain('1 / 2')

    await wrapper.find('.review-mode-toggle').trigger('click')
    expect(wrapper.find('.review-mode-toggle').classes()).toContain('active')
    await wrapper.find('.verdict-button--false').trigger('click')
    await flushPromises()
    expect(wrapper.find('.review-navigation').text()).toContain('全部异常已判定')
    expect(wrapper.find('.review-workbench-progress').text()).toContain('2 / 2')
  })
})
