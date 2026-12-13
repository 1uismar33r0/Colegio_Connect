import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, it, vi } from 'vitest'
import { expectNoAxeViolations } from '../test/mockApi'
import { ContactReview, RequestStatus } from './SponsorshipReview'

it.each(['student', 'representative'] as const)(
  'starts with no selections for the %s and clears them on a new preview',
  async (actor) => {
    const preview = {
      requestId: 'first',
      actor,
      recipient: 'Recipient',
      revision: 'a',
      choices: [{ key: 'EMAIL', label: 'My email', value: 'self@example.test' }],
    }
    const cancel = vi.fn()
    const { rerender } = render(
      <main>
        <ContactReview preview={preview} state="review" onCancel={cancel} />
      </main>,
    )
    const checkbox = screen.getByRole('checkbox', { name: /My email/ })
    expect(checkbox).not.toBeChecked()
    await userEvent.click(checkbox)
    expect(screen.getByText(/Selected for review/)).toBeVisible()
    await expectNoAxeViolations()
    rerender(
      <main>
        <ContactReview preview={{ ...preview, revision: 'b' }} state="review" onCancel={cancel} />
      </main>,
    )
    expect(screen.getByRole('checkbox')).not.toBeChecked()
    await userEvent.click(screen.getByRole('checkbox'))
    rerender(
      <main>
        <ContactReview
          preview={{ ...preview, requestId: 'second', revision: 'b' }}
          state="review"
          onCancel={cancel}
        />
      </main>,
    )
    expect(screen.getByRole('checkbox')).not.toBeChecked()
    await userEvent.click(screen.getByRole('button', { name: 'Cancel' }))
    expect(cancel).toHaveBeenCalledOnce()
  },
)
it.each(['conflict', 'unavailable', 'loading', 'decline', 'error'] as const)(
  'removes preview values for %s',
  (state) => {
    render(
      <ContactReview
        preview={{
          requestId: 'first',
          actor: 'student',
          recipient: 'Company',
          revision: '1',
          choices: [{ key: 'EMAIL', label: 'My email', value: 'self@example.test' }],
        }}
        state={state}
        onCancel={() => {}}
      />,
    )
    expect(screen.queryByText(/@/)).toBeNull()
    expect(screen.queryByRole('checkbox')).toBeNull()
  },
)
it.each(['PENDING', 'ACCEPTED', 'DECLINED', 'UNRECOGNIZED'])(
  'history never renders contact values for %s',
  (status) => {
    render(<RequestStatus status={status} available />)
    expect(screen.queryByText(/@/)).toBeNull()
    expect(screen.queryByText('UNRECOGNIZED')).toBeNull()
    expect(screen.queryByRole('button')).toBeNull()
  },
)
