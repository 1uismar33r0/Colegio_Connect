import { useCallback } from 'react'
import { useSearchParams } from 'react-router'
import { api, unwrap } from '../api/client'
import { getCompanyDashboard } from '../api/roleData'
import { OrganizationScope } from '../components/OrganizationScope'
import { EmptyState, PageHeading } from '../components/PagePieces'
import { Applicants } from './student/Applications'

type Area = 'institution' | 'company'

export function PublisherResponses({ area }: { area: Area }) {
  const [params, setParams] = useSearchParams()
  const selected = params.get('applicants')
  const load = useCallback(
    async (organizationId?: string) => {
      const options = { params: { query: { organizationId } } }
      if (area === 'institution') return unwrap(api.GET('/api/institution/listings', options))
      const dashboard = await getCompanyDashboard(organizationId)
      if (dashboard.stats?.approvalStatus !== 'APPROVED') return null
      return unwrap(api.GET('/api/company/listings', options))
    },
    [area],
  )
  function select(id?: string) {
    const next = new URLSearchParams(params)
    next.delete('applicant')
    if (id) next.set('applicants', id)
    else next.delete('applicants')
    setParams(next)
  }
  return (
    <>
      <PageHeading
        title="Student responses"
        description="Choose an opportunity you posted to review its applications."
      />
      <OrganizationScope
        kind={area === 'company' ? 'organization' : 'office or department'}
        load={load}
        loadingLabel="Loading opportunities..."
      >
        {(entries) => {
          if (!entries) return <EmptyState>Viewing responses requires company approval.</EmptyState>
          const listings = entries.filter((item) => item.id && item.status !== 'DRAFT')
          const current = listings.find((item) => item.id === selected)
          if (selected && !current)
            return (
              <>
                <p role="alert">This opportunity is not available in this account.</p>
                <button onClick={() => select()}>Show my opportunities</button>
              </>
            )
          if (current?.id)
            return (
              <>
                <p>
                  <strong>{current.title}</strong>
                </p>
                <Applicants key={current.id} listing={current.id} area={area} />
              </>
            )
          if (!listings.length)
            return <EmptyState>You have no submitted opportunities yet.</EmptyState>
          return (
            <ul className="rows">
              {listings.map((item) => (
                <li className="row" key={item.id}>
                  <div>
                    <strong>{item.title}</strong>
                    <span className="hint">{item.status}</span>
                  </div>
                  <button
                    className="secondary small"
                    aria-label={'View responses for ' + item.title}
                    onClick={() => select(item.id)}
                  >
                    View responses
                  </button>
                </li>
              ))}
            </ul>
          )
        }}
      </OrganizationScope>
    </>
  )
}
