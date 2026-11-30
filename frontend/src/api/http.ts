import axios from 'axios'
import { tokenStorage } from './tokens'

/**
 * HTTP client for `/api/v1`. Attaches the bearer token, transparently refreshes an
 * expired access token once, and renders all server failures as plain error objects
 * carrying the stable error code (see docs/ARCHITECTURE.md §5).
 */
export const http = axios.create({
  baseURL: '/api/v1',
  timeout: 15000
})

export interface ApiError {
  code: string
  detail?: string
  status: number
  errors?: Record<string, string>
}

interface ErrorResponse {
  code?: string
  detail?: string
  status?: number
  errors?: Record<string, string>
}

let refreshing: Promise<string | null> | null = null

async function refreshAccessToken(): Promise<string | null> {
  const refreshToken = tokenStorage.getRefreshToken()
  if (!refreshToken) return null
  try {
    // Bare axios call to avoid the interceptors of `http` (no recursion).
    const { data } = await axios.post('/api/v1/auth/refresh', { refreshToken })
    tokenStorage.save(data.accessToken, data.refreshToken)
    return data.accessToken as string
  } catch {
    return null
  }
}

http.interceptors.request.use((config) => {
  const token = tokenStorage.getAccessToken()
  if (token) {
    config.headers = config.headers ?? {}
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

http.interceptors.response.use(
  (response) => response,
  async (error) => {
    const original = error.config
    const status = error.response?.status
    const path = original?.url ?? ''

    if (
      status === 401 &&
      !path.includes('/auth/login') &&
      !path.includes('/auth/refresh') &&
      tokenStorage.getRefreshToken() &&
      !original._ccmRetried
    ) {
      original._ccmRetried = true
      refreshing = refreshing ?? refreshAccessToken().finally(() => (refreshing = null))
      const token = await refreshing
      if (token) {
        original.headers.Authorization = `Bearer ${token}`
        return http(original)
      }
      tokenStorage.clear()
      window.location.href = '/login'
    }

    const body: ErrorResponse = error.response?.data ?? {}
    const apiError: ApiError = {
      code: body.code ?? 'INTERNAL_ERROR',
      detail: body.detail,
      status: status ?? 500,
      errors: body.errors
    }
    return Promise.reject(apiError)
  }
)
