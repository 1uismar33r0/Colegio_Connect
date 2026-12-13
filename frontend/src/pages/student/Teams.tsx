import { useState, type FormEvent } from 'react'
import { api, unwrap } from '../../api/client'
import type { components } from '../../api/schema'
import { useApiData } from '../../api/useApiData'
import { AsyncContent } from '../../components/AsyncContent'
import { EmptyState, PageHeading, Panel, StatusPill } from '../../components/PagePieces'
import { dateWithYear } from '../format'

type Team = components['schemas']['StudentTeam']
type Project = components['schemas']['TeamProject']
type Run = (request: Promise<unknown>, success: string) => void
const load = () => unwrap(api.GET('/api/student/teams'))

function fields(event: FormEvent<HTMLFormElement>) {
  event.preventDefault()
  const data = new FormData(event.currentTarget)
  return (name: string) => String(data.get(name)).trim()
}

export function Teams() {
  const result = useApiData(load)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [message, setMessage] = useState('')
  async function run(request: Promise<unknown>, success: string) {
    setBusy(true)
    setError('')
    setMessage('')
    try {
      await request
      setMessage(success)
      result.reload()
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Could not save. Please try again.')
    } finally {
      setBusy(false)
    }
  }
  return (
    <>
      <PageHeading
        title="Capstone teams"
        description="Build a team and publish a project for sponsors. Keep contact details out of team names and projects."
        action={
          <button
            className="secondary"
            disabled={busy}
            onClick={() => {
              setError('')
              setMessage('')
              result.reload()
            }}
          >
            Refresh teams
          </button>
        }
      />
      {message && <p role="status">{message}</p>}
      {error && (
        <p role="alert" className="error-box">
          {error}
        </p>
      )}
      <AsyncContent result={result} loadingLabel="Loading teams">
        {(teams) => (
          <fieldset className="team-workspace" disabled={busy} aria-label="Your capstone workspace">
            <Panel title="Start a team" headingId="start-team">
              <form
                className="team-line"
                onSubmit={(e) => {
                  const name = fields(e)('name')
                  void run(
                    unwrap(api.POST('/api/student/teams', { body: { name } })),
                    'Team created. You can invite students or start a project.',
                  )
                }}
              >
                <label>
                  Public team name
                  <input name="name" required maxLength={100} />
                </label>
                <button>Create team</button>
              </form>
              {teams.length === 0 && (
                <EmptyState>
                  No teams or invitations yet. To join an existing team, ask the owner to invite
                  your verified university address.
                </EmptyState>
              )}
            </Panel>
            {teams.map((team) => (
              <TeamPanel key={team.id} team={team} run={run} />
            ))}
          </fieldset>
        )}
      </AsyncContent>
    </>
  )
}

function TeamPanel({ team, run }: { team: Team; run: Run }) {
  const params = { path: { team: team.id } }
  const owner = team.access === 'OWNER'
  const invited = team.access === 'INVITED'
  const [editor, setEditor] = useState<Project | 'new'>()
  const [confirm, setConfirm] = useState<string>()
  function leave() {
    run(
      unwrap(api.DELETE('/api/student/teams/{team}/membership', { params })),
      invited ? 'Invitation declined.' : 'You left the team.',
    )
  }
  return (
    <Panel title={team.name} headingId={'team-' + team.id}>
      {invited ? (
        <>
          <p>
            You were invited to this team. Only teammates see your alias. The owner controls
            publication.
          </p>
          <form
            className="team-line"
            onSubmit={(e) => {
              const alias = fields(e)('alias')
              run(
                unwrap(api.POST('/api/student/teams/{team}/accept', { params, body: { alias } })),
                'You joined the team.',
              )
            }}
          >
            <label>
              Team alias
              <input name="alias" required maxLength={60} />
            </label>
            <button>Join team</button>
            <button type="button" className="secondary" onClick={leave}>
              Decline invitation
            </button>
          </form>
        </>
      ) : (
        <>
          <StatusPill>{owner ? 'Team owner' : 'Team member'}</StatusPill>
          <h3>Teammates</h3>
          <p>
            Team owner and {team.members.length} additional{' '}
            {team.members.length === 1 ? 'member' : 'members'}. Only the owner can invite students
            and publish projects.
          </p>
          {team.members.map((m) => (
            <div className="team-line" key={m.id}>
              {m.alias}
              {owner && (
                <button
                  className="secondary"
                  onClick={() =>
                    confirm === m.id
                      ? run(
                          unwrap(
                            api.DELETE('/api/student/teams/{team}/members/{membership}', {
                              params: { path: { team: team.id, membership: m.id } },
                            }),
                          ),
                          'Member removed.',
                        )
                      : setConfirm(m.id)
                  }
                >
                  {confirm === m.id ? 'Confirm removal' : 'Remove ' + m.alias}
                </button>
              )}
            </div>
          ))}
          {owner ? (
            <form
              className="team-line"
              onSubmit={(e) => {
                const email = fields(e)('email')
                if (
                  (e.nativeEvent as SubmitEvent).submitter?.getAttribute('value') === 'withdraw'
                ) {
                  run(
                    unwrap(
                      api.POST('/api/student/teams/{team}/invitations/withdraw', {
                        params,
                        body: { email },
                      }),
                    ),
                    'Any pending invitation for that address has been withdrawn.',
                  )
                  return
                }
                run(
                  unwrap(
                    api.POST('/api/student/teams/{team}/invitations', { params, body: { email } }),
                  ),
                  'Eligible students will see the invitation in Capstone teams. No email is sent.',
                )
              }}
            >
              <label>
                Student university email
                <input type="email" required maxLength={255} name="email" />
              </label>
              <button>Invite student</button>
              <button className="secondary" value="withdraw">
                Withdraw invitation
              </button>
            </form>
          ) : (
            <button
              className="secondary"
              onClick={() => (confirm === 'leave' ? leave() : setConfirm('leave'))}
            >
              {confirm === 'leave' ? 'Confirm departure' : 'Leave team'}
            </button>
          )}
          {confirm && (
            <button className="secondary" onClick={() => setConfirm(undefined)}>
              Cancel
            </button>
          )}
          <h3>Projects</h3>
          {!team.projects.length && !editor && <p>No projects yet.</p>}
          {owner && !editor && <button onClick={() => setEditor('new')}>New project</button>}
          {editor && (
            <ProjectEditor
              team={team.id}
              project={editor === 'new' ? undefined : editor}
              run={run}
              cancel={() => setEditor(undefined)}
            />
          )}
          {team.projects.map((project) => {
            function transition(action: 'SUBMIT' | 'REOPEN' | 'CLOSE', message: string) {
              run(
                unwrap(
                  api.POST('/api/student/teams/{team}/projects/{id}/{action}', {
                    params: {
                      path: { team: team.id, id: project.id, action },
                      query: { version: project.version },
                    },
                  }),
                ),
                message,
              )
            }
            return (
              <article className="team-project" key={project.id}>
                <h4>{project.title}</h4>
                <StatusPill>{project.status.replace('_', ' ')}</StatusPill>
                <p>{project.description}</p>
                <p>
                  <strong>Support needed</strong> {project.support}
                </p>
                {project.deadline && <p>Closes {dateWithYear(project.deadline)}</p>}
                {owner && !editor && (
                  <div className="inline-actions">
                    {project.status === 'DRAFT' && (
                      <>
                        <button className="secondary" onClick={() => setEditor(project)}>
                          Edit draft
                        </button>
                        <button
                          onClick={() => transition('SUBMIT', 'Submitted for moderator review.')}
                        >
                          Submit for review
                        </button>
                      </>
                    )}
                    {project.status === 'REJECTED' && (
                      <button
                        onClick={() =>
                          transition('REOPEN', 'Draft reopened. Edit it before resubmitting.')
                        }
                      >
                        Reopen draft
                      </button>
                    )}
                    {project.status === 'PUBLISHED' && (
                      <button
                        className="secondary"
                        onClick={() =>
                          confirm === project.id
                            ? transition('CLOSE', 'Project closed.')
                            : setConfirm(project.id)
                        }
                      >
                        {confirm === project.id ? 'Confirm closure' : 'Close project'}
                      </button>
                    )}
                  </div>
                )}
              </article>
            )
          })}
        </>
      )}
    </Panel>
  )
}

function ProjectEditor({
  team,
  project,
  run,
  cancel,
}: {
  team: string
  project?: Project
  run: Run
  cancel: () => void
}) {
  function save(e: FormEvent<HTMLFormElement>) {
    const value = fields(e)
    const body = {
      title: value('title'),
      description: value('description'),
      support: value('support'),
      deadline: new Date(value('deadline') + 'T23:59:59-04:00').toISOString(),
      version: project?.version ?? 0,
    }
    run(
      project
        ? unwrap(
            api.PUT('/api/student/teams/{team}/projects/{id}', {
              params: { path: { team, id: project.id } },
              body,
            }),
          )
        : unwrap(
            api.POST('/api/student/teams/{team}/projects', { params: { path: { team } }, body }),
          ),
      'Draft saved. Submit it when ready for review.',
    )
  }
  return (
    <form className="team-editor" onSubmit={save}>
      <h4>{project ? 'Edit draft' : 'New project'}</h4>
      <p>
        After moderator approval, sponsors will see this text and your team name. Leave out names,
        email, phone numbers, handles and links.
      </p>
      <label>
        Project title
        <input name="title" required maxLength={180} defaultValue={project?.title} />
      </label>
      <label>
        Project description
        <textarea
          name="description"
          required
          rows={4}
          maxLength={4000}
          defaultValue={project?.description}
        />
      </label>
      <label>
        Support needed
        <textarea
          name="support"
          required
          rows={3}
          maxLength={1200}
          defaultValue={project?.support}
          placeholder="Describe mentorship, equipment, funding, data or facilities you need."
        />
      </label>
      <label>
        Closing date
        <input
          name="deadline"
          type="date"
          required
          defaultValue={
            project?.deadline
              ? new Date(Date.parse(project.deadline) - 4 * 3600000).toISOString().slice(0, 10)
              : ''
          }
        />
      </label>
      <p className="hint">The listing closes at the end of that day in Puerto Rico.</p>
      <div className="inline-actions">
        <button>Save draft</button>
        <button className="secondary" type="button" onClick={cancel}>
          Cancel
        </button>
      </div>
    </form>
  )
}
