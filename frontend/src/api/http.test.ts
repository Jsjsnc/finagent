import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiClientError, apiRequest, sessionToken } from './http'

describe('API client and browser session', () => {
  beforeEach(() => {
    window.sessionStorage.clear()
  })

  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('attaches the session JWT to protected requests', async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => ({ id: 7 }),
    } satisfies Partial<Response>)
    vi.stubGlobal('fetch', fetchMock)
    sessionToken.set('test-jwt')

    await apiRequest<{ id: number }>('/audit-tasks/7')

    const request = fetchMock.mock.calls[0][1] as RequestInit
    expect(new Headers(request.headers).get('Authorization')).toBe('Bearer test-jwt')
  })

  it('does not attach credentials to anonymous login requests', async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => ({ accessToken: 'new-token' }),
    } satisfies Partial<Response>)
    vi.stubGlobal('fetch', fetchMock)
    sessionToken.set('stale-token')

    await apiRequest('/auth/login', { method: 'POST' }, { anonymous: true })

    const request = fetchMock.mock.calls[0][1] as RequestInit
    expect(new Headers(request.headers).has('Authorization')).toBe(false)
  })

  it('clears the session and broadcasts unauthorized responses', async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: false,
      status: 401,
      json: async () => ({ code: 'UNAUTHORIZED', message: '登录状态已失效' }),
    } satisfies Partial<Response>)
    vi.stubGlobal('fetch', fetchMock)
    sessionToken.set('expired-token')
    const unauthorized = vi.fn()
    window.addEventListener('finagent:unauthorized', unauthorized, { once: true })

    const request = apiRequest('/auth/me')

    await expect(request).rejects.toMatchObject({
      status: 401,
      code: 'UNAUTHORIZED',
      message: '登录状态已失效',
    })
    expect(sessionToken.get()).toBeNull()
    expect(unauthorized).toHaveBeenCalledOnce()
  })
})
