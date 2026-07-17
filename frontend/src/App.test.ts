import { mount } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'

import App from './App.vue'

describe('App', () => {
  it('shows the current project phase and both backend services', () => {
    const wrapper = mount(App)

    expect(wrapper.text()).toContain('FinAgent')
    expect(wrapper.text()).toContain('Phase 0')
    expect(wrapper.text()).toContain('Java 业务平台')
    expect(wrapper.text()).toContain('Python Agent 服务')
  })
})

