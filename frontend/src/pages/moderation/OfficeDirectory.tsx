import { useCallback, useId, useState, type FormEvent } from 'react'
import { Link } from 'react-router'
import {
  createOfficeOrganization,
  getOfficeOrganizations,
  type OfficeOrganization as Office,
} from '../../api/admin'
import { useApiData } from '../../api/useApiData'
import { useFormSubmit, ValidationFailure } from '../../auth/useFormSubmit'
import { AsyncContent } from '../../components/AsyncContent'
import { ErrorMessage } from '../../components/ErrorMessage'
import { FormField } from '../../components/FormField'
import { Notice } from '../../components/Notice'
import { EmptyState, Panel } from '../../components/PagePieces'

type OfficeType = Office['type']

const TYPE_LABEL: Record<OfficeType, string> = {
  UPRM_OFFICE: 'Office',
  UPRM_DEPARTMENT: 'Department',
}

/**
 * Moderators create the UPRM office and department records that the institutional role
 * belongs to. Creating a record grants nobody access; members are assigned in Accounts.
 */
export function OfficeDirectory() {
  const offices = useApiData(useCallback(() => getOfficeOrganizations(), []))
  const [created, setCreated] = useState<Office>()

  return (
    <>
      {created && (
        <Notice>
          Created {TYPE_LABEL[created.type].toLowerCase()} <strong>{created.name}</strong>. Assign
          its members in <Link to="/moderation/accounts">Accounts</Link> with organization ID{' '}
          <code>{created.id}</code>.
        </Notice>
      )}
      <Panel title="UPRM offices and departments" headingId="offices-heading">
        <p className="hint">
          Use an office’s organization ID when assigning the University office or department role.
        </p>
        <AsyncContent result={offices} loadingLabel="Loading offices…">
          {(list) =>
            list.length === 0 ? (
              <EmptyState>No offices or departments have been created yet.</EmptyState>
            ) : (
              <div className="table-wrap">
                <table aria-labelledby="offices-heading">
                  <thead>
                    <tr>
                      <th scope="col">Name</th>
                      <th scope="col">Type</th>
                      <th scope="col">Members</th>
                      <th scope="col">Organization ID</th>
                    </tr>
                  </thead>
                  <tbody>
                    {list.map((office) => (
                      <tr key={office.id}>
                        <td>{office.name}</td>
                        <td>{TYPE_LABEL[office.type]}</td>
                        <td>{office.members}</td>
                        <td>
                          <code>{office.id}</code>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )
          }
        </AsyncContent>
      </Panel>
      <CreateOfficeForm
        onCreated={(office) => {
          setCreated(office)
          offices.reload()
        }}
      />
    </>
  )
}

function CreateOfficeForm({ onCreated }: { onCreated: (office: Office) => void }) {
  const id = useId()
  const { busy, failure, formRef, run } = useFormSubmit()
  const errors = failure?.fieldErrors ?? {}

  const submit = (e: FormEvent<HTMLFormElement>) => {
    e.preventDefault()
    if (busy) return
    const form = e.currentTarget
    const data = new FormData(form)
    const name = String(data.get('name') ?? '')
      .trim()
      .replace(/\s+/g, ' ')
    const type = String(data.get('type')) as OfficeType

    void run(async () => {
      if (name.length < 2 || name.length > 255) {
        throw new ValidationFailure({ name: 'Enter a name between 2 and 255 characters.' })
      }
      const office = await createOfficeOrganization({ name, type })
      form.reset()
      onCreated(office)
    })
  }

  return (
    <Panel title="Create an office or department" headingId="create-office-heading">
      <form ref={formRef} onSubmit={submit} noValidate aria-labelledby="create-office-heading">
        {failure && <ErrorMessage title="We couldn't create it" message={failure.message} />}
        <FormField
          label="Name"
          name="name"
          required
          maxLength={255}
          autoComplete="off"
          hint="The official UPRM name, for example “Department of Biology”."
          error={errors.name}
        />
        <div className="field">
          <label htmlFor={`${id}-type`}>Type</label>
          <select id={`${id}-type`} name="type" defaultValue="UPRM_OFFICE">
            {(Object.keys(TYPE_LABEL) as OfficeType[]).map((type) => (
              <option key={type} value={type}>
                {TYPE_LABEL[type]}
              </option>
            ))}
          </select>
        </div>
        <button type="submit" aria-disabled={busy}>
          {busy ? 'Creating…' : 'Create'}
        </button>
      </form>
    </Panel>
  )
}
