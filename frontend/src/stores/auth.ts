import { computed, reactive } from 'vue'

import { authApi } from '../api'
import { sessionToken } from '../api/http'
import type { AuthenticatedUserDto } from '../api/types'

const state = reactive<{
  user: AuthenticatedUserDto | null
  initialized: boolean
  loading: boolean
}>({
  user: null,
  initialized: false,
  loading: false,
})

async function login(username: string, password: string) {
  state.loading = true
  try {
    const response = await authApi.login(username, password)
    sessionToken.set(response.accessToken)
    state.user = response.user
    state.initialized = true
    return response.user
  } finally {
    state.loading = false
  }
}

function logout() {
  sessionToken.clear()
  state.user = null
  state.initialized = true
}

async function ensureSession() {
  if (state.initialized) return state.user
  const token = sessionToken.get()
  if (!token) {
    state.initialized = true
    return null
  }
  try {
    state.user = await authApi.me()
  } catch {
    logout()
  } finally {
    state.initialized = true
  }
  return state.user
}

window.addEventListener('finagent:unauthorized', logout)

export const authStore = {
  state,
  user: computed(() => state.user),
  isAuthenticated: computed(() => Boolean(state.user && sessionToken.get())),
  hasPermission: (permission: string) => Boolean(state.user?.permissions.includes(permission)),
  login,
  logout,
  ensureSession,
}
