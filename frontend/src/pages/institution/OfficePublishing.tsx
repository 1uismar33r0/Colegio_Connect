import { useState, type FormEvent } from 'react'
import { useSearchParams } from 'react-router'
import { api, unwrap } from '../../api/client'
import type { components } from '../../api/schema'
import { OrganizationScope } from '../../components/OrganizationScope'
import { PageHeading } from '../../components/PagePieces'
import { Applicants } from '../student/Applications'

type Draft = components['schemas']['OfficeDraft']
type Entry = components['schemas']['OfficeEntry']
type Category = Draft['category']
type Action = 'SUBMIT' | 'REOPEN' | 'CLOSE' | 'RENEW'

/** Offices can use all six categories. Each one asks for its own detail field. */
const CATEGORIES: Record<Category, { label: string; field: string }> = {
  JOB: { label: 'Job', field: 'Job responsibilities' },
  INTERNSHIP: { label: 'Internship', field: 'Learning objectives' },
  COOP: { label: 'Co-op', field: 'Work term' },
  RESEARCH_POSITION: { label: 'Research position', field: 'Research tasks and requirements' },
  RESEARCH_PARTICIPATION: {
    label: 'Research participation',
    field: 'Who can take part and what it involves',
  },
  CAPSTONE: { label: 'Capstone project', field: 'Project scope' },
}

// The deadline is a Puerto Rico date. We send the end of that day, like the company form.
function toDeadline(date: string) {
  return new Date(date + 'T23:59:59-04:00').toISOString()
}
function toDateInput(iso?: string) {
  return iso ? new Date(Date.parse(iso) - 4 * 3600000).toISOString().slice(0, 10) : ''
}

// Defined once (not inline) so OrganizationScope doesn't reload the list on every render.
function loadOfficeListings(organizationId?: string) {
  return unwrap(api.GET('/api/institution/listings', { params: { query: { organizationId } } }))
}

function errorText(e: unknown, fallback: string) {
  return e instanceof Error ? e.message : fallback
}

function DraftForm({
  entry,
  onSave,
  onCancel,
}: {
  entry?: Entry
  onSave: (draft: Draft) => Promise<void>
  onCancel: () => void
}) {
  const [category, setCategory] = useState<Category>(entry?.category ?? 'RESEARCH_POSITION')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const data = new FormData(event.currentTarget)
    setBusy(true)
    setError('')
    try {
      await onSave({
        category,
        title: String(data.get('title')),
        summary: String(data.get('summary')),
        categoryDetail: String(data.get('detail')),
        deadline: toDeadline(String(data.get('deadline'))),
        externalFormUrl:
          category === 'RESEARCH_PARTICIPATION' ? String(data.get('formUrl') ?? '') : undefined,
        version: entry?.version ?? 0,
      })
    } catch (e) {
      setError(errorText(e, 'Could not save the draft.'))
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
      <label htmlFor="office-category">Category</label>
      <select
        id="office-category"
        value={category}
        onChange={(e) => setCategory(e.target.value as Category)}
      >
        {Object.entries(CATEGORIES).map(([value, c]) => (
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
        {CATEGORIES[category].field}
        <textarea
          key={category}
          required
          name="detail"
          maxLength={2000}
          defaultValue={entry?.category === category ? (entry.categoryDetail ?? '') : ''}
        />
      </label>
      {category === 'RESEARCH_PARTICIPATION' && (
        <label>
          External form link (optional, https://)
          <input
            name="formUrl"
            type="url"
            pattern="[Hh][Tt][Tt][Pp][Ss]://.*"
            maxLength={500}
            placeholder="https://forms.gle/..."
            defaultValue={entry?.externalFormUrl ?? ''}
          />
        </label>
      )}
      <label>
        Application deadline (Puerto Rico)
        <input required name="deadline" type="date" defaultValue={toDateInput(entry?.deadline)} />
      </label>
      {error && <p role="alert">{error}</p>}
      <button disabled={busy}>Save draft</button>
      <button disabled={busy} type="button" onClick={onCancel}>
        Cancel
      </button>
    </form>
  )
}

function OfficeListings({
  entries,
  refresh,
  setMessage,
}: {
  entries: Entry[]
  refresh: () => void
  setMessage: (text: string) => void
}) {
  const [params, setParams] = useSearchParams()
  const organizationId = params.get('organizationId') ?? undefined
  // undefined = no form, 'new' = new draft, otherwise the ID of the draft being edited.
  const [editing, setEditing] = useState<string>()
  const [busy, setBusy] = useState(false)
  const [renewId, setRenewId] = useState('')
  const [renewDate, setRenewDate] = useState('')

  const draft = entries.find((e) => e.id === editing && e.status === 'DRAFT')

  async function save(d: Draft) {
    if (draft?.id) {
      await unwrap(
        api.PUT('/api/institution/listings/{id}', { params: { path: { id: draft.id } }, body: d }),
      )
    } else {
      await unwrap(
        api.POST('/api/institution/listings', { params: { query: { organizationId } }, body: d }),
      )
    }
    setEditing(undefined)
    setMessage('Draft saved.')
    refresh()
  }

  async function act(id: string, action: Action) {
    setBusy(true)
    try {
      const status = await unwrap(
        api.POST('/api/institution/listings/{id}/{action}', {
          params: {
            path: { id, action },
            query: { deadline: action === 'RENEW' ? toDeadline(renewDate) : undefined },
          },
        }),
      )
      setMessage('Listing status: ' + status)
      setRenewId('')
      refresh()
    } catch (e) {
      setMessage(errorText(e, 'Could not update the listing.'))
    } finally {
      setBusy(false)
    }
  }

  return (
    <section aria-label="My opportunities">
      <button
        onClick={() => {
          setMessage('')
          setEditing('new')
        }}
      >
        + Post an opportunity
      </button>
      {(editing === 'new' || draft) && (
        <DraftForm
          key={editing}
          entry={draft}
          onSave={save}
          onCancel={() => setEditing(undefined)}
        />
      )}

      {params.get('applicants') && (
        <Applicants listing={params.get('applicants')!} area="institution" />
      )}

      <h2>My opportunities</h2>
      {entries.length === 0 && <p>No opportunities yet.</p>}
      <ul className="rows">
        {entries.map((e) => (
          <li key={e.id} className="row">
            <div>
              <strong>{e.title}</strong> <span>{e.category && CATEGORIES[e.category].label}</span>{' '}
              <span>{e.status}</span>
            </div>
            {e.status === 'DRAFT' && (
              <>
                <button onClick={() => setEditing(e.id)}>Edit draft</button>
                <button disabled={busy || !!editing} onClick={() => act(e.id!, 'SUBMIT')}>
                  Submit listing
                </button>
              </>
            )}
            {e.status === 'REJECTED' && (
              <button disabled={busy} onClick={() => act(e.id!, 'REOPEN')}>
                Reopen draft
              </button>
            )}
            {e.status !== 'DRAFT' && (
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

/** Office and department publishing (#20): drafts, submit, close, renew. */
export function OfficePublishing() {
  // Kept here, outside OrganizationScope: the list below unmounts while it reloads after a save.
  const [message, setMessage] = useState('')
  return (
    <>
      <PageHeading
        title="My opportunities"
        description="Create drafts and publish opportunities for your office or department."
      />
      {message && <p aria-live="polite">{message}</p>}
      <OrganizationScope
        kind="office or department"
        load={loadOfficeListings}
        loadingLabel="Loading your opportunities…"
      >
        {(entries, refresh) => (
          <OfficeListings entries={entries} refresh={refresh} setMessage={setMessage} />
        )}
      </OrganizationScope>
    </>
  )
}
