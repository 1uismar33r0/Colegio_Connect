import { screen } from '@testing-library/react'
import { beforeEach, expect, it, vi } from 'vitest'
import { api } from '../api/client'
import { fakeAuth, renderWithAuth } from '../test/renderWithAuth'
import { expectNoAxeViolations } from '../test/mockApi'
import { routes } from '../router'

vi.mock('../api/client', async (original) => ({
  ...(await original<typeof import('../api/client')>()),
  api: { GET: vi.fn() },
}))
beforeEach(() => vi.resetAllMocks())
const id = '00000000-0000-4000-8000-000000000123'
function profile(area: string, data: unknown[]) {
  vi.mocked(api.GET).mockResolvedValue({ data, response: new Response() })
  renderWithAuth(
    routes,
    '/' + area + '/profile',
    fakeAuth({ roles: area === 'company' ? ['COMPANY'] : ['INSTITUTIONAL'] }),
  )
}
it('opens the correct office dashboard and response list by name', async () => {
  profile('institution', [{ id, name: 'Engineering', type: 'UPRM_DEPARTMENT' }])
  expect(await screen.findByRole('heading', { name: 'Engineering' })).toBeVisible()
  expect(screen.getByRole('link', { name: 'Open Engineering' })).toHaveAttribute(
    'href',
    '/institution?organizationId=' + id,
  )
  expect(screen.getByRole('link', { name: 'Responses for Engineering' })).toHaveAttribute(
    'href',
    '/institution/responses?organizationId=' + id,
  )
  await expectNoAxeViolations()
})
it.each(['PENDING', 'REJECTED'])(
  'does not advertise publishing to %s applicants',
  async (approval) => {
    profile('company', [
      { id, name: 'Field lab', description: 'Equipment loans', type: 'EXTERNAL_COMPANY', approval },
    ])
    expect(await screen.findByText('Equipment loans')).toBeVisible()
    expect(screen.queryByRole('link', { name: 'Responses for Field lab' })).toBeNull()
    expect(screen.queryByRole('link', { name: 'Sent interest for Field lab' })).toBeNull()
  },
)
it('makes approved interest history reachable in the correct scope', async () => {
  profile('company', [{ id, name: 'Field lab', type: 'EXTERNAL_COMPANY', approval: 'APPROVED' }])
  expect(await screen.findByRole('link', { name: 'Sent interest for Field lab' })).toHaveAttribute(
    'href',
    '/company/interests?organizationId=' + id,
  )
  await expectNoAxeViolations()
})
