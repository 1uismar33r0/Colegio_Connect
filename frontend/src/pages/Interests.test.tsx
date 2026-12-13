import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, it, vi } from 'vitest'
import { api } from '../api/client'
import { ApiError } from '../api/problem'
import { fakeAuth, renderWithAuth } from '../test/renderWithAuth'
import { expectNoAxeViolations } from '../test/mockApi'
import { ExpressInterest, IncomingInterests, SentInterests } from './Interests'

vi.mock('../api/client', async (original) => ({
  ...(await original<typeof import('../api/client')>()),
  api: { GET: vi.fn(), POST: vi.fn() },
}))
const sponsors = [
  { id: 'one', name: 'First company' },
  { id: 'two', name: 'Second company' },
]
function render(element: React.ReactNode, student = false) {
  renderWithAuth(
    [{ path: '/', element: <main>{element}</main> }],
    '/',
    fakeAuth({ roles: [student ? 'STUDENT' : 'COMPANY'] }),
  )
}
beforeEach(() => vi.resetAllMocks())
it('does not query sponsor organizations or show actions to students', () => {
  render(<ExpressInterest projectId="project" />, true)
  expect(api.GET).not.toHaveBeenCalled()
  expect(screen.queryByText('Express Interest')).toBeNull()
})
it('sends only the selected organization, project and support', async () => {
  vi.mocked(api.GET).mockResolvedValue({ response: new Response(), data: sponsors })
  vi.mocked(api.POST).mockResolvedValue({ response: new Response(), data: 'request' })
  render(<ExpressInterest projectId="project" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Express Interest' }))
  const choice = screen.getByLabelText('Company')
  expect(choice).toHaveValue('')
  await userEvent.selectOptions(choice, 'two')
  await userEvent.type(screen.getByLabelText('Proposed support'), 'Mentoring')
  await userEvent.click(screen.getByRole('button', { name: 'Send interest' }))
  expect(api.POST).toHaveBeenCalledWith('/api/company/interests', {
    body: { organizationId: 'two', projectId: 'project', support: 'Mentoring' },
  })
  expect(await screen.findByText(/Interest sent/)).toBeVisible()
  expect(screen.queryByText('Send interest')).toBeNull()
})
it('preserves proposed support on duplicate submission', async () => {
  vi.mocked(api.GET).mockResolvedValue({ response: new Response(), data: sponsors.slice(0, 1) })
  vi.mocked(api.POST).mockRejectedValue(new ApiError(409, {}))
  render(<ExpressInterest projectId="project" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Express Interest' }))
  await userEvent.type(screen.getByLabelText('Proposed support'), 'Mentoring')
  await userEvent.click(screen.getByRole('button', { name: 'Send interest' }))
  expect(await screen.findByRole('alert')).toHaveTextContent(/already/)
  expect(screen.getByLabelText('Proposed support')).toHaveValue('Mentoring')
})
it('shows unavailable receipts without decisions or contacts', async () => {
  vi.mocked(api.GET).mockResolvedValue({
    response: new Response(),
    data: [
      {
        id: 'one',
        company: 'Company',
        status: 'PENDING',
        support: 'Mentoring',
        submittedAt: '2026-12-12T14:30:00Z',
        email: 'private@example.test',
      },
    ],
  })
  render(<IncomingInterests />, true)
  expect(await screen.findByText('Project unavailable')).toBeVisible()
  expect(screen.queryByText(/@|Accept|Decline/)).toBeNull()
  await expectNoAxeViolations()
})
it('offers discovery from empty company history', async () => {
  vi.mocked(api.GET)
    .mockResolvedValueOnce({ response: new Response(), data: sponsors.slice(0, 1) })
    .mockResolvedValueOnce({ response: new Response(), data: [] })
  render(<SentInterests />)
  expect(await screen.findByText(/No requests/)).toBeVisible()
  expect(screen.getByRole('link', { name: 'Find student projects' })).toBeVisible()
})
