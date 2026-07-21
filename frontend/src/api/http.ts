import type { ApiErrorDto } from './types'

const TOKEN_KEY = 'finagent.accessToken'
const configuredBaseUrl = import.meta.env.VITE_API_BASE_URL || '/api/v1'
export const API_BASE_URL = configuredBaseUrl.replace(/\/$/, '')

export class ApiClientError extends Error {
  readonly status: number
  readonly code: string
  readonly fieldErrors: Record<string, string>

  constructor(status: number, payload?: ApiErrorDto) {
    super(payload?.message || `请求失败（HTTP ${status}）`)
    this.name = 'ApiClientError'
    this.status = status
    this.code = payload?.code || 'HTTP_ERROR'
    this.fieldErrors = payload?.fieldErrors || {}
  }
}

export const sessionToken = {
  get: () => window.sessionStorage.getItem(TOKEN_KEY),
  set: (token: string) => window.sessionStorage.setItem(TOKEN_KEY, token),
  clear: () => window.sessionStorage.removeItem(TOKEN_KEY),
}

async function parseError(response: Response): Promise<ApiErrorDto | undefined> {
  try {
    return (await response.json()) as ApiErrorDto
  } catch {
    return undefined
  }
}

export async function apiRequest<T>(
  path: string,
  init: RequestInit = {},
  options: { anonymous?: boolean } = {},
): Promise<T> {
  const headers = new Headers(init.headers)
  if (!(init.body instanceof FormData) && init.body !== undefined) {
    headers.set('Content-Type', 'application/json')
  }
  if (!options.anonymous) {
    const token = sessionToken.get()
    if (token) headers.set('Authorization', `Bearer ${token}`)
  }

  const response = await fetch(`${API_BASE_URL}${path}`, { ...init, headers })
  if (!response.ok) {
    const payload = await parseError(response)
    if (response.status === 401 && !options.anonymous) {
      sessionToken.clear()
      window.dispatchEvent(new CustomEvent('finagent:unauthorized'))
    }
    throw new ApiClientError(response.status, payload)
  }
  if (response.status === 204) return undefined as T
  return (await response.json()) as T
}

export async function apiDownload(path: string): Promise<Blob> {
  const token = sessionToken.get()
  const headers = new Headers()
  if (token) headers.set('Authorization', `Bearer ${token}`)
  const response = await fetch(`${API_BASE_URL}${path}`, { headers })
  if (!response.ok) throw new ApiClientError(response.status, await parseError(response))
  return response.blob()
}

export function correlationId(): string {
  return window.crypto?.randomUUID?.() || `web-${Date.now()}-${Math.random().toString(16).slice(2)}`
}
