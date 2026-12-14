import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, it, vi } from 'vitest'
import { api } from '../api/client'
import { routes } from '../router'
import { ADMIN_IDS, expectNoAxeViolations } from '../test/mockApi'
import { fakeAuth, renderWithAuth } from '../test/renderWithAuth'

const listing = '0190eeee-0000-7000-8000-000000000012'
const reply = (data: unknown, status = 200) =>
  Promise.resolve({ data, response: new Response(null, { status }) }) as never
beforeEach(() => vi.restoreAllMocks())

it.each(['company', 'institution'] as const)(
  'lists owned %s opportunities and only requests applicants after selection',
  async (area) => {
    const get = vi.spyOn(api, 'GET').mockImplementation((path: string) => {
      if (path === '/api/company/dashboard') return reply({ stats: { approvalStatus: 'APPROVED' } })
      if (path.endsWith('/listings'))
        return reply([
          { id: listing, title: 'Student research', status: 'PUBLISHED' },
          { id: ADMIN_IDS.member, title: 'Draft listing', status: 'DRAFT' },
        ])
      return reply([])
    })
    const router = renderWithAuth(
      routes,
      '/' + area + '/responses?organizationId=' + ADMIN_IDS.office,
      fakeAuth({ roles: [area === 'company' ? 'COMPANY' : 'INSTITUTIONAL'] }),
    )
    const open = await screen.findByRole('button', { name: 'View responses for Student research' })
    expect(screen.queryByText('Draft listing')).toBeNull()
    expect(get).toHaveBeenCalledWith('/api/' + area + '/listings', {
      params: { query: { organizationId: ADMIN_IDS.office } },
    })
    expect(get).not.toHaveBeenCalledWith(expect.stringContaining('/applicants'), expect.anything())
    await userEvent.click(open)
    expect(await screen.findByText('No active applications.')).toBeVisible()
    expect(get).toHaveBeenCalledWith('/api/' + area + '/listings/{listing}/applicants', {
      params: { path: { listing } },
    })
    await expectNoAxeViolations()
    await userEvent.click(screen.getByRole('button', { name: 'Close applicants' }))
    expect(router.state.location.search).toBe('?organizationId=' + ADMIN_IDS.office)
  },
)

it('rejects a foreign deep link without requesting a receipt', async () => {
  const get = vi.spyOn(api, 'GET').mockImplementation(() => reply([]))
  renderWithAuth(
    routes,
    '/institution/responses?applicants=' + listing + '&applicant=' + ADMIN_IDS.member,
    fakeAuth({ roles: ['INSTITUTIONAL'] }),
  )
  expect(await screen.findByText(/not available in this account/)).toBeVisible()
  expect(get).toHaveBeenCalledTimes(1)
})

it('leaves pending companies outside the applicant workflow', async () => {
  const get = vi
    .spyOn(api, 'GET')
    .mockImplementation(() => reply({ stats: { approvalStatus: 'PENDING' } }))
  renderWithAuth(routes, '/company/responses', fakeAuth({ roles: ['COMPANY'] }))
  expect(await screen.findByText(/requires company approval/)).toBeVisible()
  expect(get).toHaveBeenCalledTimes(1)
})
