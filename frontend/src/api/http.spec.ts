import axios, { AxiosError, type AxiosAdapter, type AxiosResponse, type InternalAxiosRequestConfig } from 'axios'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { http } from './http'
import { tokenStorage } from './tokens'

interface StubResponse {
  status: number
  data?: unknown
}

type Handler = (config: InternalAxiosRequestConfig) => StubResponse

const calls: string[] = []
let handler: Handler = () => ({ status: 200, data: {} })

function describeCall(config: InternalAxiosRequestConfig): string {
  const auth = config.headers.get('Authorization') ?? '-'
  return `${String(config.method).toLowerCase()} ${config.url ?? ''} ${auth}`
}

/**
 * Custom axios adapter: records every call and lets each test script the responses.
 * Axios still runs its real interceptors, validateStatus and error objects.
 */
const stubAdapter: AxiosAdapter = (config) => {
  calls.push(describeCall(config))
  const response = handler(config)
  const result = { data: response.data, status: response.status, statusText: '', headers: {}, config, request: {} }
  const accepted = config.validateStatus ? config.validateStatus(response.status) : response.status < 400
  if (accepted) {
    return Promise.resolve(result as AxiosResponse)
  }
  const code = response.status >= 500 ? AxiosError.ERR_BAD_RESPONSE : AxiosError.ERR_BAD_REQUEST
  return Promise.reject(new AxiosError(`Request failed with status code ${response.status}`, code, config, {}, result as AxiosResponse))
}

function unauthorized(): StubResponse {
  return { status: 401, data: { code: 'UNAUTHORIZED', status: 401 } }
}

beforeEach(() => {
  calls.length = 0
  handler = () => ({ status: 200, data: {} })
  http.defaults.adapter = stubAdapter
  axios.defaults.adapter = stubAdapter // the refresh call goes through the global axios instance
  tokenStorage.clear()
  // jsdom cannot navigate; the redirect after a failed refresh logs a console error
  vi.spyOn(console, 'error').mockImplementation(() => {})
})

afterEach(() => {
  vi.restoreAllMocks()
  tokenStorage.clear()
})

describe('http client', () => {
  it('attaches the stored access token as a bearer header', async () => {
    tokenStorage.save('token-1', 'refresh-1')

    await http.get('/projects')

    expect(calls).toEqual(['get /projects Bearer token-1'])
  })

  it('does not send an authorization header without a token', async () => {
    await http.post('/auth/login', { username: 'a', password: 'b' })

    expect(calls).toEqual(['post /auth/login -'])
  })

  it('turns problem+json responses into a plain ApiError', async () => {
    handler = () => ({ status: 403, data: { code: 'FORBIDDEN', detail: 'nope', status: 403 } })

    await expect(http.get('/projects/1')).rejects.toMatchObject({ code: 'FORBIDDEN', status: 403, detail: 'nope' })
  })

  it('maps a transport failure without response to INTERNAL_ERROR', async () => {
    http.defaults.adapter = (config) => Promise.reject(new AxiosError('Network Error', AxiosError.ERR_NETWORK, config))

    await expect(http.get('/projects')).rejects.toMatchObject({ code: 'INTERNAL_ERROR', status: 500 })
  })

  it('never tries to refresh a rejected login', async () => {
    handler = () => ({ status: 401, data: { code: 'INVALID_CREDENTIALS', status: 401 } })

    await expect(http.post('/auth/login', { username: 'a', password: 'wrong' })).rejects.toMatchObject({
      code: 'INVALID_CREDENTIALS'
    })
    expect(calls.filter((c) => c.includes('/auth/refresh'))).toHaveLength(0)
  })

  it('refreshes an expired access token once and retries the original request', async () => {
    tokenStorage.save('expired', 'refresh-1')
    handler = (config) => {
      if (config.url === '/api/v1/auth/refresh') {
        return { status: 200, data: { accessToken: 'fresh', refreshToken: 'refresh-2' } }
      }
      return config.headers.get('Authorization') === 'Bearer fresh' ? { status: 200, data: { ok: true } } : unauthorized()
    }

    const response = await http.get('/projects')

    expect(response.data).toEqual({ ok: true })
    expect(calls).toEqual([
      'get /projects Bearer expired',
      'post /api/v1/auth/refresh -',
      'get /projects Bearer fresh'
    ])
    expect(tokenStorage.getAccessToken()).toBe('fresh')
    expect(tokenStorage.getRefreshToken()).toBe('refresh-2')
  })

  it('shares a single refresh between concurrent expired requests', async () => {
    tokenStorage.save('expired', 'refresh-1')
    handler = (config) => {
      if (config.url === '/api/v1/auth/refresh') {
        return { status: 200, data: { accessToken: 'fresh', refreshToken: 'refresh-2' } }
      }
      return config.headers.get('Authorization') === 'Bearer fresh' ? { status: 200, data: { ok: true } } : unauthorized()
    }

    const [a, b] = await Promise.all([http.get('/a'), http.get('/b')])

    expect(a.data).toEqual({ ok: true })
    expect(b.data).toEqual({ ok: true })
    expect(calls.filter((c) => c.includes('/auth/refresh'))).toHaveLength(1)
  })

  it('gives up without a refresh token and clears the session', async () => {
    // access token present but the refresh token is missing
    tokenStorage.save('expired', '')
    handler = () => unauthorized()

    await expect(http.get('/projects')).rejects.toMatchObject({ code: 'UNAUTHORIZED' })
    expect(calls.filter((c) => c.includes('/auth/refresh'))).toHaveLength(0)
  })

  it('clears the session when the refresh itself is rejected', async () => {
    tokenStorage.save('expired', 'refresh-1')
    handler = (config) =>
      config.url === '/api/v1/auth/refresh' ? { status: 401, data: { code: 'UNAUTHORIZED' } } : unauthorized()

    await expect(http.get('/projects')).rejects.toMatchObject({ code: 'UNAUTHORIZED' })
    expect(tokenStorage.getAccessToken()).toBeNull()
    expect(tokenStorage.getRefreshToken()).toBeNull()
  })
})
