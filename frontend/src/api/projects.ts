import { http } from './http'
import type { PageDTO } from './types'
import { compactParams } from '../utils/format'

export type ProjectStatus = 'ACTIVE' | 'COMPLETED' | 'CANCELLED'
export type ProjectRole = 'MANAGER' | 'ENGINEER' | 'FINANCE' | 'VIEWER'

export const PROJECT_ROLES: ProjectRole[] = ['MANAGER', 'ENGINEER', 'FINANCE', 'VIEWER']

export interface Project {
  id: number
  code: string
  name: string
  owner?: string | null
  location?: string | null
  /** ISO date (YYYY-MM-DD) */
  startDate?: string | null
  plannedEndDate?: string | null
  status: ProjectStatus
  budgetAmount?: number | null
  budgetCurrency?: string | null
  description?: string | null
  organizationId: number
  /** Project role of the signed-in user (null when admin without membership). */
  myRole?: ProjectRole | null
  /** Whether the signed-in user may modify the project (admin or project manager). */
  canEdit: boolean
  version: number
  createdAt: string
  updatedAt: string
}

export interface ProjectMember {
  userId: number
  username?: string | null
  fullName?: string | null
  projectRole: ProjectRole
  userStatus?: string | null
  joinedAt?: string | null
}

export interface ProjectDetailsPayload {
  code: string
  name: string
  owner?: string | null
  location?: string | null
  startDate?: string | null
  plannedEndDate?: string | null
  budgetAmount?: number | null
  budgetCurrency?: string | null
  description?: string | null
}

// A type alias (not an interface) so that it can be passed through compactParams' index signature.
export type ProjectSearchParams = {
  keyword?: string
  status?: ProjectStatus
  page?: number
  size?: number
}

export function searchProjects(params: ProjectSearchParams = {}): Promise<PageDTO<Project>> {
  return http.get<PageDTO<Project>>('/projects', { params: compactParams(params) }).then((r) => r.data)
}

export function getProject(id: string | number): Promise<Project> {
  return http.get<Project>(`/projects/${id}`).then((r) => r.data)
}

export function createProject(payload: ProjectDetailsPayload): Promise<Project> {
  return http.post<Project>('/projects', payload).then((r) => r.data)
}

/** Full update; `version` is the optimistic-locking token of the loaded project. */
export function updateProject(
  id: string | number,
  payload: ProjectDetailsPayload & { version: number }
): Promise<Project> {
  return http.put<Project>(`/projects/${id}`, payload).then((r) => r.data)
}

export function updateProjectStatus(id: string | number, status: 'ACTIVE' | 'COMPLETED'): Promise<Project> {
  return http.put<Project>(`/projects/${id}/status`, { status }).then((r) => r.data)
}

/** DELETE = cancel (server refuses while contracts exist). */
export function cancelProject(id: string | number): Promise<void> {
  return http.delete(`/projects/${id}`).then(() => undefined)
}

export function listMembers(projectId: string | number): Promise<ProjectMember[]> {
  return http.get<ProjectMember[]>(`/projects/${projectId}/members`).then((r) => r.data)
}

export function addMember(
  projectId: string | number,
  userId: number,
  projectRole: ProjectRole
): Promise<ProjectMember> {
  return http
    .post<ProjectMember>(`/projects/${projectId}/members`, { userId, projectRole })
    .then((r) => r.data)
}

export function changeMemberRole(
  projectId: string | number,
  userId: number,
  projectRole: ProjectRole
): Promise<ProjectMember> {
  return http
    .put<ProjectMember>(`/projects/${projectId}/members/${userId}`, { projectRole })
    .then((r) => r.data)
}

export function removeMember(projectId: string | number, userId: number): Promise<void> {
  return http.delete(`/projects/${projectId}/members/${userId}`).then(() => undefined)
}
