import { useState } from 'react'
import { StatusPill } from '../components/PagePieces'

const history = {
  PENDING: ['Pending', 'No contact details have been released.'],
  ACCEPTED: ['Accepted', 'Contact details are kept separate from this receipt.'],
  DECLINED: ['Declined', 'No contact details were released.'],
} as const

export function RequestStatus({ status, available }: { status: string; available: boolean }) {
  const [label, note] = Object.hasOwn(history, status)
    ? history[status as keyof typeof history]
    : ['Status unavailable', 'Refresh your requests to check the latest status.']
  return (
    <>
      <StatusPill>{label}</StatusPill>
      <p className="hint">
        {available
          ? note
          : 'This project is no longer available. This receipt is for your records.'}
      </p>
    </>
  )
}

// Pairing preview only. No live route, action callback, contact read or submission.
type Preview = {
  requestId: string
  actor: 'student' | 'representative'
  recipient: string
  revision: string
  choices: ReadonlyArray<{ key: string; label: string; value: string }>
}
type Props = {
  preview: Preview
  state: 'review' | 'conflict' | 'loading' | 'unavailable' | 'decline' | 'error'
  onCancel: () => void
}
const notices = {
  conflict: 'The request changed. Reload it and review your choices again.',
  loading: 'Loading your own contact preview...',
  unavailable: 'This request is unavailable.',
  decline: 'Declining shares no contact information.',
  error: 'Unable to confirm the current request. Refresh before continuing.',
}
export function ContactReview({ preview, state, onCancel }: Props) {
  return (
    <section aria-label="Contact review">
      {state === 'review' ? (
        <OwnFields
          key={JSON.stringify([preview.requestId, preview.actor, preview.revision])}
          preview={preview}
        />
      ) : (
        <p role={state === 'conflict' || state === 'error' ? 'alert' : 'status'}>
          {notices[state]}
        </p>
      )}
      <button type="button" className="secondary" onClick={onCancel}>
        Cancel
      </button>
    </section>
  )
}

function OwnFields({ preview }: { preview: Preview }) {
  const [selected, setSelected] = useState<string[]>([])
  return (
    <>
      <h2>Review your own contact information</h2>
      <p>Recipient: {preview.recipient}</p>
      <p>
        {preview.actor === 'student'
          ? 'You cannot authorize sharing for a teammate.'
          : 'You cannot authorize sharing for another representative.'}
      </p>
      <fieldset>
        <legend>Your contact fields</legend>
        {preview.choices.map((field) => (
          <label key={field.key}>
            <input
              type="checkbox"
              checked={selected.includes(field.key)}
              onChange={(e) =>
                setSelected(
                  e.target.checked
                    ? [...selected, field.key]
                    : selected.filter((key) => key !== field.key),
                )
              }
            />
            {field.label} <strong>{field.value}</strong>
          </label>
        ))}
      </fieldset>
      <p role="status">
        {selected.length
          ? 'Selected for review: ' +
            preview.choices
              .filter((f) => selected.includes(f.key))
              .map((f) => f.label)
              .join(', ')
          : 'No fields selected.'}
      </p>
    </>
  )
}
