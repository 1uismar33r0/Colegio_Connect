import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '../../api/problem'
import { routes } from '../../router'
import { ADMIN_IDS, expectNoAxeViolations, mockAdminApi } from '../../test/mockApi'
import { fakeAuth, renderWithAuth } from '../../test/renderWithAuth'

vi.mock('../../api/admin')

const renderOrganizations = () =>
  renderWithAuth(routes, '/moderation/organizations', fakeAuth({ roles: ['MODERATOR'] }))

const NEW_ID = '0190bbbb-0000-7000-8000-0000000000ff'

beforeEach(() => {
  mockAdminApi()
})

describe('Organizations: UPRM offices and departments (/api/admin/organizations/offices)', () => {
  it('lists offices with type, member count and organization ID beside company oversight', async () => {
    renderOrganizations()
    expect(screen.getByRole('heading', { level: 1, name: 'Organizations' })).toBeVisible()
    const table = await screen.findByRole('table', { name: 'UPRM offices and departments' })
    const row = within(table).getAllByRole('row')[1]
    expect(row).toHaveTextContent('Office of Student Research')
    expect(row).toHaveTextContent('Office')
    expect(row).toHaveTextContent('1')
    expect(row).toHaveTextContent(ADMIN_IDS.office)
    expect(screen.getByRole('heading', { level: 2, name: 'Company oversight' })).toBeVisible()
    expect(await screen.findByText('No external companies are registered.')).toBeVisible()
  })

  it('shows an empty state when no office exists', async () => {
    mockAdminApi({ getOfficeOrganizations: async () => [] })
    renderOrganizations()
    expect(
      await screen.findByText('No offices or departments have been created yet.'),
    ).toBeVisible()
  })

  it('creates a department with a normalized name, announces its ID and reloads the list', async () => {
    const api = mockAdminApi()
    renderOrganizations()
    await screen.findByRole('table', { name: 'UPRM offices and departments' })
    await userEvent.type(screen.getByLabelText(/^Name/), '  Department of   Biology ')
    await userEvent.selectOptions(screen.getByLabelText('Type'), 'UPRM_DEPARTMENT')
    await userEvent.click(screen.getByRole('button', { name: 'Create' }))

    expect(api.createOfficeOrganization).toHaveBeenCalledWith({
      name: 'Department of Biology',
      type: 'UPRM_DEPARTMENT',
    })
    const status = await screen.findByRole('status')
    expect(status).toHaveTextContent('Created department Department of Biology')
    expect(status).toHaveTextContent(NEW_ID)
    expect(within(status).getByRole('link', { name: 'Accounts' })).toHaveAttribute(
      'href',
      '/moderation/accounts',
    )
    expect(api.getOfficeOrganizations).toHaveBeenCalledTimes(2)
    expect(screen.getByLabelText(/^Name/)).toHaveValue('')
  })

  it('validates the name on the client and focuses it', async () => {
    const api = mockAdminApi()
    renderOrganizations()
    await userEvent.type(screen.getByLabelText(/^Name/), ' x ')
    await userEvent.click(screen.getByRole('button', { name: 'Create' }))

    const input = screen.getByLabelText(/^Name/)
    expect(input).toHaveAttribute('aria-invalid', 'true')
    expect(input).toHaveFocus()
    expect(input).toHaveAccessibleDescription(/between 2 and 255 characters/)
    expect(api.createOfficeOrganization).not.toHaveBeenCalled()
  })

  it('shows the server conflict for a duplicate name and keeps the input', async () => {
    mockAdminApi({
      createOfficeOrganization: () =>
        Promise.reject(
          new ApiError(409, {
            status: 409,
            detail: 'An office or department with this name already exists.',
          }),
        ),
    })
    renderOrganizations()
    await userEvent.type(screen.getByLabelText(/^Name/), 'Office of Student Research')
    await userEvent.click(screen.getByRole('button', { name: 'Create' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'An office or department with this name already exists.',
    )
    expect(screen.getByLabelText(/^Name/)).toHaveValue('Office of Student Research')
  })

  it('has no axe violations', async () => {
    renderOrganizations()
    await screen.findByRole('table', { name: 'UPRM offices and departments' })
    await expectNoAxeViolations()
  })
})
