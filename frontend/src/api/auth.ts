import { http } from './http'

export interface TokenResponse {
  accessToken: string
  refreshToken: string
  tokenType: string
  expiresIn: number
}

export interface MeResponse {
  id: number
  username: string
  fullName: string
  email?: string | null
  phone?: string | null
  status: string
  organizationId: number
  organizationName?: string | null
  roles: string[]
}

export function login(username: string, password: string): Promise<TokenResponse> {
  return http.post<TokenResponse>('/auth/login', { username, password }).then((r) => r.data)
}

export function me(): Promise<MeResponse> {
  return http.get<MeResponse>('/auth/me').then((r) => r.data)
}
