import { useCallback, useEffect, useRef, useState } from 'react'
import { Link } from 'react-router'
import { decideListing, getModerationCase } from '../../api/admin'
import type { components } from '../../api/schema'
import { useApiData } from '../../api/useApiData'
import { describeFailure } from '../../auth/useFormSubmit'
import { AsyncContent } from '../../components/AsyncContent'
import { Panel } from '../../components/PagePieces'

type Action = components['schemas']['ListingDecision']['action']
const labels: Record<Action, string> = {
  APPROVE: 'Approve listing',
  REJECT: 'Reject listing',
  HIDE: 'Hide listing',
  CLEAR: 'Clear hold',
  REMOVE: 'Confirm violation and remove listing',
}
const actions: Record<string, Action[]> = {
  IN_REVIEW: ['APPROVE', 'REJECT'],
  PUBLISHED: ['HIDE'],
  HIDDEN: ['CLEAR', 'REMOVE'],
}
export function ListingReview({
  id,
  onClose,
  onDecision,
}: {
  id: string
  onClose: () => void
  onDecision: (status: string) => void
}) {
  const load = useCallback(() => getModerationCase(id), [id])
  const result = useApiData(load)
  const [error, setError] = useState<string>()
  const [busy, setBusy] = useState(false)
  const closeButton = useRef<HTMLButtonElement>(null)
  useEffect(() => {
    closeButton.current?.focus()
  }, [])
  const [confirm, setConfirm] = useState<Action>()
  async function decide(action: Action, revision: string) {
    if (busy) return
    setBusy(true)
    try {
      const decision = await decideListing(id, { action, revision })
      onDecision(decision.status)
    } catch (e) {
      setError(describeFailure(e).message)
      setConfirm(undefined)
      result.reload()
    } finally {
      setBusy(false)
    }
  }
  return (
    <Panel title="Listing review" headingId="listing-review-heading">
      <button
        ref={closeButton}
        type="button"
        className="secondary"
        disabled={busy}
        onClick={onClose}
      >
        Close review
      </button>
      {error && <p role="alert">{error} Check the current case before trying again.</p>}
      <AsyncContent result={result} loadingLabel="Loading listing review…">
        {(item) => (
          <>
            <h3>{item.title}</h3>
            <p>{item.summary}</p>
              {item.status === 'IN_REVIEW' && (
                <p className="hint">
                  Check the title, source and description for private contact details before approval.
                </p>
              )}
            <p>Status: {item.status}</p>
            {item.closesAt && <p>Deadline: {new Date(item.closesAt).toLocaleString()}</p>}
            <Link to={'/moderation/accounts?userId=' + item.publisherId}>
              Review poster account
            </Link>
            <h4>Open reports ({item.reports.length})</h4>
            <ul>
              {item.reports.map((report, index) => (
                <li key={index}>
                  {report.text}
                  {report.contributedToHold && ' · Included in this hold'}
                </li>
              ))}
            </ul>
            {confirm ? (
              <div role="group" aria-label="Confirm listing decision">
                <p>
                  {confirm === 'REMOVE'
                    ? 'Confirming this violation permanently removes the listing and requires review of the poster’s future submissions.'
                    : confirm === 'CLEAR'
                      ? 'Clear this hold and resolve its contributing reports? An expired listing will close.'
                      : labels[confirm] + '?'}
                </p>
                <button disabled={busy} onClick={() => void decide(confirm, item.revision)}>
                  Confirm decision
                </button>
                <button className="secondary" disabled={busy} onClick={() => setConfirm(undefined)}>
                  Cancel
                </button>
              </div>
            ) : (
              <div className="inline-actions">
                {(actions[item.status] ?? []).map((action) => (
                  <button
                    key={action}
                    onClick={() => {
                      setError(undefined)
                      setConfirm(action)
                    }}
                  >
                    {labels[action]}
                  </button>
                ))}
              </div>
            )}
          </>
        )}
      </AsyncContent>
    </Panel>
  )
}
