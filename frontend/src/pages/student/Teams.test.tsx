import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, it, vi } from 'vitest'
import { api } from '../../api/client'
import { routes } from '../../router'
import { fakeAuth, renderWithAuth } from '../../test/renderWithAuth'
import { expectNoAxeViolations } from '../../test/mockApi'

vi.mock('../../api/client', async (original) => ({
  ...(await original<typeof import('../../api/client')>()),
  api: { GET: vi.fn(), POST: vi.fn() },
}))
const team = { id: 'team', name: 'Stream lab', members: [], projects: [] }
function open(access: string) {
  vi.mocked(api.GET).mockResolvedValue({ data: [{ ...team, access }], response: new Response() })
  renderWithAuth(routes, '/student/teams', fakeAuth({ roles: ['STUDENT'] }))
}
beforeEach(() => vi.resetAllMocks())
it('invitation needs explicit consent and does not offer editing', async () => {
  open('INVITED')
  expect(await screen.findByRole('button', { name: 'Join team' })).toBeVisible()
  expect(screen.queryByText('New project')).toBeNull()
  expect(api.POST).not.toHaveBeenCalled()
})
it('members can leave without access to publishing or invitations', async () => {
  open('MEMBER')
  expect(await screen.findByRole('button', { name: 'Leave team' })).toBeVisible()
  expect(screen.queryByText('New project')).toBeNull()
  expect(screen.queryByText('Invite student')).toBeNull()
})
it('owners can withdraw pending invitations without learning registration status', async () => {
  open('OWNER')
  vi.mocked(api.POST).mockResolvedValue({ response: new Response(null, { status: 204 }) })
  await userEvent.type(await screen.findByLabelText('Student university email'), 'typo@upr.edu')
  await userEvent.click(screen.getByRole('button', { name: 'Withdraw invitation' }))
  expect(await screen.findByText(/Any pending invitation/)).toBeVisible()
})
it('owners must describe support and retain their input on failure', async () => {
  open('OWNER')
  await userEvent.click(await screen.findByText('New project'))
  const support = screen.getByLabelText('Support needed')
  expect(support).toBeRequired()
  await userEvent.type(support, 'Mentoring')
  await userEvent.type(screen.getByLabelText('Project title'), 'Water')
  await userEvent.type(screen.getByLabelText('Project description'), 'Study streams')
  await userEvent.type(screen.getByLabelText('Closing date'), '2030-07-01')
  vi.mocked(api.POST).mockRejectedValue(new Error('Try again'))
  await userEvent.click(screen.getByRole('button', { name: 'Save draft' }))
  expect(await screen.findByRole('alert')).toHaveTextContent('Try again')
  expect(support).toHaveValue('Mentoring')
  await expectNoAxeViolations()
})
