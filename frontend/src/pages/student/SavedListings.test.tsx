import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { FEED_PAGE_SIZE } from '../../api/listingOptions'
import type { SavedListing } from '../../api/roleData'
import { routes } from '../../router'
import { apiFailure, expectNoAxeViolations, fixtures, mockRoleApi } from '../../test/mockApi'
import { fakeAuth, renderWithAuth } from '../../test/renderWithAuth'

vi.mock('../../api/roleData')

const renderSaved = (path = '/student/saved') =>
  renderWithAuth(routes, path, fakeAuth({ roles: ['STUDENT'] }))

const available = fixtures.saved[0]
const unavailable = fixtures.saved[1]

beforeEach(() => {
  mockRoleApi()
})

describe('Saved opportunities (#23)', () => {
  it('lists saved listings newest first, with an unavailable one shown without content', async () => {
    renderSaved()
    expect(
      screen.getByRole('heading', { level: 1, name: 'Saved opportunities' }),
    ).toBeInTheDocument()
    const articles = await screen.findAllByRole('article')
    expect(articles).toHaveLength(2)
    expect(articles[0]).toHaveAccessibleName(fixtures.feed[1].title)
    expect(within(articles[0]).getByRole('button', { name: 'Remove from saved' })).toBeEnabled()
    expect(articles[1]).toHaveAccessibleName('Opportunity no longer available')
    expect(articles[1]).toHaveTextContent('Saved Nov 7, 2026')
  })

  it('revisits a saved listing by opening its details', async () => {
    const api = mockRoleApi()
    renderSaved()
    const card = await screen.findByRole('article', { name: fixtures.feed[1].title })
    await userEvent.click(within(card).getByRole('button', { name: 'View details' }))
    expect(api.getListingDetail).toHaveBeenCalledWith(fixtures.feed[1].id)
    expect(await within(card).findByRole('region', { name: 'Listing details' })).toBeInTheDocument()
    // The Saved page already knows the state, so it does not ask for it per card.
    expect(api.getSavedState).not.toHaveBeenCalled()
  })

  it('removes an available listing, announces it and keeps focus on the list', async () => {
    let rows: SavedListing[] = fixtures.saved
    const api = mockRoleApi({
      getSavedListings: async () => rows,
      unsaveListing: async (id) => {
        rows = rows.filter((row) => row.listingId !== id)
      },
    })
    renderSaved()
    const card = await screen.findByRole('article', { name: fixtures.feed[1].title })
    await userEvent.click(within(card).getByRole('button', { name: 'Remove from saved' }))
    expect(api.unsaveListing).toHaveBeenCalledWith(available.listingId)
    await vi.waitFor(() => expect(screen.getAllByRole('article')).toHaveLength(1))
    expect(screen.queryByRole('article', { name: fixtures.feed[1].title })).toBeNull()
    expect(screen.getByText('Removed from saved.', { selector: '[role="status"]' })).toBeVisible()
    expect(screen.getByRole('heading', { level: 2, name: 'Your saved list' })).toHaveFocus()
  })

  it('removes a listing that is no longer available', async () => {
    let rows: SavedListing[] = fixtures.saved
    const api = mockRoleApi({
      getSavedListings: async () => rows,
      unsaveListing: async (id) => {
        rows = rows.filter((row) => row.listingId !== id)
      },
    })
    renderSaved()
    const gone = await screen.findByRole('article', { name: 'Opportunity no longer available' })
    await userEvent.click(within(gone).getByRole('button', { name: 'Remove from saved' }))
    expect(api.unsaveListing).toHaveBeenCalledWith(unavailable.listingId)
    await vi.waitFor(() =>
      expect(screen.queryByRole('article', { name: 'Opportunity no longer available' })).toBeNull(),
    )
  })

  it('keeps the row and explains when a removal fails', async () => {
    mockRoleApi({ unsaveListing: () => apiFailure(500) })
    renderSaved()
    const gone = await screen.findByRole('article', { name: 'Opportunity no longer available' })
    const remove = within(gone).getByRole('button', { name: 'Remove from saved' })
    await userEvent.click(remove)
    expect(await within(gone).findByRole('alert')).toHaveTextContent('Please try again')
    expect(remove).toBeEnabled()
  })

  it('invites the student to discover when nothing is saved', async () => {
    mockRoleApi({ getSavedListings: async () => [] })
    renderSaved()
    expect(await screen.findByText(/haven't saved any opportunities yet/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Find opportunities' })).toHaveAttribute(
      'href',
      '/student',
    )
  })

  it('pages through a long saved list with the page in the URL', async () => {
    const full: SavedListing[] = Array.from({ length: FEED_PAGE_SIZE }, (_, n) => ({
      ...available,
      listingId: `0190eeee-0000-7000-8000-${String(200 + n).padStart(12, '0')}`,
      listing: { ...fixtures.feed[1], id: `id-${n}`, title: `Saved listing ${n}` },
    }))
    const api = mockRoleApi({ getSavedListings: async (page = 0) => (page === 0 ? full : []) })
    renderSaved()
    await screen.findByRole('article', { name: 'Saved listing 0' })
    await userEvent.click(screen.getByRole('button', { name: 'Next page' }))
    expect(await screen.findByText('There are no more saved opportunities.')).toBeInTheDocument()
    expect(api.getSavedListings).toHaveBeenLastCalledWith(1)
  })

  it('shows a retryable error when the list cannot load', async () => {
    mockRoleApi({ getSavedListings: () => apiFailure(500) })
    renderSaved()
    expect(await screen.findByRole('alert')).toHaveTextContent("We couldn't load this information")
  })

  it('has no axe violations', async () => {
    renderSaved()
    await screen.findAllByRole('article')
    await expectNoAxeViolations()
  })
})
