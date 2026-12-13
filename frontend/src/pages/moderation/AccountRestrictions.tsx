import { useCallback, useState } from 'react'
import { changeRestriction, getRestrictions } from '../../api/admin'
import { useApiData } from '../../api/useApiData'
import { describeFailure } from '../../auth/useFormSubmit'
import { AsyncContent } from '../../components/AsyncContent'
import { Panel } from '../../components/PagePieces'
import type { components } from '../../api/schema'

type Action = NonNullable<components['schemas']['RestrictionRequest']['action']>
export function AccountRestrictions({ id, onChanged }: { id: string; onChanged?: () => void }) {
  const load = useCallback(() => getRestrictions(id), [id])
  const restrictions = useApiData(load)
  const [action, setAction] = useState<Action>()
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string>()
  async function submit() {
    if (!action || busy) return
    setBusy(true)
    setError(undefined)
    try {
      await changeRestriction(id, { action })
      onChanged?.()
    } catch (e) {
      setError(describeFailure(e).message)
    } finally {
      setBusy(false)
      setAction(undefined)
      restrictions.reload()
    }
  }
  return (
    <Panel title="Account restrictions" headingId="account-restrictions">
      {error && <p role="alert">{error}</p>}
      <AsyncContent result={restrictions} loadingLabel="Loading restrictions…">
        {(data) => (
          <>
            <p>Account status: {data.status}</p>
            <p>
              {data.reviewRequired
                ? 'Poster flag requires submission review.'
                : 'No poster review flag.'}
            </p>
            {action ? (
              <div role="group" aria-label="Confirm account action">
                <p>
                  {action === 'SUSPEND'
                    ? 'Suspend this account and block its current sessions and future sign-ins?'
                    : 'Clear the review flag on this poster across memberships?'}
                </p>
                <button disabled={busy} onClick={() => void submit()}>
                  Confirm account action
                </button>
                <button className="secondary" disabled={busy} onClick={() => setAction(undefined)}>
                  Cancel
                </button>
              </div>
            ) : (
              <div className="inline-actions">
                {data.reviewRequired && (
                  <button onClick={() => setAction('CLEAR_POSTER_FLAG')}>Clear poster flag</button>
                )}
                {data.status === 'ACTIVE' && (
                  <button onClick={() => setAction('SUSPEND')}>Suspend account</button>
                )}
              </div>
            )}
          </>
        )}
      </AsyncContent>
    </Panel>
  )
}
