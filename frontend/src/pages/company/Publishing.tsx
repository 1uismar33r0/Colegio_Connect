import { useCallback, useState, type FormEvent } from 'react'
import { useSearchParams } from 'react-router'
import { Applicants } from '../student/Applications'
import { api, unwrap } from '../../api/client'
import type { components } from '../../api/schema'
import { useApiData } from '../../api/useApiData'

type Draft = components['schemas']['Draft']
type Entry = components['schemas']['Entry']
import { companyCategories } from './companyCategories'

function DraftForm({
  entry,
  save,
  cancel,
}: {
  entry?: Entry
  save: (d: Draft) => Promise<void>
  cancel: () => void
}) {
  const initial = entry?.category
  const [category, setCategory] = useState<keyof typeof companyCategories>(
    initial && initial in companyCategories
      ? (initial as keyof typeof companyCategories)
      : 'INTERNSHIP',
  )
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const data = new FormData(event.currentTarget)
    setBusy(true)
    try {
      await save({
        category,
        title: String(data.get('title')),
        summary: String(data.get('summary')),
        categoryDetail: String(data.get('detail')),
        deadline: new Date(String(data.get('deadline')) + 'T23:59:59-04:00').toISOString(),
        version: entry?.version ?? 0,
      })
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Could not save the draft.')
    } finally {
      setBusy(false)
    }
  }
  return (
    <form className="auth-form" onSubmit={submit}>
      <h2>{entry ? 'Edit draft' : 'New opportunity'}</h2>
      <label>
        Title
        <input required name="title" maxLength={255} defaultValue={entry?.title} />
      </label>
      <label htmlFor="company-category">Category</label>
      <select
        id="company-category"
        value={category}
        onChange={(e) => setCategory(e.target.value as keyof typeof companyCategories)}
      >
        {Object.entries(companyCategories).map(([value, c]) => (
          <option key={value} value={value}>
            {c.label}
          </option>
        ))}
      </select>
      <label>
        Description
        <textarea required name="summary" maxLength={4000} defaultValue={entry?.summary} />
      </label>
      <label>
        {companyCategories[category].field}
        <textarea
          key={category}
          required
          name="detail"
          maxLength={2000}
          defaultValue={entry?.category === category ? (entry.categoryDetail ?? '') : ''}
        />
      </label>
      <label>
        Application deadline (Puerto Rico)
        <input
          required
          name="deadline"
          type="date"
          defaultValue={
            entry?.deadline
              ? new Date(Date.parse(entry.deadline) - 4 * 3600000).toISOString().slice(0, 10)
              : ''
          }
        />
      </label>
      {error && <p role="alert">{error}</p>}
      <button disabled={busy}>Save draft</button>
      <button disabled={busy} type="button" onClick={cancel}>
        Cancel
      </button>
    </form>
  )
}

export function Publishing({ refreshDashboard }: { refreshDashboard: () => void }) {
  const [params, setParams] = useSearchParams()
  const org = params.get('organizationId') ?? undefined
  const selected = params.get('draft')
  const load = useCallback(
    () => unwrap(api.GET('/api/company/listings', { params: { query: { organizationId: org } } })),
    [org],
  )
  const list = useApiData(load)
  const [message, setMessage] = useState('')
  const [busy, setBusy] = useState(false)
  const [renewDate, setRenewDate] = useState('')
  const [renewId, setRenewId] = useState('')
  function select(value?: string) {
    const next = new URLSearchParams(params)
    if (value) next.set('draft', value)
    else next.delete('draft')
    setParams(next)
  }
  async function act(id: string, action: 'SUBMIT' | 'REOPEN' | 'CLOSE' | 'RENEW') {
    setBusy(true)
    try {
      const state = await unwrap(
        api.POST('/api/company/listings/{id}/{action}', {
          params: {
            path: { id, action },
            query: {
              deadline:
                action === 'RENEW'
                  ? new Date(renewDate + 'T23:59:59-04:00').toISOString()
                  : undefined,
            },
          },
        }),
      )
      setMessage('Listing status: ' + state)
      setRenewId('')
      if (state === 'PUBLISHED' || state === 'CLOSED') refreshDashboard()
      else list.reload()
    } catch (e) {
      setMessage(e instanceof Error ? e.message : 'Could not update listing.')
    } finally {
      setBusy(false)
    }
  }
  const entries = list.status === 'success' ? list.data : []
  const editing = entries.find((e) => e.id === selected && e.status === 'DRAFT')
  return (
    <section aria-label="My opportunities">
      <button
        onClick={() => {
          setMessage('')
          select('new')
        }}
      >
        + Post an opportunity
      </button>
      {message && <p aria-live="polite">{message}</p>}
      {selected && selected !== 'new' && list.status === 'success' && !editing && (
        <p>
          This draft is no longer available to edit.{' '}
          <button onClick={() => select()}>Return to my opportunities</button>
        </p>
      )}
      {(selected === 'new' || editing) && (
        <DraftForm
          key={selected}
          entry={editing}
          cancel={() => select()}
          save={async (d) => {
            if (editing?.id)
              await unwrap(
                api.PUT('/api/company/listings/{id}', {
                  params: { path: { id: editing.id } },
                  body: d,
                }),
              )
            else
              await unwrap(
                api.POST('/api/company/listings', {
                  params: { query: { organizationId: org } },
                  body: d,
                }),
              )
            select()
            setMessage('Draft saved.')
            list.reload()
          }}
        />
      )}
      {params.get('applicants') && <Applicants listing={params.get('applicants')!} />}
      <h2>My opportunities</h2>
      {list.status === 'error' && (
        <p>
          Could not load your opportunities. <button onClick={list.reload}>Retry</button>
        </p>
      )}
      {list.status === 'success' && !entries.length && <p>No opportunities yet.</p>}
      <ul className="rows">
        {entries.map((e) => (
          <li key={e.id} className="row">
            <div>
              <strong>{e.title}</strong> <span>{e.status}</span>
            </div>
            {e.category === 'INTERNSHIP' && e.status !== 'DRAFT' && (
              <button
                onClick={() => {
                  const next = new URLSearchParams(params)
                  next.set('applicants', e.id!)
                  next.delete('applicant')
                  setParams(next)
                }}
              >
                Applicants
              </button>
            )}
            {e.status === 'DRAFT' && (
              <>
                <button onClick={() => select(e.id)}>Edit draft</button>
                <button disabled={busy || !!selected} onClick={() => act(e.id!, 'SUBMIT')}>
                  Submit listing
                </button>
              </>
            )}
            {e.status === 'REJECTED' && (
              <button disabled={busy} onClick={() => act(e.id!, 'REOPEN')}>
                Reopen draft
              </button>
            )}
            {e.status === 'PUBLISHED' && (
              <button disabled={busy} onClick={() => act(e.id!, 'CLOSE')}>
                Close listing
              </button>
            )}
            {e.status === 'CLOSED' &&
              (renewId === e.id ? (
                <form
                  onSubmit={(ev) => {
                    ev.preventDefault()
                    void act(e.id!, 'RENEW')
                  }}
                >
                  <label>
                    New deadline
                    <input
                      required
                      type="date"
                      value={renewDate}
                      onChange={(ev) => setRenewDate(ev.target.value)}
                    />
                  </label>
                  <button disabled={busy}>Confirm renewal</button>
                </form>
              ) : (
                <button
                  onClick={() => {
                    setRenewId(e.id!)
                    setRenewDate('')
                  }}
                >
                  Renew listing
                </button>
              ))}
          </li>
        ))}
      </ul>
    </section>
  )
}
