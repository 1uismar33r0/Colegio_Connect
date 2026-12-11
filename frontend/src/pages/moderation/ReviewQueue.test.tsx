import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { routes } from '../../router'
import { decideListing, getModerationCase } from '../../api/admin'
import {
  adminFixtures,
  apiFailure,
  expectNoAxeViolations,
  mockAdminApi,
  pending,
} from '../../test/mockApi'
import { fakeAuth, renderWithAuth } from '../../test/renderWithAuth'

vi.mock('../../api/admin')

const renderQueue = () => renderWithAuth(routes, '/moderation', fakeAuth({ roles: ['MODERATOR'] }))

const page = (n: number) => ({
  ...adminFixtures.reviewQueue,
  stats: { awaitingReview: 25, pendingVerification: 24, reportedListings: 1 },
  items: [{ ...adminFixtures.reviewQueue.items[0], submission: `Company page ${n + 1}` }],
})

beforeEach(() => {
  mockAdminApi()
})

describe('Administrator Review queue (GET /api/admin/review-queue)', () => {
  it('shows pending companies and reported listings with their sources', async () => {
    const api = mockAdminApi()
    renderQueue()
    expect(screen.getByRole('heading', { level: 1, name: 'Review queue' })).toBeInTheDocument()

    const tiles = await screen.findByRole('list', { name: 'Queue summary' })
    expect(tiles).toHaveTextContent('Awaiting review02')
    expect(tiles).toHaveTextContent('Pending verification01')
    expect(tiles).toHaveTextContent('Reported listings01')
    expect(api.getReviewQueue).toHaveBeenCalledWith(0, false)

    const table = screen.getByRole('table', { name: 'Items requiring review' })
    const headers = within(table).getAllByRole('columnheader')
    expect(headers.map((h) => h.textContent)).toEqual(['Submission', 'Reason', 'Source', 'Actions'])
    headers.forEach((h) => expect(h).toHaveAttribute('scope', 'col'))
    const rows = within(table).getAllByRole('row').slice(1)
    expect(rows).toHaveLength(adminFixtures.reviewQueue.items.length)
    expect(rows[0]).toHaveTextContent('Green Block Network')
    expect(rows[0]).toHaveTextContent('New organization')
    expect(rows[1]).toHaveTextContent('Reported listing')
    expect(rows[1]).toHaveTextContent('Verified student project')
  })

  it('opens listing reviews while company applications retain the #16 handoff', async () => {
    renderQueue()
    const review = await screen.findByRole('button', { name: 'Review Green Block Network' })
    expect(review).toBeDisabled()
    expect(review).toHaveAccessibleDescription(/company approval screens \(#16\)/)
    const listing = adminFixtures.reviewQueue.items[1]
    expect(screen.getByRole('button', { name: `Review ${listing.submission}` })).toBeEnabled()
  })

  it('pages through the queue', async () => {
    const api = mockAdminApi({ getReviewQueue: async (n = 0) => page(n) })
    renderQueue()
    expect(await screen.findByRole('cell', { name: 'Company page 1' })).toBeInTheDocument()
    const pager = screen.getByRole('navigation', { name: 'Review queue pages' })
    expect(within(pager).getByRole('button', { name: 'Previous page' })).toBeDisabled()

    await userEvent.click(within(pager).getByRole('button', { name: 'Next page' }))
    expect(await screen.findByRole('cell', { name: 'Company page 2' })).toBeInTheDocument()
    expect(api.getReviewQueue).toHaveBeenLastCalledWith(1, false)
    expect(screen.getByText('Page 2 of 2')).toBeInTheDocument()
  })

  it('requires confirmation and reloads a changed case after a conflict', async () => {
    const listing = adminFixtures.reviewQueue.items[1]
    const snapshot = {
      title: listing.submission,
      summary: 'Review the posted description.',
      status: 'HIDDEN' as const,
      publisherId: listing.id,
      revision: 'first',
      reports: [
        {
          text: 'Check the requirements',
          receivedAt: '2026-12-08T14:00:00Z',
          contributedToHold: true,
        },
      ],
    }
    vi.mocked(getModerationCase)
      .mockResolvedValueOnce(snapshot)
      .mockResolvedValue({ ...snapshot, revision: 'second' })
    vi.mocked(decideListing)
      .mockImplementationOnce(() => apiFailure(409))
      .mockResolvedValue({ status: 'CLOSED' })
    renderQueue()
    await userEvent.click(
      await screen.findByRole('button', { name: 'Review ' + listing.submission }),
    )
    expect(await screen.findByText(/Check the requirements/)).toHaveTextContent(
      'Included in this hold',
    )
    await userEvent.click(screen.getByRole('button', { name: 'Clear hold' }))
    expect(decideListing).not.toHaveBeenCalled()
    await userEvent.click(screen.getByRole('button', { name: 'Confirm decision' }))
    expect(await screen.findByRole('alert')).toBeVisible()
    expect(decideListing).toHaveBeenCalledWith(listing.id, { action: 'CLEAR', revision: 'first' })
    await userEvent.click(await screen.findByRole('button', { name: 'Clear hold' }))
    await userEvent.click(screen.getByRole('button', { name: 'Confirm decision' }))
    expect(await screen.findByText('Listing decision recorded. Status: CLOSED.')).toBeVisible()
    expect(decideListing).toHaveBeenLastCalledWith(listing.id, {
      action: 'CLEAR',
      revision: 'second',
    })
  })

  it('lists the administration sections in the sidebar', () => {
    renderQueue()
    const nav = screen.getByRole('navigation', { name: 'Administration sections' })
    expect(
      within(nav)
        .getAllByRole('link')
        .map((l) => l.textContent),
    ).toEqual(['Review queue', 'Organizations', 'Accounts', 'Reports', 'Audit log'])
  })

  it('shows the loading state', () => {
    mockAdminApi({ getReviewQueue: pending })
    renderQueue()
    expect(screen.getByText('Loading the review queue…')).toBeInTheDocument()
  })

  it('shows an empty state when nothing is waiting', async () => {
    mockAdminApi({
      getReviewQueue: async () => ({
        ...adminFixtures.reviewQueue,
        items: [],
        stats: { awaitingReview: 0, pendingVerification: 0, reportedListings: 0 },
      }),
    })
    renderQueue()
    expect(await screen.findByText('Nothing is waiting for review.')).toBeInTheDocument()
  })

  it('explains a 403 (moderator role revoked mid-session) without a retry', async () => {
    mockAdminApi({ getReviewQueue: () => apiFailure(403) })
    renderQueue()
    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent("You don't have access to this information")
    expect(within(alert).queryByRole('button')).not.toBeInTheDocument()
  })

  it('retries after a server error', async () => {
    const api = mockAdminApi({ getReviewQueue: () => apiFailure(500) })
    renderQueue()
    const alert = await screen.findByRole('alert')
    api.getReviewQueue.mockImplementation(async () => adminFixtures.reviewQueue)
    await userEvent.click(within(alert).getByRole('button', { name: 'Try again' }))
    expect(await screen.findByRole('table', { name: 'Items requiring review' })).toBeInTheDocument()
  })

  it('has no axe violations', async () => {
    renderQueue()
    await screen.findByRole('table')
    await expectNoAxeViolations()
  })
})
