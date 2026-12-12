import { useCallback, useState, type FormEvent } from 'react'
import { Link, useSearchParams } from 'react-router'
import { api, unwrap } from '../../api/client'
import type { components } from '../../api/schema'
import { useApiData } from '../../api/useApiData'
import { useAuth } from '../../auth/useAuth'
import { AsyncContent } from '../../components/AsyncContent'

type Fields = components['schemas']['Fields']
type Receipt = components['schemas']['Receipt']
const profile = () => unwrap(api.GET('/api/student/application-profile'))
const mine = () => unwrap(api.GET('/api/student/applications'))
const labels = { studyArea: 'Study area', studyLevel: 'Study level' } as const
const keys = ['studyArea', 'studyLevel'] as const

function Shared({ fields }: { fields: Pick<Receipt, 'studyArea' | 'studyLevel'> }) {
  const selected = keys.filter((k) => fields[k])
  return selected.length ? (
    <dl>
      {selected.map((k) => (
        <div key={k}>
          <dt>{labels[k]}</dt>
          <dd>{fields[k]}</dd>
        </div>
      ))}
    </dl>
  ) : (
    <p>No profile fields shared.</p>
  )
}

function useAction() {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  async function run(job: () => Promise<void>) {
    setBusy(true)
    setError('')
    try {
      await job()
    } catch (e) {
      setError(e instanceof Error ? e.message : 'The action could not be completed.')
    } finally {
      setBusy(false)
    }
  }
  return { busy, error, run }
}

export function ApplicationProfile() {
  const data = useApiData(profile)
  const action = useAction()
  const [saved, setSaved] = useState(false)
  async function save(e: FormEvent<HTMLFormElement>) {
    e.preventDefault()
    const fields = new FormData(e.currentTarget)
    await action.run(async () => {
      await unwrap(
        api.PUT('/api/student/application-profile', {
          body: {
            studyArea: (fields.get('area') || undefined) as Fields['studyArea'],
            studyLevel: (fields.get('level') || undefined) as Fields['studyLevel'],
          },
        }),
      )
      setSaved(true)
      data.reload()
    })
  }
  return (
    <>
      <h1>Application profile</h1>
      <p>Choose which of these fields to share each time you apply.</p>
      <AsyncContent result={data} loadingLabel="Loading profile">
        {(p) => (
          <form onSubmit={save}>
            <label htmlFor="study-area">Study area</label>
            <select id="study-area" name="area" defaultValue={p.studyArea ?? ''}>
              <option value="">Unspecified</option>
              {['ENGINEERING', 'SCIENCE', 'BUSINESS', 'HUMANITIES', 'AGRICULTURE', 'OTHER'].map(
                (s) => (
                  <option key={s}>{s}</option>
                ),
              )}
            </select>
            <label htmlFor="study-level">Study level</label>
            <select id="study-level" name="level" defaultValue={p.studyLevel ?? ''}>
              <option value="">Unspecified</option>
              <option>UNDERGRADUATE</option>
              <option>GRADUATE</option>
            </select>
            <button disabled={action.busy}>Save profile</button>
          </form>
        )}
      </AsyncContent>
      {action.error && <p role="alert">{action.error}</p>}
      {saved && <p role="status">Profile saved.</p>}
    </>
  )
}

export function Apply({ listing, organization }: { listing: string; organization: string }) {
  const { roles } = useAuth()
  return roles.includes('STUDENT') ? (
    <StudentApply listing={listing} organization={organization} />
  ) : null
}
function StudentApply({ listing, organization }: { listing: string; organization: string }) {
  const data = useApiData(mine)
  const [open, setOpen] = useState(false)
  return (
    <AsyncContent result={data} loadingLabel="Checking application">
      {(rows) => {
        const receipt = rows.find((r) => r.listingId === listing)
        if (receipt)
          return (
            <p>
              Application {receipt.status}. <Link to="/student/responses">View receipt</Link>
            </p>
          )
        return open ? (
          <ApplyForm listing={listing} organization={organization} done={data.reload} />
        ) : (
          <button onClick={() => setOpen(true)}>Apply</button>
        )
      }}
    </AsyncContent>
  )
}
function ApplyForm({
  listing,
  organization,
  done,
}: {
  listing: string
  organization: string
  done: () => void
}) {
  const data = useApiData(profile)
  const [fields, setFields] = useState<Fields>({})
  const action = useAction()
  return (
    <AsyncContent result={data} loadingLabel="Loading shareable fields">
      {(p) => (
        <section aria-label="Application preview">
          <h4>Choose profile fields</h4>
          <Link to="/student/profile">Edit application profile</Link>
          {keys
            .filter((k) => p[k])
            .map((k) => (
              <label key={k}>
                <input
                  type="checkbox"
                  checked={!!fields[k]}
                  onChange={(e) =>
                    setFields({ ...fields, [k]: e.target.checked ? p[k] : undefined })
                  }
                />
                {labels[k]}
              </label>
            ))}
          <h4>What {organization} will receive</h4>
          <p>
            An application receipt for this opportunity with the following profile snapshot. Contact
            email stays private.
          </p>
          <Shared fields={fields} />
          <button
            disabled={action.busy}
            onClick={() =>
              action.run(async () => {
                await unwrap(
                  api.POST('/api/listings/{listing}/applications', {
                    params: { path: { listing } },
                    body: fields,
                  }),
                )
                done()
              })
            }
          >
            Submit application
          </button>
          {action.error && <p role="alert">{action.error}</p>}
        </section>
      )}
    </AsyncContent>
  )
}

function Contact({ receipt }: { receipt: Receipt }) {
  return receipt.studentEmail && receipt.companyEmail ? (
    <dl aria-label="Agreed contact details">
      <dt>Student email</dt>
      <dd>{receipt.studentEmail}</dd>
      <dt>Publisher email</dt>
      <dd>{receipt.companyEmail}</dd>
    </dl>
  ) : null
}
export function StudentApplications() {
  const data = useApiData(mine)
  const { user } = useAuth()
  const action = useAction()
  return (
    <>
      <h1>My applications</h1>
      <AsyncContent result={data} loadingLabel="Loading applications">
        {(rows) => (
          <>
            {!rows.length && <p>No applications yet.</p>}
            {rows.map((r) => (
              <article key={r.id} aria-label={r.title}>
                <h2>{r.title}</h2>
                <p>
                  {r.organization} · Application {r.status}
                </p>
                <p>Receipt {r.id}</p>
                <Shared fields={r} />
                {r.status === 'ACTIVE' && (
                  <>
                    <p>Contact: {r.introduction}</p>
                    <Contact receipt={r} />
                    {r.introduction === 'REQUESTED' && (
                      <>
                        <p>
                          Accept to share your verified email ({user?.email}) with the person who
                          posted {r.title} at {r.organization}. You will receive their verified
                          email. Declining shares neither address.
                        </p>
                        {(['ACCEPT', 'DECLINE'] as const).map((decision) => (
                          <button
                            key={decision}
                            disabled={action.busy}
                            onClick={() =>
                              action.run(async () => {
                                await unwrap(
                                  api.POST('/api/student/applications/{id}/decision', {
                                    params: { path: { id: r.id! } },
                                    body: {
                                      decision,
                                      email: decision === 'ACCEPT' ? user?.email : undefined,
                                    },
                                  }),
                                )
                                data.reload()
                              })
                            }
                          >
                            {decision === 'ACCEPT' ? 'Accept contact' : 'Decline contact'}
                          </button>
                        ))}
                      </>
                    )}
                    <button
                      disabled={action.busy}
                      onClick={() =>
                        action.run(async () => {
                          await unwrap(
                            api.POST('/api/student/applications/{id}/withdraw', {
                              params: { path: { id: r.id! } },
                            }),
                          )
                          data.reload()
                        })
                      }
                    >
                      Withdraw application
                    </button>
                  </>
                )}
              </article>
            ))}
          </>
        )}
      </AsyncContent>
      {action.error && <p role="alert">{action.error}</p>}
    </>
  )
}

/** Which publisher area the applicant screens call: company or office/department (#33). */
type PublisherArea = 'company' | 'institution'

function listApplicants(area: PublisherArea, listing: string) {
  const options = { params: { path: { listing } } }
  return area === 'institution'
    ? unwrap(api.GET('/api/institution/listings/{listing}/applicants', options))
    : unwrap(api.GET('/api/company/listings/{listing}/applicants', options))
}

function getApplicant(area: PublisherArea, listing: string, id: string) {
  const options = { params: { path: { listing, id } } }
  return area === 'institution'
    ? unwrap(api.GET('/api/institution/listings/{listing}/applicants/{id}', options))
    : unwrap(api.GET('/api/company/listings/{listing}/applicants/{id}', options))
}

function requestContact(area: PublisherArea, listing: string, id: string, email: string) {
  const options = { params: { path: { listing, id } }, body: { email } }
  return area === 'institution'
    ? unwrap(
        api.POST('/api/institution/listings/{listing}/applicants/{id}/request-contact', options),
      )
    : unwrap(api.POST('/api/company/listings/{listing}/applicants/{id}/request-contact', options))
}

export function Applicants({
  listing,
  area = 'company',
}: {
  listing: string
  area?: PublisherArea
}) {
  const [params, setParams] = useSearchParams()
  const selected = params.get('applicant')
  const load = useCallback(() => listApplicants(area, listing), [area, listing])
  const data = useApiData(load)
  function select(id?: string) {
    const next = new URLSearchParams(params)
    if (id) next.set('applicant', id)
    else {
      next.delete('applicants')
      next.delete('applicant')
    }
    setParams(next)
  }
  return (
    <section aria-label="Applicants">
      <h2>Applicants</h2>
      <button onClick={() => select()}>Close applicants</button>
      <AsyncContent result={data} loadingLabel="Loading applicants">
        {(rows) => (
          <>
            {!rows.length && <p>No active applications.</p>}
            {rows.map((r) => (
              <button key={r.id} onClick={() => select(r.id)}>
                Review application {r.id}
              </button>
            ))}
            {selected && <Applicant key={selected} id={selected} listing={listing} area={area} />}
          </>
        )}
      </AsyncContent>
    </section>
  )
}
function Applicant({ id, listing, area }: { id: string; listing: string; area: PublisherArea }) {
  const { user } = useAuth()
  const load = useCallback(() => getApplicant(area, listing, id), [area, listing, id])
  const data = useApiData(load)
  const action = useAction()
  return (
    <AsyncContent result={data} loadingLabel="Loading application">
      {(r) => (
        <section aria-label="Selected application">
          <h3>{r.title}</h3>
          <p>Receipt {r.id}</p>
          <Shared fields={r} />
          <p>Contact: {r.introduction}</p>
          <Contact receipt={r} />
          {r.introduction === 'NONE' && (
            <>
              <p>
                If this applicant accepts, they receive your verified email ({user?.email}) and you
                receive their verified email for this application. Declining shares neither address.
              </p>
              <button
                disabled={action.busy}
                onClick={() =>
                  action.run(async () => {
                    await requestContact(area, listing, id, user!.email!)
                    data.reload()
                  })
                }
              >
                Request contact
              </button>
            </>
          )}
          {action.error && <p role="alert">{action.error}</p>}
        </section>
      )}
    </AsyncContent>
  )
}
