import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { useAuthStore } from './auth'
import { tokenStorage } from '../api/tokens'
import type { MeResponse, TokenResponse } from '../api/auth'

// API layer is mocked: stores are tested against their contract with the API module.
vi.mock('../api/auth', () => ({
  login: vi.fn(),
  me: vi.fn()
}))

import * as authApi from '../api/auth'

const mockedLogin = vi.mocked(authApi.login)
const mockedMe = vi.mocked(authApi.me)

const tokens: TokenResponse = {
  accessToken: 'access-1',
  refreshToken: 'refresh-1',
  tokenType: 'Bearer',
  expiresIn: 1800
}

const profile: MeResponse = {
  id: 1,
  username: 'admin',
  fullName: 'System Administrator',
  status: 'ACTIVE',
  organizationId: 1,
  organizationName: 'Headquarters',
  roles: ['ADMIN']
}

beforeEach(() => {
  setActivePinia(createPinia())
  tokenStorage.clear()
  vi.clearAllMocks()
})

describe('auth store', () => {
  it('stores tokens and loads the profile on login', async () => {
    mockedLogin.mockResolvedValue(tokens)
    mockedMe.mockResolvedValue(profile)

    const auth = useAuthStore()
    await auth.login('admin', 'secret')

    expect(tokenStorage.getAccessToken()).toBe('access-1')
    expect(tokenStorage.getRefreshToken()).toBe('refresh-1')
    expect(auth.user?.username).toBe('admin')
    expect(auth.isAdmin).toBe(true)
  })

  it('is not admin without the ADMIN role', async () => {
    mockedLogin.mockResolvedValue(tokens)
    mockedMe.mockResolvedValue({ ...profile, roles: ['VIEWER'] })

    const auth = useAuthStore()
    await auth.login('viewer', 'secret')

    expect(auth.isAdmin).toBe(false)
  })

  it('clears tokens and profile on logout', async () => {
    mockedLogin.mockResolvedValue(tokens)
    mockedMe.mockResolvedValue(profile)

    const auth = useAuthStore()
    await auth.login('admin', 'secret')
    auth.logout()

    expect(tokenStorage.getAccessToken()).toBeNull()
    expect(auth.user).toBeNull()
    expect(auth.isAdmin).toBe(false)
  })
})
