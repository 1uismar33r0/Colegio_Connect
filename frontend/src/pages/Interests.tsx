import { useCallback, useState, type FormEvent } from 'react'
import { Link, useSearchParams } from 'react-router'
import { api, unwrap } from '../api/client'
import type { components } from '../api/schema'
import { ApiError } from '../api/problem'
import { useApiData } from '../api/useApiData'
import { useAuth } from '../auth/useAuth'
import { AsyncContent } from '../components/AsyncContent'
import { RequestStatus } from './SponsorshipReview'
import { EmptyState, PageHeading, Panel } from '../components/PagePieces'
import { Pager } from '../components/Pager'
import { dateWithYear } from './format'

type Sponsor = components['schemas']['Sponsor']
const sponsors = () => unwrap(api.GET('/api/company/interests/organizations'))

function CompanyPicker({
  options,
  selected,
  onSelect,
}: {
  options: Sponsor[]
  selected: string
  onSelect: (id: string) => void
}) {
  if (options.length === 1)
    return (
      <p>
        Company <strong>{options[0].name}</strong>
      </p>
    )
  return (
    <label>
      Company
      <select required value={selected} onChange={(e) => onSelect(e.target.value)}>
        <option value="">Choose a company</option>
        {options.map((org) => (
          <option key={org.id} value={org.id}>
            {org.name}
          </option>
        ))}
      </select>
    </label>
  )
}

export function ExpressInterest({ projectId }: { projectId: string }) {
  const { roles } = useAuth()
  return roles.includes('COMPANY') ? <EligibleOffer projectId={projectId} /> : null
}

function EligibleOffer({ projectId }: { projectId: string }) {
  const result = useApiData(sponsors)
  if (result.status === 'error' && result.error instanceof ApiError && result.error.status === 403)
    return <p className="hint">Only approved companies can send interest.</p>
  return (
    <AsyncContent result={result} loadingLabel="Checking company access">
      {(options) => <OfferForm options={options} projectId={projectId} />}
    </AsyncContent>
  )
}

function OfferForm({ options, projectId }: { options: Sponsor[]; projectId: string }) {
  const [open, setOpen] = useState(false)
  const [company, setCompany] = useState(options.length === 1 ? options[0].id : '')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [sent, setSent] = useState(false)
  async function send(e: FormEvent<HTMLFormElement>) {
    e.preventDefault()
    const support = String(new FormData(e.currentTarget).get('support')).trim()
    if (!support) {
      setError('Describe your proposed support.')
      return
    }
    setBusy(true)
    setError('')
    try {
      await unwrap(
        api.POST('/api/company/interests', {
          body: { organizationId: company, projectId, support },
        }),
      )
      setSent(true)
    } catch (e) {
      const code = e instanceof ApiError ? e.status : 0
      const messages: Record<number, string> = {
        400: 'Describe your support without contact details, links or handles.',
        403: 'Approved company membership is required.',
        404: 'This project is no longer available.',
        409: 'Your company already sent interest for this project.',
        429: 'Your company reached its request limit. Please try again later.',
      }
      setError(
        messages[code] ?? 'Could not confirm delivery. Check Sent interest before trying again.',
      )
    } finally {
      setBusy(false)
    }
  }
  if (sent)
    return (
      <p role="status">
        Interest sent.{' '}
        <Link to={'/company/interests?organizationId=' + company}>View sent interest</Link>
      </p>
    )
  if (!open) return <button onClick={() => setOpen(true)}>Express Interest</button>
  return (
    <form onSubmit={send} className="interest-form">
      <fieldset disabled={busy}>
        <legend>Express Interest</legend>
        <CompanyPicker
          options={options}
          selected={company}
          onSelect={(id) => {
            setCompany(id)
            setError('')
          }}
        />
        <label>
          Proposed support
          <textarea
            key={company}
            name="support"
            required
            maxLength={1500}
            rows={4}
            disabled={!company}
            placeholder="Describe the equipment, mentoring or other support you can provide."
          />
        </label>
        <p className="hint">
          The team will see your company name and offer. Leave out contact details. Sending interest
          does not release student information.
        </p>
        {error && (
          <p role="alert">
            {error} <Link to={'/company/interests?organizationId=' + company}>Sent interest</Link>
          </p>
        )}
        <div className="inline-actions">
          <button disabled={!company}>{busy ? 'Sending...' : 'Send interest'}</button>
          <button
            className="secondary"
            type="button"
            onClick={() => {
              setOpen(false)
              setError('')
            }}
          >
            Cancel
          </button>
        </div>
      </fieldset>
    </form>
  )
}

export function IncomingInterests() {
  return (
    <>
      <PageHeading
        title="Sponsorship requests"
        description="Offers for your capstone teams. Your contact information stays private."
      />
      <RequestList />
    </>
  )
}

export function SentInterests() {
  const { roles } = useAuth()
  return (
    <>
      <PageHeading
        title="Sent interest"
        description="Track the support your company has offered to student teams."
        action={
          <Link
            className="button-link secondary"
            to="/listings?sourceLabel=VERIFIED_STUDENT_PROJECT"
          >
            Find student projects
          </Link>
        }
      />
      {roles.includes('COMPANY') ? (
        <CompanyHistory />
      ) : (
        <EmptyState>Approved company access is required.</EmptyState>
      )}
    </>
  )
}

function CompanyHistory() {
  const result = useApiData(sponsors)
  const [params, setParams] = useSearchParams()
  if (result.status === 'error' && result.error instanceof ApiError && result.error.status === 403)
    return <EmptyState>Approved company access is required.</EmptyState>
  return (
    <AsyncContent result={result} loadingLabel="Loading companies">
      {(options) => {
        const selected =
          options.find((org) => org.id === params.get('organizationId'))?.id ??
          (options.length === 1 ? options[0].id : '')
        return (
          <>
            <CompanyPicker
              options={options}
              selected={selected}
              onSelect={(organizationId) => setParams({ organizationId })}
            />
            {selected && <RequestList key={selected} organizationId={selected} />}
          </>
        )
      }}
    </AsyncContent>
  )
}

function RequestList({ organizationId }: { organizationId?: string }) {
  const [page, setPage] = useState(0)
  const load = useCallback(
    () =>
      organizationId
        ? unwrap(api.GET('/api/company/interests', { params: { query: { organizationId, page } } }))
        : unwrap(api.GET('/api/student/interests', { params: { query: { page } } })),
    [organizationId, page],
  )
  const result = useApiData(load)
  return (
    <AsyncContent result={result} loadingLabel="Loading sponsorship requests">
      {(rows) => (
        <>
          <button type="button" className="secondary" onClick={result.reload}>
            Refresh requests
          </button>
          {!rows.length && (
            <EmptyState>{page ? 'No requests on this page.' : 'No requests yet.'}</EmptyState>
          )}
          {rows.map((row) => (
            <Panel
              key={row.id}
              title={row.project ?? 'Project unavailable'}
              headingId={'interest-' + row.id}
            >
              <div className="interest-summary">
                <p>
                  <strong>{row.company}</strong> &middot;{' '}
                  <time dateTime={row.submittedAt}>{dateWithYear(row.submittedAt)}</time>
                </p>
                <RequestStatus status={row.status} available={Boolean(row.project)} />
                <h3>Proposed support</h3>
                <p>{row.support}</p>
              </div>
            </Panel>
          ))}
          <Pager
            label="Sponsorship request pages"
            page={page}
            hasNext={rows.length === 20}
            onChange={setPage}
          />
        </>
      )}
    </AsyncContent>
  )
}
