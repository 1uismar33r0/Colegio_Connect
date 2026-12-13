import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '../../api/problem'
import { routes } from '../../router'
import { ADMIN_IDS, adminFixtures, expectNoAxeViolations, mockAdminApi } from '../../test/mockApi'
import { fakeAuth, renderWithAuth } from '../../test/renderWithAuth'

vi.mock('../../api/admin')

const renderAccounts = (query = '') =>
  renderWithAuth(routes, `/moderation/accounts${query}`, fakeAuth({ roles: ['MODERATOR'] }))

const rejectWith = (status: number, detail: string) =>
  Promise.reject(new ApiError(status, { status, detail }))

beforeEach(() => {
  mockAdminApi()
})

describe('Accounts: role management (/api/admin/role-assignments)', () => {
  it('searches and pages accounts, then opens the selected account', async () => {
    const api = mockAdminApi({
      searchAccounts: async () => ({ items: [adminFixtures.member], totalPages: 2 }),
    })
    renderAccounts()
    await userEvent.click(await screen.findByRole('button', { name: 'Next page' }))
    expect(api.searchAccounts).toHaveBeenCalledWith('', 1)
    await userEvent.type(screen.getByLabelText('Email or user ID'), 'member')
    await userEvent.click(screen.getByRole('button', { name: 'Search' }))
    expect(api.searchAccounts).toHaveBeenCalledWith('member', 0)
    await userEvent.click(await screen.findByRole('button', { name: 'Manage member@upr.edu' }))
    expect(await screen.findByText('Current roles')).toBeVisible()
    expect(api.getAccount).toHaveBeenCalledWith(ADMIN_IDS.member)
  })
  it('shows an empty directory and invitation feedback', async () => {
    const api = mockAdminApi({ searchAccounts: async () => ({ items: [], totalPages: 0 }) })
    renderAccounts()
    expect(await screen.findByText('No accounts found.')).toBeVisible()
    await userEvent.click(screen.getByRole('button', { name: 'Invite a member' }))
    const input = screen.getByLabelText(/^Institutional email/)
    await userEvent.type(input, 'bad@example.test')
    await userEvent.click(screen.getByRole('button', { name: 'Send invitation' }))
    expect(api.inviteMember).not.toHaveBeenCalled()
    await userEvent.clear(input)
    await userEvent.type(input, 'New@upr.edu')
    await userEvent.click(screen.getByRole('button', { name: 'Send invitation' }))
    expect(api.inviteMember).toHaveBeenCalledWith('new@upr.edu')
    expect(await screen.findByText(/Invitation requested/)).toBeVisible()
  })
  it('hides generic grants for companies', async () => {
    mockAdminApi({
      getAccount: async () => ({
        ...adminFixtures.member,
        accountType: 'EXTERNAL_ORGANIZATION',
        roleAssignments: [{ role: 'COMPANY' }],
      }),
    })
    renderAccounts('?userId=' + ADMIN_IDS.member)
    expect(await screen.findByText('Managed by company approval')).toBeVisible()
    expect(screen.queryByRole('button', { name: 'Assign role' })).toBeNull()
    expect(screen.queryByRole('button', { name: /Revoke/ })).toBeNull()
  })
  it('handles failed directory reads and retries', async () => {
    const api = mockAdminApi({ searchAccounts: () => rejectWith(500, 'internal detail') })
    renderAccounts()
    expect(await screen.findByRole('alert')).not.toHaveTextContent('internal detail')
    api.searchAccounts.mockResolvedValue({ items: [adminFixtures.member], totalPages: 1 })
    await userEvent.click(screen.getByRole('button', { name: /try again|retry/i }))
    expect(await screen.findByRole('button', { name: 'Manage member@upr.edu' })).toBeVisible()
  })

  it('keeps the invite form usable after delivery failure', async () => {
    mockAdminApi({ inviteMember: () => rejectWith(503, 'provider detail') })
    renderAccounts()
    await userEvent.click(screen.getByRole('button', { name: 'Invite a member' }))
    await userEvent.type(screen.getByLabelText(/^Institutional email/), 'new@upr.edu')
    await userEvent.click(screen.getByRole('button', { name: 'Send invitation' }))
    expect(await screen.findByRole('alert')).not.toHaveTextContent('provider detail')
    expect(screen.getByRole('button', { name: 'Send invitation' })).toBeEnabled()
  })

  it('clears the previous success when a later grant fails', async () => {
    const api = mockAdminApi({ getAccount: async () => adminFixtures.member })
    renderAccounts('?userId=' + ADMIN_IDS.member)
    async function grant(role: string) {
      const form = await screen.findByRole('form', { name: 'Assign a role' })
      await userEvent.selectOptions(within(form).getByLabelText('Role'), role)
      await userEvent.click(within(form).getByRole('button', { name: 'Assign role' }))
    }
    await grant('STUDENT')
    expect(await screen.findByText('Role assigned.')).toBeVisible()
    api.assignRole.mockImplementationOnce(() => rejectWith(409, 'Already assigned.'))
    await grant('MODERATOR')
    expect(await screen.findByRole('alert')).toHaveTextContent('Already assigned.')
    expect(screen.queryByText('Role assigned.')).toBeNull()
  })

  it('looks up an account and lists its roles', async () => {
    const api = mockAdminApi()
    const router = renderAccounts()
    await userEvent.type(screen.getByLabelText('Email or user ID'), ADMIN_IDS.member.toUpperCase())
    await userEvent.click(screen.getByRole('button', { name: 'Search' }))

    expect(router.state.location.search).toBe(`?userId=${ADMIN_IDS.member}`)
    const table = await screen.findByRole('table', { name: 'Current roles' })
    expect(api.getAccount).toHaveBeenCalledWith(ADMIN_IDS.member)
    const rows = within(table).getAllByRole('row').slice(1)
    expect(rows[0]).toHaveTextContent('Student')
    expect(rows[0]).toHaveTextContent('Platform-wide')
    expect(within(rows[0]).getByRole('button', { name: 'Revoke Student' })).toBeEnabled()
    expect(rows[1]).toHaveTextContent('University office or department')
    expect(rows[1]).toHaveTextContent('Registrar')
  })

  it('shows an empty state for an account without roles', async () => {
    mockAdminApi({ getAccount: async () => adminFixtures.member })
    renderAccounts(`?userId=${ADMIN_IDS.member}`)
    expect(await screen.findByText('This account has no roles yet.')).toBeInTheDocument()
  })

  it('revokes a role after confirmation and reloads the list', async () => {
    const api = mockAdminApi()
    renderAccounts(`?userId=${ADMIN_IDS.member}`)
    await userEvent.click(
      await screen.findByRole('button', { name: 'Revoke University office or department' }),
    )

    const confirm = screen.getByRole('group', { name: /Revoke University office/ })
    expect(within(confirm).getByRole('button', { name: 'Confirm revoke' })).toHaveFocus()
    expect(api.revokeRole).not.toHaveBeenCalled()

    api.getAccount.mockImplementation(async () => ({
      ...adminFixtures.member,
      roleAssignments: [adminFixtures.memberRoles[0]],
    }))
    await userEvent.click(within(confirm).getByRole('button', { name: 'Confirm revoke' }))

    expect(api.revokeRole).toHaveBeenCalledWith(adminFixtures.memberRoles[1].id)
    expect(await screen.findByRole('status')).toHaveTextContent('Role revoked.')
    expect(
      screen.queryByRole('button', { name: 'Revoke University office or department' }),
    ).not.toBeInTheDocument()
  })

  it('cancels a revoke without calling the API', async () => {
    const api = mockAdminApi()
    renderAccounts(`?userId=${ADMIN_IDS.member}`)
    await userEvent.click(
      await screen.findByRole('button', { name: 'Revoke University office or department' }),
    )
    await userEvent.click(screen.getByRole('button', { name: 'Cancel' }))
    expect(screen.queryByRole('group', { name: /Revoke/ })).not.toBeInTheDocument()
    expect(api.revokeRole).not.toHaveBeenCalled()
  })

  it("shows the backend's reason when a revoke is refused", async () => {
    mockAdminApi({
      getAccount: async () => ({
        ...adminFixtures.member,
        roleAssignments: [
          {
            id: '0190dddd-0000-7000-8000-000000000009',
            userId: ADMIN_IDS.admin,
            role: 'MODERATOR',
          },
        ],
      }),
      revokeRole: () => rejectWith(400, 'You cannot remove your own moderator role.'),
    })
    renderAccounts(`?userId=${ADMIN_IDS.admin}`)
    await userEvent.click(
      await screen.findByRole('button', { name: 'Revoke Administrator / moderator' }),
    )
    await userEvent.click(screen.getByRole('button', { name: 'Confirm revoke' }))
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'You cannot remove your own moderator role.',
    )
  })

  it('assigns an institutional role to a selected office', async () => {
    const role = 'INSTITUTIONAL'
    const api = mockAdminApi({ getAccount: async () => adminFixtures.member })
    renderAccounts(`?userId=${ADMIN_IDS.member}`)
    const form = await screen.findByRole('form', { name: 'Assign a role' })

    await userEvent.selectOptions(within(form).getByLabelText('Role'), role)
    await userEvent.selectOptions(
      within(form).getByLabelText('Office or department'),
      ADMIN_IDS.office,
    )
    await userEvent.click(within(form).getByRole('button', { name: 'Assign role' }))

    expect(api.assignRole).toHaveBeenCalledWith({
      userId: ADMIN_IDS.member,
      role,
      organizationId: ADMIN_IDS.office,
    })
    expect(await screen.findByRole('status')).toHaveTextContent('Role assigned.')
    expect(api.getAccount).toHaveBeenCalledTimes(2) // reloaded after the change
  })

  it.each(['MODERATOR', 'STUDENT'])('assigns %s without an organization', async (globalRole) => {
    const api = mockAdminApi({ getAccount: async () => adminFixtures.member })
    renderAccounts(`?userId=${ADMIN_IDS.member}`)
    const form = await screen.findByRole('form', { name: 'Assign a role' })

    await userEvent.selectOptions(within(form).getByLabelText('Role'), globalRole)
    expect(within(form).queryByLabelText('Office or department')).not.toBeInTheDocument()
    await userEvent.click(within(form).getByRole('button', { name: 'Assign role' }))

    expect(api.assignRole).toHaveBeenCalledWith({
      userId: ADMIN_IDS.member,
      role: globalRole,
      organizationId: undefined,
    })
  })

  it('requires an organization for the institutional role', async () => {
    const api = mockAdminApi({ getAccount: async () => adminFixtures.member })
    renderAccounts(`?userId=${ADMIN_IDS.member}`)
    const form = await screen.findByRole('form', { name: 'Assign a role' })
    await userEvent.click(within(form).getByRole('button', { name: 'Assign role' }))

    const org = within(form).getByLabelText('Office or department')
    expect(org).toHaveAttribute('aria-invalid', 'true')
    expect(org).toHaveFocus()
    expect(api.assignRole).not.toHaveBeenCalled()
  })

  it.each([
    [409, 'The user already has this role.'],
    [400, 'Only verified UPRM members can receive this role.'],
    [404, 'Organization not found.'],
  ])("shows the backend's %i message on assign", async (status, detail) => {
    mockAdminApi({
      getAccount: async () => adminFixtures.member,
      assignRole: () => rejectWith(status, detail),
    })
    renderAccounts(`?userId=${ADMIN_IDS.member}`)
    const form = await screen.findByRole('form', { name: 'Assign a role' })
    await userEvent.selectOptions(
      within(form).getByLabelText('Office or department'),
      ADMIN_IDS.office,
    )
    await userEvent.click(within(form).getByRole('button', { name: 'Assign role' }))
    expect(await within(form).findByRole('alert')).toHaveTextContent(detail)
  })

  it('keeps server errors generic', async () => {
    mockAdminApi({
      getAccount: async () => adminFixtures.member,
      assignRole: () => rejectWith(500, 'NullPointerException at RoleAssignmentService'),
    })
    renderAccounts(`?userId=${ADMIN_IDS.member}`)
    const form = await screen.findByRole('form', { name: 'Assign a role' })
    await userEvent.selectOptions(within(form).getByLabelText('Role'), 'MODERATOR')
    await userEvent.click(within(form).getByRole('button', { name: 'Assign role' }))
    const alert = await within(form).findByRole('alert')
    expect(alert).toHaveTextContent('Something went wrong on our side')
    expect(alert).not.toHaveTextContent('NullPointerException')
  })

  it('has no axe violations with roles listed and a confirmation open', async () => {
    renderAccounts(`?userId=${ADMIN_IDS.member}`)
    await userEvent.click(
      await screen.findByRole('button', { name: 'Revoke University office or department' }),
    )
    await expectNoAxeViolations()
  })
})
