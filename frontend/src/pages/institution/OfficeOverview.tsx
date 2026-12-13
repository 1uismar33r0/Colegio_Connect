import { Link, useSearchParams } from 'react-router'
import { getOfficeOverview, type ListingStatus } from '../../api/roleData'
import { OrganizationScope } from '../../components/OrganizationScope'
import {
  EmptyState,
  ListingSourceLabel,
  PageHeading,
  Panel,
  StatTile,
  StatTiles,
  StatusPill,
} from '../../components/PagePieces'
import { twoDigits } from '../format'

const STATUS_LABEL: Record<ListingStatus, string> = {
  PUBLISHED: 'Published',
  DRAFT: 'Draft',
  CLOSED: 'Closed',
}

export function OfficeOverview() {
  const [params] = useSearchParams()
  const scope = new URLSearchParams()
  if (params.has('organizationId')) scope.set('organizationId', params.get('organizationId')!)
  const opportunities = { pathname: '/institution/opportunities', search: scope.toString() }
  return (
    <>
      <PageHeading
        title="Office overview"
        description="Manage opportunities and connect with students."
        action={
          <Link className="button-link" to={opportunities}>
            + Create opportunity
          </Link>
        }
      />
      <p className="hint">To edit or manage a listing, open My opportunities.</p>

      <OrganizationScope
        kind="office or department"
        load={getOfficeOverview}
        loadingLabel="Loading your office overview…"
      >
        {({ stats, recent }) => (
          <>
            <StatTiles label="Office summary">
              <StatTile label="Published opportunities" value={twoDigits(stats.published)} />
              <StatTile label="New responses" value={twoDigits(stats.newResponses)} />
              <StatTile label="Drafts" value={twoDigits(stats.drafts)} />
            </StatTiles>

            <Panel title="Recent opportunities" headingId="office-recent-heading">
              {recent.length === 0 ? (
                <EmptyState>You haven't created any opportunities yet.</EmptyState>
              ) : (
                <div className="table-wrap">
                  <table aria-labelledby="office-recent-heading">
                    <thead>
                      <tr>
                        <th scope="col">Opportunity</th>
                        <th scope="col">Type</th>
                        <th scope="col">Responses</th>
                        <th scope="col">Status</th>
                        <th scope="col">Actions</th>
                      </tr>
                    </thead>
                    <tbody>
                      {recent.map((l) => (
                        <tr key={l.id}>
                          <td>
                            {l.title}
                            <ListingSourceLabel label={l.sourceLabel} />
                          </td>
                          <td>{l.type}</td>
                          <td>{l.newResponses === null ? '—' : `${l.newResponses} new`}</td>
                          <td>
                            <StatusPill>{STATUS_LABEL[l.status]}</StatusPill>
                          </td>
                          <td>
                            {l.status !== 'DRAFT' && l.newResponses != null && l.id ? (
                              <Link
                                to={{
                                  pathname: '/institution/responses',
                                  search: new URLSearchParams([
                                    ...scope.entries(),
                                    ['applicants', l.id],
                                  ]).toString(),
                                }}
                                aria-label={'View responses for ' + l.title}
                              >
                                View responses
                              </Link>
                            ) : l.status === 'DRAFT' ? (
                              <Link to={opportunities}>My opportunities</Link>
                            ) : (
                              <span className="hint">Poster only</span>
                            )}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </Panel>
          </>
        )}
      </OrganizationScope>
    </>
  )
}
