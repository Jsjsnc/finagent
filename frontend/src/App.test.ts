import { mount } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'

import RiskBadge from './components/RiskBadge.vue'
import { evidence, tasks, toolRuns } from './data/demo'

describe('FinAgent frontend showcase', () => {
  it('keeps the demo story aligned with the implemented agent workflow', () => {
    const highRiskTask = tasks.find((task) => task.id === 3)

    expect(highRiskTask?.state).toBe('WAITING_FOR_HUMAN')
    expect(highRiskTask?.risk).toBe('HIGH')
    expect(toolRuns).toHaveLength(8)
    expect(toolRuns.at(-1)?.name).toBe('generate_report')
    expect(toolRuns.at(-1)?.status).toBe('WAITING')
    expect(evidence.some((item) => item.type === 'RULE')).toBe(true)
  })

  it('renders a localized risk badge', () => {
    const wrapper = mount(RiskBadge, { props: { level: 'HIGH', dot: true } })

    expect(wrapper.text()).toContain('高风险')
    expect(wrapper.find('.risk-badge__dot').exists()).toBe(true)
  })
})
