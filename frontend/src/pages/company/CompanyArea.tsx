import { useCallback, useState } from 'react'
import { Link } from 'react-router'
import { getCompanySummaries, getCompanyListingSummaries } from '../../api/admin'
import { useApiData } from '../../api/useApiData'
import { useAuth } from '../../auth/useAuth'
import { AsyncContent } from '../../components/AsyncContent'
import { Pager } from '../../components/Pager'
import { ListingReview } from '../moderation/ListingReview'
import { PublisherResponses } from '../PublisherResponses'
import { OrgDashboard } from './OrgDashboard'

function CompanyListings({ id }: { id: string }) {
  const [page, setPage] = useState(0)
  const [selected, setSelected] = useState<string>()
  const [decision, setDecision] = useState<string>()
  const listings = useApiData(useCallback(() => getCompanyListingSummaries(id, page), [id, page]))
  return (
    <>
      <h3>Submitted listings</h3>
      {decision && <p role="status">Listing decision recorded. Status: {decision}.</p>}
      <AsyncContent result={listings} loadingLabel="Loading listings…">
        {(rows) => (
          <>
            {rows.length === 0 && <p>No submitted listings on this page.</p>}
            <ul>
              {rows.map((l) => (
                <li key={l.id}>
                  {l.title} · {l.status}{' '}
                  {l.reviewable && (
                    <button onClick={() => setSelected(l.id)}>Review {l.title}</button>
                  )}
                </li>
              ))}
            </ul>
            <Pager
              label="Listing pages"
              page={page}
              hasNext={rows.length === 20}
              onChange={setPage}
            />
          </>
        )}
      </AsyncContent>
      {selected && (
        <ListingReview
          id={selected}
          onClose={() => setSelected(undefined)}
          onDecision={(status) => {
            setDecision(status)
            setSelected(undefined)
            listings.reload()
          }}
        />
      )}
    </>
  )
}

/** With `nested`, the oversight is a titled panel inside a page that has its own heading. */
export function CompanyOversight({ nested = false }: { nested?: boolean }) {
  const [page, setPage] = useState(0)
  const [selected, setSelected] = useState<string>()
  const companies = useApiData(useCallback(() => getCompanySummaries(page), [page]))
  const Heading = nested ? 'h2' : 'h1'
  return (
    <section
      className={nested ? 'panel' : undefined}
      aria-labelledby={nested ? 'company-oversight-heading' : undefined}
    >
      <Heading id={nested ? 'company-oversight-heading' : undefined}>Company oversight</Heading>
      <AsyncContent result={companies} loadingLabel="Loading companies…">
        {(rows) => (
          <>
            {rows.length === 0 && (
              <p>{page === 0 ? 'No external companies are registered.' : 'No more companies.'}</p>
            )}
            <ul>
              {rows.map((c) => (
                <li key={c.id}>
                  <button
                    aria-expanded={selected === c.id}
                    onClick={() => setSelected(selected === c.id ? undefined : c.id)}
                  >
                    {c.name}
                  </button>{' '}
                  · {c.status}
                  {selected === c.id && (
                    <>
                      {c.status === 'PENDING' && (
                        <Link to="/moderation">Review company in moderation queue</Link>
                      )}
                      <CompanyListings id={c.id} />
                    </>
                  )}
                </li>
              ))}
            </ul>
            <Pager
              label="Company pages"
              page={page}
              hasNext={rows.length === 20}
              onChange={(next) => {
                setSelected(undefined)
                setPage(next)
              }}
            />
          </>
        )}
      </AsyncContent>
    </section>
  )
}

export function CompanyArea({ responses = false }: { responses?: boolean }) {
  const { roles } = useAuth()
  const [context, setContext] = useState('moderation')
  const memberView = responses ? <PublisherResponses area="company" /> : <OrgDashboard />
  if (!roles.includes('MODERATOR')) return memberView
  const represents = roles.includes('COMPANY')
  return (
    <>
      {represents && (
        <label>
          Company context{' '}
          <select value={context} onChange={(e) => setContext(e.target.value)}>
            <option value="moderation">Company oversight</option>
            <option value="representative">My organization</option>
          </select>
        </label>
      )}
      {represents && context === 'representative' ? memberView : <CompanyOversight />}
    </>
  )
}
