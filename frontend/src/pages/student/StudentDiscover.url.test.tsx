import { act, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { routes } from '../../router'
import {
  apiFailure,
  expectNoAxeViolations,
  fixtures,
  listingDetailFor,
  mockRoleApi,
} from '../../test/mockApi'
import { fakeAuth, renderWithAuth } from '../../test/renderWithAuth'

// #22: URL-synced discovery state, deadline visibility, result announcements and the inline
// detail states. The original Discover behaviour is covered in StudentDiscover.test.tsx.

vi.mock('../../api/roleData')

const renderAt = (path: string) => renderWithAuth(routes, path, fakeAuth({ roles: ['STUDENT'] }))

beforeEach(() => {
  mockRoleApi()
})

describe('Student Discover URL state (#22)', () => {
  it('loads the filters and page named in the URL and shows them in the fields', async () => {
    const api = mockRoleApi()
    renderAt('/student?keyword=software&category=INTERNSHIP&deadlineOnOrBefore=2026-11-30&page=2')
    await screen.findAllByRole('article')

    expect(api.getStudentFeed).toHaveBeenLastCalledWith(
      { keyword: 'software', category: 'INTERNSHIP', deadlineOnOrBefore: '2026-11-30' },
      2,
    )
    expect(screen.getByLabelText('Keyword')).toHaveValue('software')
    expect(screen.getByLabelText('Category')).toHaveValue('INTERNSHIP')
    expect(screen.getByLabelText('Closes on or before')).toHaveValue('2026-11-30')
  })

  it('ignores hand-edited values the backend would reject', async () => {
    const api = mockRoleApi()
    renderAt('/student?category=Event&organizationId=0190bbbb&page=-3')
    await screen.findAllByRole('article')
    expect(api.getStudentFeed).toHaveBeenLastCalledWith({}, 0)
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('writes a search to the URL and Back restores the previous one', async () => {
    const api = mockRoleApi()
    const router = renderAt('/student?category=JOB')
    await screen.findAllByRole('article')

    await userEvent.selectOptions(screen.getByLabelText('Category'), 'Internship')
    await userEvent.type(screen.getByLabelText('Keyword'), 'software')
    await userEvent.click(screen.getByRole('button', { name: 'Apply filters' }))
    expect(router.state.location.search).toBe('?keyword=software&category=INTERNSHIP')

    await act(() => router.navigate(-1))
    expect(router.state.location.search).toBe('?category=JOB')
    expect(screen.getByLabelText('Category')).toHaveValue('JOB')
    expect(screen.getByLabelText('Keyword')).toHaveValue('')
    expect(api.getStudentFeed).toHaveBeenLastCalledWith({ category: 'JOB' }, 0)
  })

  it('keeps the page in the URL and drops it when the filters change', async () => {
    const fullPage = Array.from({ length: 20 }, (_, i) => ({
      ...fixtures.feed[0],
      id: `0190eeee-0000-7000-8000-${String(500 + i).padStart(12, '0')}`,
      title: `Opportunity ${i + 1}`,
    }))
    mockRoleApi({ getStudentFeed: async () => fullPage })
    const router = renderAt('/student?category=JOB')
    await screen.findByRole('article', { name: 'Opportunity 1' })

    await userEvent.click(screen.getByRole('button', { name: 'Next page' }))
    expect(router.state.location.search).toBe('?category=JOB&page=1')

    await userEvent.type(screen.getByLabelText('Keyword'), 'lab')
    await userEvent.click(screen.getByRole('button', { name: 'Apply filters' }))
    expect(router.state.location.search).toBe('?keyword=lab&category=JOB')
  })

  it('keeps keyboard focus on Apply filters and announces the result count', async () => {
    renderAt('/student')
    expect(await screen.findByText('Showing 3 opportunities.')).toHaveAttribute('role', 'status')

    const keyword = screen.getByLabelText('Keyword')
    keyword.focus()
    await userEvent.keyboard('community')
    await userEvent.tab() // Category
    await userEvent.tab() // Publisher
    await userEvent.tab() // Closes on or before
    const apply = screen.getByRole('button', { name: 'Apply filters' })
    while (document.activeElement !== apply) await userEvent.tab()
    await userEvent.keyboard('{Enter}')

    expect(apply).toHaveFocus()
    expect(screen.getByLabelText('Keyword')).toHaveValue('community')
  })

  it('announces an empty result', async () => {
    mockRoleApi({ getStudentFeed: async () => [] })
    renderAt('/student?keyword=nothing')
    expect(await screen.findByText('No opportunities match these filters.')).toBeInTheDocument()
    expect(screen.getByText('No opportunities found.')).toHaveAttribute('role', 'status')
  })
})

describe('Student Discover deadlines and inline details (#22)', () => {
  it('shows when each opportunity closes, as a Puerto Rico date with its year', async () => {
    renderAt('/student')
    const card = await screen.findByRole('article', { name: 'Summer Software Internship' })
    const closes = within(card).getByText('Jun 14, 2027')
    expect(closes.tagName).toBe('TIME')
    expect(closes).toHaveAttribute('datetime', '2027-06-14T16:00:00Z')
    expect(card).toHaveTextContent('Closes Jun 14, 2027')
  })

  it.each([true, false])(
    'shows the saved research form only when supplied (%s)',
    async (linked) => {
      const url = 'https://example.org/research/form'
      mockRoleApi({
        getStudentFeed: async () => [{ ...fixtures.feed[0], type: 'Research participation' }],
        getListingDetail: async (id) => ({
          ...(await listingDetailFor(id)),
          category: 'RESEARCH_PARTICIPATION',
          externalFormUrl: linked ? url : null,
        }),
      })
      renderAt('/student?category=RESEARCH_PARTICIPATION')
      const card = await screen.findByRole('article', { name: fixtures.feed[0].title })
      await userEvent.click(within(card).getByRole('button', { name: 'View details' }))
      const details = await within(card).findByRole('region', { name: 'Listing details' })
      const link = within(details).queryByRole('link', { name: 'Open research participation form' })
      if (linked) expect(link).toHaveAttribute('href', url)
      else expect(link).not.toBeInTheDocument()
    },
  )

  it('opens details in place with a button that names the region it controls', async () => {
    renderAt('/student')
    const card = await screen.findByRole('article', { name: 'Community Health Data Project' })
    const toggle = within(card).getByRole('button', { name: 'View details' })
    const regionId = toggle.getAttribute('aria-controls')
    expect(regionId).toBeTruthy()
    expect(card.querySelector(`#${CSS.escape(regionId!)}`)).not.toBeNull()

    await userEvent.click(toggle)
    expect(toggle).toHaveAttribute('aria-expanded', 'true')
    const details = await within(card).findByRole('region', { name: 'Listing details' })
    expect(details).toHaveTextContent('Application deadline: May 30, 2027')
    expect(details.closest(`#${CSS.escape(regionId!)}`)).not.toBeNull()
  })

  it('says a listing is no longer available when its details return 404', async () => {
    mockRoleApi({ getListingDetail: () => apiFailure(404, 'Listing not found.') })
    renderAt('/student')
    const card = await screen.findByRole('article', { name: 'Summer Software Internship' })
    await userEvent.click(within(card).getByRole('button', { name: 'View details' }))

    expect(
      await within(card).findByText(/This opportunity is no longer available/),
    ).toBeInTheDocument()
    expect(within(card).queryByRole('button', { name: 'Try again' })).not.toBeInTheDocument()
  })

  it('offers a retry when details fail for another reason', async () => {
    const api = mockRoleApi({ getListingDetail: () => apiFailure(500) })
    renderAt('/student')
    const card = await screen.findByRole('article', { name: 'Summer Software Internship' })
    await userEvent.click(within(card).getByRole('button', { name: 'View details' }))

    const alert = await within(card).findByRole('alert')
    api.getListingDetail.mockImplementation((id) => listingDetailFor(id))
    await userEvent.click(within(alert).getByRole('button', { name: 'Try again' }))
    expect(await within(card).findByRole('region', { name: 'Listing details' })).toBeInTheDocument()
  })

  it('has no axe violations with details open and with a 404 message', async () => {
    mockRoleApi({
      getListingDetail: (id) =>
        id === fixtures.feed[1].id ? apiFailure(404) : listingDetailFor(id),
    })
    renderAt('/student?category=CAPSTONE')
    for (const name of ['Community Health Data Project', 'Summer Software Internship']) {
      const card = await screen.findByRole('article', { name })
      await userEvent.click(within(card).getByRole('button', { name: 'View details' }))
    }
    await screen.findByRole('region', { name: 'Listing details' })
    await screen.findByText(/no longer available/)
    await screen.findByText('3 active')
    await expectNoAxeViolations()
  })
})
