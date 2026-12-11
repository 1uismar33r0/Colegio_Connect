import { useId, useRef, useState, type FormEvent } from 'react'
import { reportListing, type FeedItem } from '../../api/roleData'
import { ApiError } from '../../api/problem'

export function ReportListingDialog({ item }: { item: FeedItem }) {
  const dialog = useRef<HTMLDialogElement>(null)
  const id = useId()
  const [reason, setReason] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [received, setReceived] = useState(false)

  async function submit(event: FormEvent) {
    event.preventDefault()
    if (busy || !reason.trim()) return
    setBusy(true)
    setError('')
    try {
      await reportListing(item.id, reason.trim())
      dialog.current?.close()
      setReceived(true)
    } catch (problem) {
      setError(
        problem instanceof ApiError && problem.status === 404
          ? 'This listing is no longer available.'
          : 'Could not submit your report. Please try again.',
      )
    } finally {
      setBusy(false)
    }
  }

  return (
    <>
      <button
        type="button"
        className="secondary"
        aria-haspopup="dialog"
        aria-disabled={received}
        onClick={() => {
          if (received) return
          setReason('')
          setError('')
          dialog.current?.showModal()
        }}
      >
        Report listing
      </button>
      <span role="status">{received && 'Report received.'}</span>
      <dialog
        ref={dialog}
        aria-labelledby={id}
        className="report-dialog"
        onCancel={(event) => {
          if (busy) event.preventDefault()
        }}
      >
        <form onSubmit={submit}>
          <h2 id={id}>Report {item.title}</h2>
          <label htmlFor={id + '-reason'}>Reason</label>
          <textarea
            id={id + '-reason'}
            rows={4}
            required
            maxLength={500}
            value={reason}
            onChange={(event) => setReason(event.target.value)}
          />
          {error && <p role="alert">{error}</p>}
          <div className="card-actions">
            <button type="submit" disabled={busy || !reason.trim()}>
              {busy ? 'Submitting…' : 'Submit report'}
            </button>
            <button
              type="button"
              className="secondary"
              disabled={busy}
              onClick={() => dialog.current?.close()}
            >
              Cancel
            </button>
          </div>
        </form>
      </dialog>
    </>
  )
}
