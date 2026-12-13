import { useEffect, useState } from 'react'
import { ApiError } from '../../api/problem'
import { getSavedState, saveListing, unsaveListing } from '../../api/roleData'

/**
 * Save / remove-from-saved toggle for one listing (#23). Its own status line announces the
 * result, so a screen reader hears it without focus moving.
 */
export function SaveListingButton({
  listingId,
  initiallySaved,
  onChange,
}: {
  listingId: string
  /** Known state (the Saved page); otherwise it is read from the backend. */
  initiallySaved?: boolean
  onChange?: (saved: boolean) => void
}) {
  const [saved, setSaved] = useState<boolean | undefined>(initiallySaved)
  const [busy, setBusy] = useState(false)
  const [message, setMessage] = useState('')
  const [error, setError] = useState('')

  useEffect(() => {
    if (initiallySaved !== undefined) return
    let cancelled = false
    // If the state can't be read, the button still works: saving is idempotent.
    getSavedState(listingId).then(
      (value) => !cancelled && setSaved(value),
      () => !cancelled && setSaved(false),
    )
    return () => {
      cancelled = true
    }
  }, [listingId, initiallySaved])

  const toggle = async () => {
    if (busy) return
    const next = !saved
    setBusy(true)
    setMessage('')
    setError('')
    try {
      await (next ? saveListing(listingId) : unsaveListing(listingId))
      setSaved(next)
      setMessage(next ? 'Saved. Find it under Saved opportunities.' : 'Removed from saved.')
      onChange?.(next)
    } catch (e) {
      setError(
        e instanceof ApiError && e.status === 404
          ? 'This opportunity is no longer available, so it could not be saved.'
          : 'Your saved opportunities could not be updated. Please try again.',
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
        // aria-disabled, not disabled, while busy: a disabled button drops keyboard focus.
        disabled={saved === undefined}
        aria-disabled={busy || undefined}
        onClick={toggle}
      >
        {saved ? 'Remove from saved' : 'Save'}
      </button>
      <span role="status" className="hint">
        {message}
      </span>
      {error && (
        <span role="alert" className="field-error">
          {error}
        </span>
      )}
    </>
  )
}
