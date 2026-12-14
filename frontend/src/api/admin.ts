import type { components } from './schema'
import { api, unwrap } from './client'

// Real moderator endpoints on main (#10, #15, #16). All require an active MODERATOR; the backend
// rechecks that on every request. Types come from the generated OpenAPI schema.

type Schemas = components['schemas']
export type PendingCompanyPage = Schemas['PendingCompanyPageResponse']
export type PendingCompany = Schemas['PendingCompanyResponse']
export type AuditPage = Schemas['AuditPageResponse']
export type AuditEvent = Schemas['AuditEventResponse']
export type RoleAssignment = Schemas['RoleAssignmentResponse']
export type RoleAssignmentRequest = Schemas['RoleAssignmentRequest']

// The assignable roles live in auth/roles.ts (ASSIGNABLE_ROLES), so tests that vi.mock() this
// module still see the real list.
const PAGE_SIZE = 20
export const getReviewQueue = (page = 0, reportedOnly = false) =>
  unwrap(
    api.GET('/api/admin/review-queue', {
      params: { query: { page, size: PAGE_SIZE, reportedOnly } },
    }),
  )

export const getPendingCompanies = (page = 0) =>
  unwrap(
    api.GET('/api/admin/organizations/pending', {
      params: { query: { page, size: PAGE_SIZE } },
    }),
  )

export const getModerationCase = (id: string) =>
  unwrap(api.GET('/api/admin/listings/{id}/moderation', { params: { path: { id } } }))

export const decideListing = (id: string, body: Schemas['ListingDecision']) =>
  unwrap(api.POST('/api/admin/listings/{id}/moderation', { params: { path: { id } }, body }))

export const getRestrictions = (id: string) =>
  unwrap(api.GET('/api/admin/accounts/{id}/restrictions', { params: { path: { id } } }))

export const changeRestriction = (id: string, body: Schemas['RestrictionRequest']) =>
  unwrap(api.POST('/api/admin/accounts/{id}/restrictions', { params: { path: { id } }, body }))

export const getAuditEvents = (page = 0) =>
  unwrap(api.GET('/api/admin/audit-events', { params: { query: { page, size: PAGE_SIZE } } }))

export const getRoleAssignments = (userId: string) =>
  unwrap(api.GET('/api/admin/role-assignments', { params: { query: { userId } } }))

export const assignRole = (body: RoleAssignmentRequest) =>
  unwrap(api.POST('/api/admin/role-assignments', { body }))

export const revokeRole = (id: string) =>
  unwrap(api.DELETE('/api/admin/role-assignments/{id}', { params: { path: { id } } }))

export const decideCompany = (id: string, body: Schemas['CompanyDecisionRequest']) =>
  unwrap(api.POST('/api/admin/organizations/{id}/decision', { params: { path: { id } }, body }))

export const getCompanySummaries = (page: number) =>
  unwrap(api.GET('/api/admin/companies', { params: { query: { page } } }))

export const getCompanyListingSummaries = (id: string, page: number) =>
  unwrap(
    api.GET('/api/admin/companies/{id}/listings', { params: { path: { id }, query: { page } } }),
  )

export type OfficeOption = Schemas['OfficeOption']
export const getOffices = () => unwrap(api.GET('/api/admin/users/offices'))
export const searchAccounts = (email: string, page: number) =>
  unwrap(api.GET('/api/admin/users', { params: { query: { email, page, size: 10 } } }))
export const getAccount = (id: string) =>
  unwrap(api.GET('/api/admin/users/{id}', { params: { path: { id } } }))
export const inviteMember = (email: string) =>
  unwrap(api.POST('/api/admin/users/invitations', { body: { email } }))

export type OfficeOrganization = Schemas['OfficeResponse']
export type OfficeOrganizationRequest = Schemas['OfficeRequest']

export const getOfficeOrganizations = () => unwrap(api.GET('/api/admin/organizations/offices'))

export const createOfficeOrganization = (body: OfficeOrganizationRequest) =>
  unwrap(api.POST('/api/admin/organizations/offices', { body }))
