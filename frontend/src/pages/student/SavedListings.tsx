import { useCallback, useRef, useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import { FEED_PAGE_SIZE } from '../../api/listingOptions'
import { getSavedListings, unsaveListing, type SavedListing } from '../../api/roleData'
import { useApiData } from '../../api/useApiData'
import { AsyncContent } from '../../components/AsyncContent'
import { EmptyState, PageHeading } from '../../components/PagePieces'
import { Pager } from '../../components/Pager'
import { dateWithYear } from '../format'
import { OpportunityCard } from './StudentDiscover'

/** Saved opportunities (#23, US7): revisit, open and remove the listings a student saved. */
export function SavedListings() {
  const [params, setParams] = useSearchParams()
  const page = Math.max(0, Number.parseInt(params.get('page') ?? '0', 10) || 0)
  const load = useCallback(() => getSavedListings(page), [page])
  const saved = useApiData(load)
  const [message, setMessage] = useState('')
  const listHeading = useRef<HTMLHeadingElement>(null)

  // The removed card disappears, so focus moves to the list heading instead of being lost.
  const removed = () => {
    setMessage('Removed from saved.')
    saved.reload()
    listHeading.current?.focus()
  }

  return (
    <>
      <PageHeading
        title="Saved opportunities"
        description="Opportunities you saved to come back to later, newest first."
      />
      <section aria-labelledby="saved-heading">
        <h2 id="saved-heading" ref={listHeading} tabIndex={-1}>
          Your saved list
        </h2>
        {/* Always mounted, so screen readers hear each removal. */}
        <p role="status" className="hint">
          {message}
        </p>
        <AsyncContent result={saved} loadingLabel="Loading your saved opportunities…">
          {(items) =>
            items.length === 0 ? (
              <EmptyState>
                {page > 0 ? (
                  'There are no more saved opportunities.'
                ) : (
                  <>
                    You haven't saved any opportunities yet.{' '}
                    <Link to="/student">Find opportunities</Link>
                  </>
                )}
              </EmptyState>
            ) : (
              <>
                <ul className="card-list">
                  {items.map((item) => (
                    <li key={item.listingId}>
                      {item.available && item.listing ? (
                        <OpportunityCard
                          item={item.listing}
                          canSave
                          initiallySaved
                          onSavedChange={(isSaved) => !isSaved && removed()}
                        />
                      ) : (
                        <UnavailableCard item={item} onRemoved={removed} />
                      )}
                    </li>
                  ))}
                </ul>
                <Pager
                  label="Saved opportunity pages"
                  page={page}
                  hasNext={items.length === FEED_PAGE_SIZE}
                  onChange={(next) => setParams(next > 0 ? { page: String(next) } : {})}
                />
              </>
            )
          }
        </AsyncContent>
      </section>
    </>
  )
}

/**
 * A saved listing that closed, expired or was removed. The backend sends no listing content
 * for it, so only the save date and a way to remove it are shown.
 */
function UnavailableCard({ item, onRemoved }: { item: SavedListing; onRemoved: () => void }) {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const headingId = `saved-unavailable-${item.listingId}`
  const remove = async () => {
    if (busy) return
    setBusy(true)
    setError('')
    try {
      await unsaveListing(item.listingId)
      onRemoved()
    } catch {
      setError('This saved opportunity could not be removed. Please try again.')
      setBusy(false)
    }
  }
  return (
    <article className="card" aria-labelledby={headingId}>
      <h3 id={headingId}>Opportunity no longer available</h3>
      <p>It may have closed or been removed by its publisher or a moderator.</p>
      <p className="hint">
        Saved <time dateTime={item.savedAt}>{dateWithYear(item.savedAt)}</time>
      </p>
      <div className="card-actions">
        <button
          type="button"
          className="secondary"
          aria-disabled={busy || undefined}
          onClick={remove}
        >
          Remove from saved
        </button>
        {error && (
          <span role="alert" className="field-error">
            {error}
          </span>
        )}
      </div>
    </article>
  )
}
