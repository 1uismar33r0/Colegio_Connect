import { useCallback, useRef, useState } from 'react'
import { getReviewQueue } from '../../api/admin'
import { useApiData } from '../../api/useApiData'
import { AsyncContent } from '../../components/AsyncContent'
import {
  EmptyState,
  PageHeading,
  Panel,
  StatTile,
  StatTiles,
  ListingSourceLabel,
} from '../../components/PagePieces'
import { Pager } from '../../components/Pager'
import { twoDigits } from '../format'
import { ListingReview } from './ListingReview'
import { Notice } from '../../components/Notice'

const PENDING_NOTE_ID = 'review-pending-note'

export function ReviewQueue({ reportedOnly = false }: { reportedOnly?: boolean }) {
  const [page, setPage] = useState(0)
  const [selected, setSelected] = useState<string>()
  const [notice, setNotice] = useState<string>()
  const opener = useRef<HTMLButtonElement>(null)
  const load = useCallback(() => getReviewQueue(page, reportedOnly), [page, reportedOnly])
  const queue = useApiData(load)

  return (
    <>
      <PageHeading
        title={reportedOnly ? 'Reports' : 'Review queue'}
        description="Triage submissions and keep the community safe."
      />
      <p id={PENDING_NOTE_ID} className="hint">
        Company applications are handled by the company approval screens (#16).
      </p>
      {notice && <Notice>{notice}</Notice>}
      {selected && (
        <ListingReview
          key={selected}
          id={selected}
          onClose={() => {
            setSelected(undefined)
            opener.current?.focus()
          }}
          onDecision={(state) => {
            setSelected(undefined)
            setNotice(`Listing decision recorded. Status: ${state}.`)
            setPage(0)
            queue.reload()
          }}
        />
      )}

      <AsyncContent result={queue} loadingLabel="Loading the review queue…">
        {({ items, stats }) => (
          <>
            <StatTiles label="Queue summary">
              <StatTile label="Awaiting review" value={twoDigits(stats.awaitingReview)} />
              <StatTile label="Reported listings" value={twoDigits(stats.reportedListings)} />
              <StatTile label="Pending verification" value={twoDigits(stats.pendingVerification)} />
            </StatTiles>

            <Panel title="Items requiring review" headingId="review-items-heading">
              {items.length === 0 ? (
                <EmptyState>Nothing is waiting for review.</EmptyState>
              ) : (
                <div className="table-wrap">
                  <table aria-labelledby="review-items-heading">
                    <thead>
                      <tr>
                        <th scope="col">Submission</th>
                        <th scope="col">Reason</th>
                        <th scope="col">Source</th>
                        <th scope="col">Actions</th>
                      </tr>
                    </thead>
                    <tbody>
                      {items.map((item) => (
                        <tr key={item.reason + item.id}>
                          <td>{item.submission}</td>
                          <td>
                            {
                              {
                                REPORTED_LISTING: 'Reported listing',
                                NEW_ORGANIZATION: 'New organization',
                                PENDING_LISTING: 'Awaiting publication',
                                HELD_LISTING: 'Hidden listing',
                              }[item.reason]
                            }
                          </td>
                          <td>
                            {item.submittedBy}
                            {item.sourceLabel && <ListingSourceLabel label={item.sourceLabel} />}
                          </td>
                          <td>
                            <button
                              type="button"
                              className="secondary small"
                              disabled={item.reason === 'NEW_ORGANIZATION'}
                              aria-describedby={
                                item.reason === 'NEW_ORGANIZATION' ? PENDING_NOTE_ID : undefined
                              }
                              onClick={(event) => {
                                opener.current = event.currentTarget
                                setNotice(undefined)
                                setSelected(item.id)
                              }}
                              aria-label={`Review ${item.submission}`}
                            >
                              Review
                            </button>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
              <Pager
                label="Review queue pages"
                page={page}
                totalPages={Math.ceil(
                  (reportedOnly ? stats.reportedListings : stats.awaitingReview) / 20,
                )}
                onChange={setPage}
              />
            </Panel>
          </>
        )}
      </AsyncContent>
    </>
  )
}
