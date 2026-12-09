import { useCallback, useState } from 'react'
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

const PENDING_NOTE_ID = 'review-pending-note'

export function ReviewQueue({ reportedOnly = false }: { reportedOnly?: boolean }) {
  const [page, setPage] = useState(0)
  const load = useCallback(() => getReviewQueue(page, reportedOnly), [page, reportedOnly])
  const queue = useApiData(load)

  return (
    <>
      <PageHeading
        title={reportedOnly ? 'Reports' : 'Review queue'}
        description="Triage submissions and keep the community safe."
      />
      <p id={PENDING_NOTE_ID} className="hint">
        Review actions open with the company approval screens (#16) and listing moderation tools
        (#39).
      </p>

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
                            {item.reason === 'REPORTED_LISTING'
                              ? 'Reported listing'
                              : 'New organization'}
                          </td>
                          <td>
                            {item.submittedBy}
                            {item.sourceLabel && <ListingSourceLabel label={item.sourceLabel} />}
                          </td>
                          <td>
                            <button
                              type="button"
                              className="secondary small"
                              disabled
                              aria-describedby={PENDING_NOTE_ID}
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
