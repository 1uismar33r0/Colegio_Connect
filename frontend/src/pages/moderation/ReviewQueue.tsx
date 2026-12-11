import { useCallback, useRef, useState } from 'react'
import { decideCompany, getReviewQueue } from '../../api/admin'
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

export function ReviewQueue({ reportedOnly = false }: { reportedOnly?: boolean }) {
  const [page, setPage] = useState(0)
  const [company, setCompany] = useState<{
    id: string
    name: string
    email: string
    description?: string | null
  }>()
  const [busy, setBusy] = useState(false)
  const [reason, setReason] = useState('')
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
      {company && (
        <Panel title={company.name} headingId="company-review-title">
          <p>{company.email}</p>
          <p>{company.description}</p>
          <label>
            Decision reason (required for rejection)
            <textarea maxLength={500} value={reason} onChange={(e) => setReason(e.target.value)} />
          </label>
          {(['APPROVED', 'REJECTED'] as const).map((decision) => (
            <button
              key={decision}
              disabled={busy || (decision === 'REJECTED' && !reason.trim())}
              onClick={async () => {
                setBusy(true)
                try {
                  await decideCompany(company.id, { decision, reason: reason.trim() })
                  setNotice(company.name + (decision === 'APPROVED' ? ' approved.' : ' rejected.'))
                  setCompany(undefined)
                  setPage(0)
                  queue.reload()
                } catch {
                  setNotice(
                    'Company decision could not be recorded. Reload to check its current status.',
                  )
                } finally {
                  setBusy(false)
                }
              }}
            >
              {decision === 'APPROVED' ? 'Approve company' : 'Reject company'}
            </button>
          ))}
          <button disabled={busy} onClick={() => setCompany(undefined)}>
            Cancel
          </button>
        </Panel>
      )}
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
                              disabled={busy}
                              onClick={(event) => {
                                opener.current = event.currentTarget
                                setNotice(undefined)
                                if (item.reason === 'NEW_ORGANIZATION') {
                                  setSelected(undefined)
                                  setReason('')
                                  setCompany({
                                    id: item.id,
                                    name: item.submission,
                                    email: item.submittedBy,
                                    description: item.description,
                                  })
                                } else {
                                  setCompany(undefined)
                                  setSelected(item.id)
                                }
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
