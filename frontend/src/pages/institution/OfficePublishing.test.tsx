import { fireEvent, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { api } from '../../api/client'
import { routes } from '../../router'
import { fakeAuth, renderWithAuth } from '../../test/renderWithAuth'

vi.mock('../../api/roleData')

function reply(data: unknown, status = 200) {
  return Promise.resolve({ data, error: undefined, response: new Response(null, { status }) })
}

const renderPage = () =>
  renderWithAuth(routes, '/institution/opportunities', fakeAuth({ roles: ['INSTITUTIONAL'] }))

describe('Office publishing (#20)', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
    vi.spyOn(api, 'GET').mockImplementation(() => reply([]) as never)
    vi.spyOn(api, 'POST').mockImplementation(() => reply('new-id', 201) as never)
  })

  it('offers all six categories and the form link only for research participation', async () => {
    renderPage()
    await userEvent.click(await screen.findByRole('button', { name: '+ Post an opportunity' }))
    const category = screen.getByLabelText('Category')
    expect(screen.getAllByRole('option')).toHaveLength(6)
    expect(screen.queryByLabelText(/External form link/)).toBeNull()

    await userEvent.selectOptions(category, 'RESEARCH_PARTICIPATION')
    expect(screen.getByLabelText(/External form link/)).toBeVisible()

    await userEvent.selectOptions(category, 'JOB')
    expect(screen.queryByLabelText(/External form link/)).toBeNull()
  })

  it('opens the applicants of a published listing from the office endpoint (#33)', async () => {
    vi.spyOn(api, 'GET').mockImplementation(((path: string) =>
      reply(
        path === '/api/institution/listings'
          ? [
              {
                id: 'listing-1',
                title: 'Lab assistant',
                category: 'RESEARCH_POSITION',
                status: 'PUBLISHED',
              },
            ]
          : [],
      )) as never)
    renderPage()
    await userEvent.click(await screen.findByRole('button', { name: 'Applicants' }))
    expect(await screen.findByText('No active applications.')).toBeVisible()
    expect(api.GET).toHaveBeenCalledWith(
      '/api/institution/listings/{listing}/applicants',
      expect.objectContaining({ params: { path: { listing: 'listing-1' } } }),
    )
  })

  it('saves a draft with the chosen category', async () => {
    renderPage()
    await userEvent.click(await screen.findByRole('button', { name: '+ Post an opportunity' }))
    await userEvent.type(screen.getByLabelText(/^Title/), 'Lab assistant')
    await userEvent.type(screen.getByLabelText(/^Description/), 'Help in the lab')
    await userEvent.type(screen.getByLabelText(/^Research tasks and requirements/), 'Basic Python')
    fireEvent.change(screen.getByLabelText(/^Application deadline/), {
      target: { value: '2027-01-15' },
    })
    await userEvent.click(screen.getByRole('button', { name: 'Save draft' }))

    expect(await screen.findByText('Draft saved.')).toBeVisible()
    expect(api.POST).toHaveBeenCalledWith(
      '/api/institution/listings',
      expect.objectContaining({
        body: expect.objectContaining({
          title: 'Lab assistant',
          category: 'RESEARCH_POSITION',
          categoryDetail: 'Basic Python',
          version: 0,
        }),
      }),
    )
  })
})
