import { useCallback, useEffect, useId, useRef, useState, type FormEvent } from 'react'
import { useSearchParams } from 'react-router'
import {
  assignRole,
  getAccount,
  getOffices,
  searchAccounts,
  inviteMember,
  type OfficeOption,
  revokeRole,
  type RoleAssignment,
} from '../../api/admin'
import { Pager } from '../../components/Pager'
import { emailError } from '../../auth/validation'
import { isUuid } from '../../api/ids'
import { useApiData, type ApiData } from '../../api/useApiData'
import { ASSIGNABLE_ROLES, type AssignableRole, type Role } from '../../auth/roles'
import { describeFailure, useFormSubmit, ValidationFailure } from '../../auth/useFormSubmit'
import { AsyncContent } from '../../components/AsyncContent'
import { ErrorMessage } from '../../components/ErrorMessage'
import { FormField } from '../../components/FormField'
import { Notice } from '../../components/Notice'
import { EmptyState, PageHeading, Panel } from '../../components/PagePieces'
import { AccountRestrictions } from './AccountRestrictions'

const ROLE_LABEL: Record<Role, string> = {
  STUDENT: 'Student',
  INSTITUTIONAL: 'University office or department',
  COMPANY: 'External organization',
  MODERATOR: 'Administrator / moderator',
}

const isAssignable = (role: Role | undefined): role is AssignableRole =>
  (ASSIGNABLE_ROLES as readonly string[]).includes(role ?? '')

export function RoleManagement() {
  const [params, setParams] = useSearchParams()
  const id = params.get('userId') ?? ''
  const [query, setQuery] = useState('')
  const [page, setPage] = useState(0)
  const [invite, setInvite] = useState(false)
  const open = (value: string) => setParams(value ? { userId: value } : {})
  return (
    <>
      <PageHeading
        title="Accounts"
        description="Find members, check account status and manage access."
        action={
          id ? (
            <button type="button" className="secondary" onClick={() => open('')}>
              Back to accounts
            </button>
          ) : (
            <button type="button" aria-expanded={invite} onClick={() => setInvite(!invite)}>
              {invite ? 'Close invitation' : 'Invite a member'}
            </button>
          )
        }
      />
      {id ? (
        isUuid(id) ? (
          <UserRoles key={id} userId={id} />
        ) : (
          <ErrorMessage
            title="Invalid account link"
            message="Go back to accounts and search again."
          />
        )
      ) : (
        <>
          {invite && <Invitation />}
          <Directory
            query={query}
            page={page}
            onPage={setPage}
            onSearch={(value) => {
              setQuery(value)
              setPage(0)
            }}
            onSelect={open}
          />
        </>
      )}
    </>
  )
}

function Invitation() {
  const { busy, failure, formRef, run } = useFormSubmit()
  const [sent, setSent] = useState(false)
  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    if (busy) return
    setSent(false)
    const form = event.currentTarget
    const email = String(new FormData(form).get('inviteEmail') ?? '')
      .trim()
      .toLowerCase()
    void run(async () => {
      const error = emailError(email, { requireUprm: true })
      if (error) throw new ValidationFailure({ inviteEmail: error })
      await inviteMember(email)
      form.reset()
      setSent(true)
    })
  }
  return (
    <Panel title="Invite a UPRM member" headingId="invite-heading">
      <p className="hint">
        The recipient sets their password and verifies their email before gaining student access.
      </p>
      <form
        className="lookup"
        ref={formRef}
        aria-labelledby="invite-heading"
        onSubmit={submit}
        noValidate
      >
        <FormField
          label="Institutional email"
          name="inviteEmail"
          type="email"
          required
          autoComplete="off"
          error={failure?.fieldErrors.inviteEmail}
        />
        <button disabled={busy}>{busy ? 'Sending…' : 'Send invitation'}</button>
      </form>
      {sent && (
        <Notice>
          Invitation requested. Existing accounts and addresses invited in the last hour are
          skipped.
        </Notice>
      )}
      {failure && (
        <ErrorMessage
          title="Invitation failed"
          message={
            failure.status === 503
              ? 'Email delivery is unavailable. Try again later or contact an administrator.'
              : failure.message
          }
        />
      )}
    </Panel>
  )
}

type DirectoryProps = {
  query: string
  page: number
  onPage: (page: number) => void
  onSearch: (query: string) => void
  onSelect: (id: string) => void
}

function Directory({ query, page, onPage, onSearch, onSelect }: DirectoryProps) {
  const load = useCallback(() => searchAccounts(query, page), [query, page])
  const accounts = useApiData(load)
  const [input, setInput] = useState(query)
  return (
    <Panel title="Account directory" headingId="directory-heading">
      <form
        className="lookup"
        role="search"
        onSubmit={(event) => {
          event.preventDefault()
          const value = input.trim()
          if (isUuid(value)) onSelect(value.toLowerCase())
          else if (value === query && page === 0) accounts.reload()
          else onSearch(value)
        }}
      >
        <div className="field">
          <label htmlFor="account-search">Email or user ID</label>
          <input
            id="account-search"
            type="search"
            maxLength={254}
            autoComplete="off"
            value={input}
            onChange={(e) => setInput(e.target.value)}
            placeholder="Search by part of an email or a full ID"
          />
        </div>
        <button>Search</button>
        {query && (
          <button
            type="button"
            className="secondary"
            onClick={() => {
              setInput('')
              onSearch('')
            }}
          >
            Clear search
          </button>
        )}
      </form>
      <AsyncContent result={accounts} loadingLabel="Loading accounts…">
        {(data) => (
          <>
            {data.items?.length ? (
              <ul className="rows">
                {data.items.map((account) => (
                  <li className="row" key={account.id}>
                    <div className="account-label">
                      <strong>{account.email}</strong>
                      <span className="hint">
                        {account.emailVerified ? 'Verified' : 'Unverified'} · {account.status} ·{' '}
                        {account.roles?.map((role) => ROLE_LABEL[role]).join(', ') || 'No roles'}
                      </span>
                    </div>
                    <button
                      type="button"
                      className="secondary small"
                      aria-label={'Manage ' + account.email}
                      onClick={() => onSelect(account.id!)}
                    >
                      Manage
                    </button>
                  </li>
                ))}
              </ul>
            ) : (
              <EmptyState>No accounts found.</EmptyState>
            )}
            <Pager
              label="Account pages"
              page={page}
              totalPages={data.totalPages ?? 0}
              onChange={onPage}
            />
          </>
        )}
      </AsyncContent>
    </Panel>
  )
}

function UserRoles({ userId }: { userId: string }) {
  const load = useCallback(() => getAccount(userId), [userId])
  const account = useApiData(load)
  const offices = useApiData(getOffices)
  const [notice, setNotice] = useState<string>()
  function changed(message: string) {
    setNotice(message)
    account.reload()
  }
  const names = offices.status === 'success' ? offices.data : []
  return (
    <>
      {notice && <Notice>{notice}</Notice>}
      <AsyncContent result={account} loadingLabel="Loading account…">
        {(user) => (
          <>
            <Panel title="Current roles" headingId="current-roles-heading">
              <p className="account-label">
                <strong>{user.email}</strong> · {user.emailVerified ? 'Verified' : 'Unverified'} ·{' '}
                {user.status}
              </p>
              <p className="hint">
                Account <code>{userId}</code>
              </p>
              {user.roleAssignments?.length ? (
                <AssignmentTable
                  list={user.roleAssignments}
                  offices={names}
                  onStart={() => setNotice(undefined)}
                  onRevoked={() => changed('Role revoked.')}
                />
              ) : (
                <EmptyState>This account has no roles yet.</EmptyState>
              )}
            </Panel>
            {user.accountType === 'EXTERNAL_ORGANIZATION' ? (
              <p>Company permissions are managed through organization approval.</p>
            ) : user.emailVerified && user.status === 'ACTIVE' ? (
              <AssignForm
                userId={userId}
                offices={offices}
                onStart={() => setNotice(undefined)}
                onAssigned={() => changed('Role assigned.')}
              />
            ) : (
              <p>Only active, verified UPRM members can receive roles.</p>
            )}
            <AccountRestrictions
              id={userId}
              onChanged={() => changed('Account restrictions updated.')}
            />
          </>
        )}
      </AsyncContent>
    </>
  )
}

function AssignmentTable({
  list,
  offices,
  onStart,
  onRevoked,
}: {
  offices: OfficeOption[]
  list: RoleAssignment[]
  onStart: () => void
  onRevoked: () => void
}) {
  const [confirming, setConfirming] = useState<RoleAssignment>()
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string>()
  const confirmRef = useRef<HTMLButtonElement>(null)

  // Move focus into the confirmation so keyboard users land on the decision.
  useEffect(() => {
    if (confirming) confirmRef.current?.focus()
  }, [confirming])

  const revoke = async () => {
    if (!confirming?.id || busy) return
    onStart()
    setBusy(true)
    setError(undefined)
    try {
      await revokeRole(confirming.id)
      setConfirming(undefined)
      onRevoked()
    } catch (err) {
      setError(describeFailure(err).message)
    } finally {
      setBusy(false)
    }
  }

  return (
    <>
      {error && <ErrorMessage title="We couldn't revoke the role" message={error} />}
      <div className="table-wrap">
        <table aria-labelledby="current-roles-heading">
          <thead>
            <tr>
              <th scope="col">Role</th>
              <th scope="col">Organization</th>
              <th scope="col">Actions</th>
            </tr>
          </thead>
          <tbody>
            {list.map((a) => (
              <tr key={a.id}>
                <td>{a.role ? ROLE_LABEL[a.role] : '—'}</td>
                <td>
                  {a.organizationId
                    ? (offices.find((o) => o.id === a.organizationId)?.name ?? (
                        <code>{a.organizationId}</code>
                      ))
                    : 'Platform-wide'}
                </td>
                <td>
                  {isAssignable(a.role) ? (
                    <button
                      type="button"
                      className="secondary small"
                      onClick={() => {
                        setError(undefined)
                        setConfirming(a)
                      }}
                      aria-label={`Revoke ${ROLE_LABEL[a.role]}`}
                    >
                      Revoke
                    </button>
                  ) : (
                    <span className="hint">Managed by company approval</span>
                  )}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      {confirming?.role && (
        <div className="confirm" role="group" aria-labelledby="confirm-revoke-text">
          <p id="confirm-revoke-text">
            Revoke <strong>{ROLE_LABEL[confirming.role]}</strong> from this account? It takes effect
            on the account's next request.
          </p>
          <div className="inline-actions">
            <button
              ref={confirmRef}
              type="button"
              aria-disabled={busy}
              onClick={() => void revoke()}
            >
              {busy ? 'Revoking…' : 'Confirm revoke'}
            </button>
            <button type="button" className="secondary" onClick={() => setConfirming(undefined)}>
              Cancel
            </button>
          </div>
        </div>
      )}
    </>
  )
}

function AssignForm({
  userId,
  offices,
  onStart,
  onAssigned,
}: {
  offices: ApiData<OfficeOption[]>
  userId: string
  onStart: () => void
  onAssigned: () => void
}) {
  const id = useId()
  const [role, setRole] = useState<AssignableRole>('INSTITUTIONAL')
  const { busy, failure, formRef, run } = useFormSubmit()
  const errors = failure?.fieldErrors ?? {}

  const submit = (e: FormEvent<HTMLFormElement>) => {
    e.preventDefault()
    if (busy) return
    const form = e.currentTarget
    onStart()
    const organizationId = String(new FormData(form).get('organizationId') ?? '').trim()

    void run(async () => {
      if (role === 'INSTITUTIONAL') {
        const problem = isUuid(organizationId)
          ? undefined
          : 'Choose an approved office or department.'
        if (problem) throw new ValidationFailure({ organizationId: problem })
      }
      await assignRole({
        userId,
        role,
        organizationId: role === 'INSTITUTIONAL' ? organizationId.toLowerCase() : undefined,
      })
      form.reset()
      onAssigned()
    })
  }

  return (
    <Panel title="Assign a role" headingId="assign-role-heading">
      <form ref={formRef} onSubmit={submit} noValidate aria-labelledby="assign-role-heading">
        {failure && <ErrorMessage title="We couldn't assign the role" message={failure.message} />}
        <div className="field">
          <label htmlFor={`${id}-role`}>Role</label>
          <select
            id={`${id}-role`}
            name="role"
            value={role}
            onChange={(e) => setRole(e.target.value as AssignableRole)}
          >
            {ASSIGNABLE_ROLES.map((r) => (
              <option key={r} value={r}>
                {ROLE_LABEL[r]}
              </option>
            ))}
          </select>
        </div>
        {role === 'INSTITUTIONAL' && (
          <AsyncContent result={offices} loadingLabel="Loading offices…">
            {(options) =>
              options.length ? (
                <div className="field">
                  <label htmlFor={id + '-office'}>Office or department</label>
                  <select
                    id={id + '-office'}
                    required
                    name="organizationId"
                    aria-invalid={!!errors.organizationId}
                    aria-describedby={errors.organizationId ? id + '-problem' : undefined}
                  >
                    <option value="">Choose an office or department</option>
                    {options.map((o) => (
                      <option value={o.id} key={o.id}>
                        {o.name}
                      </option>
                    ))}
                  </select>
                  {errors.organizationId && (
                    <p id={id + '-problem'} className="field-error">
                      {errors.organizationId}
                    </p>
                  )}
                </div>
              ) : (
                <EmptyState>No approved offices or departments are available.</EmptyState>
              )
            }
          </AsyncContent>
        )}
        <p className="hint">
          Role changes take effect on the next request and are recorded in the audit log.
        </p>
        <button
          type="submit"
          disabled={
            role === 'INSTITUTIONAL' && (offices.status !== 'success' || !offices.data.length)
          }
          aria-disabled={busy}
        >
          {busy ? 'Assigning…' : 'Assign role'}
        </button>
      </form>
    </Panel>
  )
}
