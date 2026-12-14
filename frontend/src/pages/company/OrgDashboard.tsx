import { Link, useSearchParams } from 'react-router'
import { getCompanyDashboard, type ApprovalStatus } from '../../api/roleData'
import { Notice } from '../../components/Notice'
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
import { shortDate, twoDigits } from '../format'

// The organization's persisted approval state (#16), as the backend reports it.
const APPROVAL_LABEL: Record<ApprovalStatus, string> = {
  PENDING: 'Pending approval',
  APPROVED: 'Approved',
  REJECTED: 'Not approved',
}

import { Publishing } from './Publishing'

export function OrgDashboard() {
  const [params] = useSearchParams()
  const org = params.get('organizationId')
  const scope = org ? new URLSearchParams({ organizationId: org }).toString() : ''
  return (
    <>
      <PageHeading
        title="Organization dashboard"
        action={
          <Link
            className="button-link secondary"
            to="/listings?sourceLabel=VERIFIED_STUDENT_PROJECT"
          >
            Find student projects
          </Link>
        }
        description="Share opportunities and manage student interest."
      />

      <OrganizationScope
        kind="organization"
        load={getCompanyDashboard}
        loadingLabel="Loading your organization dashboard…"
      >
        {({ stats, active, attention }, refresh) => (
          <>
            {stats.approvalStatus === 'APPROVED' ? (
              <Publishing refreshDashboard={refresh} />
            ) : (
              <button disabled>+ Post an opportunity</button>
            )}
            {stats.approvalStatus === 'PENDING' && (
              <Notice>
                Your organization is waiting for administrator approval. You can view this
                dashboard, but you can't post opportunities until it's approved.
              </Notice>
            )}
            {stats.approvalStatus === 'REJECTED' && (
              <Notice>
                Your organization's registration was not approved. Contact an administrator if you
                think this is a mistake.
              </Notice>
            )}

            {stats.decisionReason && <p>Decision reason: {stats.decisionReason}</p>}

            <StatTiles label="Organization summary">
              <StatTile label="Active listings" value={twoDigits(stats.activeListings)} />
              <StatTile label="Student responses" value={twoDigits(stats.responses)} />
              <StatTile label="Approval status" value={APPROVAL_LABEL[stats.approvalStatus]} />
            </StatTiles>

            <div className="columns">
              <Panel title="Active opportunities" headingId="company-active-heading">
                {active.length === 0 ? (
                  <EmptyState>You have no active opportunities.</EmptyState>
                ) : (
                  <ul className="rows">
                    {active.map((l) => (
                      <li key={l.id} className="row">
                        <div>
                          <strong>{l.title}</strong>
                          <ListingSourceLabel label={l.sourceLabel} />
                          <span className="hint">
                            {l.type} · Closes{' '}
                            <time dateTime={l.closesAt}>{shortDate(l.closesAt)}</time>
                          </span>
                        </div>
                        <StatusPill>
                          {l.responses} {l.responses === 1 ? 'response' : 'responses'}
                        </StatusPill>
                      </li>
                    ))}
                  </ul>
                )}
              </Panel>

              <Panel title="Needs attention" headingId="company-attention-heading">
                <ul className="rows">
                  <li className="row">
                    <div>
                      <strong>New student responses</strong>
                      {stats.approvalStatus === 'APPROVED' && (
                        <Link to={{ pathname: '/company/responses', search: scope }}>
                          Review and follow up
                        </Link>
                      )}
                    </div>
                    <StatusPill>{attention.newResponses} new</StatusPill>
                  </li>
                  <li className="row">
                    <div>
                      <strong>Organization approval</strong>
                      <span className="hint">Reviewed by a Colegio Connect administrator</span>
                    </div>
                    <StatusPill>{APPROVAL_LABEL[stats.approvalStatus]}</StatusPill>
                  </li>
                </ul>
              </Panel>
            </div>
          </>
        )}
      </OrganizationScope>
    </>
  )
}
