import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { api } from '../../api/client'
import { routes } from '../../router'
import { mockRoleApi } from '../../test/mockApi'
import { fakeAuth, renderWithAuth } from '../../test/renderWithAuth'

vi.mock('../../api/roleData')

describe('Apply on organization listings (#31)', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
    mockRoleApi()
    // The Apply button first loads the student's applications; there are none.
    vi.spyOn(api, 'GET').mockImplementation((() =>
      Promise.resolve({
        data: [],
        error: undefined,
        response: new Response(null, { status: 200 }),
      })) as never)
  })

  it.each([
    ['Community Health Data Project', 'an office listing', true],
    ['Summer Software Internship', 'a company listing', true],
    ['Campus Accessibility Project', 'a student team project', false],
  ])('%s (%s) shows Apply: %s', async (title, _kind, shown) => {
    renderWithAuth(routes, '/student', fakeAuth({ roles: ['STUDENT'] }))
    const card = await screen.findByRole('article', { name: title })
    await userEvent.click(within(card).getByRole('button', { name: 'View details' }))
    const details = await within(card).findByRole('region', { name: 'Listing details' })
    if (shown) {
      expect(await within(details).findByRole('button', { name: 'Apply' })).toBeVisible()
    } else {
      expect(within(details).queryByRole('button', { name: 'Apply' })).toBeNull()
    }
  })
})
