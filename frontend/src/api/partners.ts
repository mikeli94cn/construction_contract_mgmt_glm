import { http } from './http'
import type { PageDTO } from './types'
import { compactParams } from '../utils/format'

export type PartnerStatus = 'ACTIVE' | 'SUSPENDED' | 'BLACKLISTED'
export type PartnerType = 'SUPPLIER' | 'SUBCONTRACTOR' | 'CONSULTANT' | 'OWNER' | 'OTHER'

export const PARTNER_TYPES: PartnerType[] = ['SUPPLIER', 'SUBCONTRACTOR', 'CONSULTANT', 'OWNER', 'OTHER']
export const PARTNER_STATUSES: PartnerStatus[] = ['ACTIVE', 'SUSPENDED', 'BLACKLISTED']

export interface Partner {
  id: number
  code: string
  name: string
  type: PartnerType
  taxNo?: string | null
  legalRep?: string | null
  contactPhone?: string | null
  address?: string | null
  bankName?: string | null
  bankAccount?: string | null
  status: PartnerStatus
  /** True when the partner may be selected for new contracts (status ACTIVE). */
  contractable: boolean
  /** Whether the signed-in user may modify the partner. */
  canEdit: boolean
  organizationId: number
  version: number
  createdAt: string
  updatedAt: string
}

export interface PartnerContact {
  id: number
  name: string
  position?: string | null
  phone?: string | null
  email?: string | null
  isPrimary: boolean
  createdAt: string
}

export interface PartnerDetailsPayload {
  code: string
  name: string
  type: PartnerType
  taxNo?: string | null
  legalRep?: string | null
  contactPhone?: string | null
  address?: string | null
  bankName?: string | null
  bankAccount?: string | null
}

// A type alias (not an interface) so that it can be passed through compactParams' index signature.
export type PartnerSearchParams = {
  keyword?: string
  type?: PartnerType
  status?: PartnerStatus
  page?: number
  size?: number
}

export function searchPartners(params: PartnerSearchParams = {}): Promise<PageDTO<Partner>> {
  return http.get<PageDTO<Partner>>('/partners', { params: compactParams(params) }).then((r) => r.data)
}

export function getPartner(id: string | number): Promise<Partner> {
  return http.get<Partner>(`/partners/${id}`).then((r) => r.data)
}

export function createPartner(payload: PartnerDetailsPayload): Promise<Partner> {
  return http.post<Partner>('/partners', payload).then((r) => r.data)
}

/** Full update; `version` is the optimistic-locking token of the loaded partner. */
export function updatePartner(
  id: string | number,
  payload: PartnerDetailsPayload & { version: number }
): Promise<Partner> {
  return http.put<Partner>(`/partners/${id}`, payload).then((r) => r.data)
}

export function updatePartnerStatus(id: string | number, status: PartnerStatus): Promise<Partner> {
  return http.put<Partner>(`/partners/${id}/status`, { status }).then((r) => r.data)
}

export function listContacts(partnerId: string | number): Promise<PartnerContact[]> {
  return http.get<PartnerContact[]>(`/partners/${partnerId}/contacts`).then((r) => r.data)
}

export function addContact(
  partnerId: string | number,
  payload: { name: string; position?: string | null; phone?: string | null; email?: string | null; isPrimary?: boolean }
): Promise<PartnerContact> {
  return http.post<PartnerContact>(`/partners/${partnerId}/contacts`, payload).then((r) => r.data)
}

export function updateContact(
  partnerId: string | number,
  contactId: number,
  payload: { name: string; position?: string | null; phone?: string | null; email?: string | null; isPrimary?: boolean }
): Promise<PartnerContact> {
  return http.put<PartnerContact>(`/partners/${partnerId}/contacts/${contactId}`, payload).then((r) => r.data)
}

export function removeContact(partnerId: string | number, contactId: number): Promise<void> {
  return http.delete(`/partners/${partnerId}/contacts/${contactId}`).then(() => undefined)
}
