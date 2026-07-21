import { describe, expect, it } from 'vitest'

import type { TaskStateHistoryDto } from '../api/types'
import type { AuditState } from '../types/domain'
import { buildAuditLifecycle, shouldPollAgentExecution } from './presentation'

function history(states: AuditState[]): TaskStateHistoryDto[] {
  return states.map((toState, index) => ({
    id: index + 1,
    fromState: index === 0 ? null : states[index - 1],
    toState,
    reasonCode: 'TEST_TRANSITION',
    detail: null,
    actorType: 'SYSTEM',
    actorId: 'test',
    createdAt: `2026-07-21T00:00:0${index}Z`,
  }))
}

describe('buildAuditLifecycle', () => {
  it('keeps the persisted high-risk branch in its actual order', () => {
    const states: AuditState[] = [
      'UPLOADED',
      'PARSED',
      'VALIDATED',
      'ANALYZED',
      'WAITING_FOR_HUMAN',
      'POLICY_CHECKED',
      'REPORT_GENERATED',
      'COMPLETED',
    ]

    const result = buildAuditLifecycle('COMPLETED', history(states), 'HIGH')

    expect(result.map((step) => step.key)).toEqual(states)
    expect(result.at(-1)?.status).toBe('active')
    expect(result.slice(0, -1).every((step) => step.status === 'completed')).toBe(true)
  })

  it('predicts human review before policy retrieval for analyzed high-risk data', () => {
    const result = buildAuditLifecycle(
      'ANALYZED',
      history(['UPLOADED', 'PARSED', 'VALIDATED', 'ANALYZED']),
      'HIGH',
    )

    expect(result.map((step) => step.key)).toEqual([
      'UPLOADED',
      'PARSED',
      'VALIDATED',
      'ANALYZED',
      'WAITING_FOR_HUMAN',
      'POLICY_CHECKED',
      'REPORT_GENERATED',
      'COMPLETED',
    ])
  })

  it('does not invent a human-review node for a low-risk path', () => {
    const result = buildAuditLifecycle(
      'ANALYZED',
      history(['UPLOADED', 'PARSED', 'VALIDATED', 'ANALYZED']),
      'LOW',
    )

    expect(result.map((step) => step.key)).not.toContain('WAITING_FOR_HUMAN')
  })
})

describe('shouldPollAgentExecution', () => {
  it('keeps polling while a run is active or waiting for an accepted review to resume', () => {
    expect(shouldPollAgentExecution('PENDING', false)).toBe(true)
    expect(shouldPollAgentExecution('RUNNING', false)).toBe(true)
    expect(shouldPollAgentExecution('WAITING_FOR_HUMAN', false)).toBe(false)
    expect(shouldPollAgentExecution('WAITING_FOR_HUMAN', true)).toBe(true)
    expect(shouldPollAgentExecution('COMPLETED', true)).toBe(false)
  })
})
