import { http } from './http'
import type { PageDTO } from './types'

export interface User {
  id: number
  username: string
  fullName: string
  email?: string | null
  phone?: string | null
  status: string
  organizationId: number
  organizationName?: string | null
  roles: string[]
  version: number
  createdAt: string
  updatedAt: string
}

export interface UserCreateRequest {
  username: string
  password: string
  fullName: string
  email?: string
  phone?: string
  organizationId: number | null
  roleCodes: string[]
}

/** Minimal directory entry exposed to every signed-in user (member pickers). */
export interface UserDirectoryEntry {
  id: number
  username: string
  fullName: string
}

export type { PageDTO }

export interface Role {
  id: number
  code: string
  name: string
  description?: string | null
}

export interface Organization {
  id: number
  code: string
  name: string
  status: string
}

export function searchUsers(keyword: string | null, page = 0, size = 20): Promise<PageDTO<User>> {
  return http
    .get<PageDTO<User>>('/users', { params: { keyword: keyword ?? undefined, page, size } })
    .then((r) => r.data)
}

/** Active users of the caller's organization (id / username / full name only). */
export function searchUserDirectory(keyword: string, size = 20): Promise<PageDTO<UserDirectoryEntry>> {
  return http
    .get<PageDTO<UserDirectoryEntry>>('/users/directory', { params: { keyword: keyword || undefined, size } })
    .then((r) => r.data)
}

export function createUser(payload: UserCreateRequest): Promise<User> {
  return http.post<User>('/users', payload).then((r) => r.data)
}

export function updateUserStatus(id: number, status: 'ACTIVE' | 'INACTIVE'): Promise<User> {
  return http.put<User>(`/users/${id}/status`, { status }).then((r) => r.data)
}

export function listRoles(): Promise<Role[]> {
  return http.get<Role[]>('/roles').then((r) => r.data)
}

export function listOrganizations(page = 0, size = 50): Promise<PageDTO<Organization>> {
  return http.get<PageDTO<Organization>>('/organizations', { params: { page, size } }).then((r) => r.data)
}
