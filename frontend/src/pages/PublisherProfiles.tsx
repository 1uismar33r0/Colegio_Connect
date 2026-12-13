import { Link } from 'react-router'
import { api, unwrap } from '../api/client'
import { useApiData } from '../api/useApiData'
import { AsyncContent } from '../components/AsyncContent'
import { EmptyState, PageHeading, Panel, StatusPill } from '../components/PagePieces'

const profiles = () => unwrap(api.GET('/api/me/publisher-profiles'))
const approvalLabels = { APPROVED: 'Approved', PENDING: 'Pending review', REJECTED: 'Not approved' }
const typeLabels = {
  UPRM_OFFICE: 'UPRM office',
  UPRM_DEPARTMENT: 'UPRM department',
  EXTERNAL_COMPANY: 'External company',
}

export function PublisherProfiles({ area }: { area: 'institution' | 'company' }) {
  const result = useApiData(profiles)
  const company = area === 'company'
  return (
    <>
      <PageHeading
        title={company ? 'Organization profile' : 'Office profile'}
        description={
          company
            ? 'Check your registration and approval status.'
            : 'Open the dashboard for an office or department you represent.'
        }
        action={
          <button className="secondary" onClick={result.reload}>
            Refresh profiles
          </button>
        }
      />
      <AsyncContent result={result} loadingLabel="Loading publisher profiles">
        {(records) => {
          const visible = records.filter((row) => (row.type === 'EXTERNAL_COMPANY') === company)
          if (!visible.length)
            return <EmptyState>No linked organizations are available.</EmptyState>
          return visible.map((row) => {
            const query = '?organizationId=' + row.id
            const approved = !company || row.approval === 'APPROVED'
            return (
              <Panel key={row.id} title={row.name} headingId={'profile-' + row.id}>
                <p>{typeLabels[row.type]}</p>
                {company && row.approval && <StatusPill>{approvalLabels[row.approval]}</StatusPill>}
                {row.description && <p>{row.description}</p>}
                {!approved && (
                  <p>
                    Open your dashboard for the registration decision. Publishing requires approval.
                  </p>
                )}
                <div className="card-actions">
                  <Link className="button-link" to={'/' + area + query}>
                    Open {row.name}
                  </Link>
                  {approved && (
                    <Link className="button-link secondary" to={'/' + area + '/responses' + query}>
                      Responses for {row.name}
                    </Link>
                  )}
                  {company && approved && (
                    <Link className="button-link secondary" to={'/company/interests' + query}>
                      Sent interest for {row.name}
                    </Link>
                  )}
                </div>
              </Panel>
            )
          })
        }}
      </AsyncContent>
    </>
  )
}
