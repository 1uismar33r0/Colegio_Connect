import { RoleShell, type RoleSection } from '../../components/RoleShell'
import { useAuth } from '../../auth/useAuth'
import { useCallback, useEffect, useId, useMemo, useRef, useState, type FormEvent } from 'react'
import { companyCategories } from '../company/companyCategories'
import { ExpressInterest } from '../Interests'
import { Apply } from './Applications'
import { Link, matchPath, Navigate, useLocation, useSearchParams } from 'react-router'
import { uuidError } from '../../api/ids'
import { FEED_PAGE_SIZE, OPPORTUNITY_CATEGORIES, SOURCE_LABELS } from '../../api/listingOptions'
import { ApiError } from '../../api/problem'
import {
  getListingDetail,
  getStudentActivity,
  getStudentFeed,
  type FeedItem,
  type StudentFeedFilters,
} from '../../api/roleData'
import { useApiData } from '../../api/useApiData'
import { AsyncContent } from '../../components/AsyncContent'
import {
  EmptyState,
  ListingSourceLabel,
  PageHeading,
  Panel,
  StatusPill,
} from '../../components/PagePieces'
import { Pager } from '../../components/Pager'
import { dateWithYear, shortDate } from '../format'
import { FILTER_NAMES, readDiscoverQuery, writeDiscoverQuery } from './discoverQuery'
import { ReportListingDialog } from './ReportListingDialog'
import { SaveListingButton } from './SaveListingButton'

export function StudentAreaShell({ label, sections }: { label: string; sections: RoleSection[] }) {
  const { roles } = useAuth()
  const { pathname } = useLocation()
  if (roles.includes('STUDENT')) return <RoleShell label={label} sections={sections} />
  const personalPage = sections.slice(1).some((section) => matchPath(section.to, pathname))
  if (personalPage) return <Navigate to="/student" replace />
  return <RoleShell label={label} sections={sections.slice(0, 1)} />
}

export function StudentDiscover({ studentArea = true }: { studentArea?: boolean }) {
  const { roles } = useAuth()
  const isStudent = roles.includes('STUDENT')
  const showActivity = studentArea && isStudent
  // Remounting the activity panel after a save or removal refreshes its saved count.
  const [savedChanges, setSavedChanges] = useState(0)
  // Filters and page come from the URL, so Back/Forward, reload and shared links keep them.
  const [params, setParams] = useSearchParams()
  const search = params.toString()
  const query = useMemo(() => readDiscoverQuery(new URLSearchParams(search)), [search])
  const loadFeed = useCallback(() => getStudentFeed(query.filters, query.page), [query])
  const feed = useApiData(loadFeed)
  const filtered = Object.values(query.filters).some(Boolean)
  const show = (filters: StudentFeedFilters, page: number) =>
    setParams(writeDiscoverQuery({ filters, page }))

  return (
    <>
      <PageHeading
        title="Find your next opportunity"
        description="Explore jobs, internships, co-ops, research and capstone sponsorships."
        action={
          showActivity && (
            <Link className="button-link secondary" to="/student/responses">
              View my responses
            </Link>
          )
        }
      />

      {roles.includes('MODERATOR') && <Link to="/moderation">Open moderation queue</Link>}
      <FeedFilters filters={query.filters} onApply={(filters) => show(filters, 0)} />

      <div className={showActivity ? 'columns' : undefined}>
        <section aria-labelledby="feed-heading">
          <h2 id="feed-heading">Opportunities</h2>
          {/* Always mounted, so screen readers hear the new count after each search. */}
          <p role="status" className="hint">
            {feed.status === 'success' ? resultCount(feed.data.length, query.page) : ''}
          </p>
          <AsyncContent result={feed} loadingLabel="Loading opportunities…">
            {(items) =>
              items.length === 0 ? (
                <EmptyState>
                  {query.page > 0
                    ? 'There are no more opportunities.'
                    : filtered
                      ? 'No opportunities match these filters.'
                      : 'There are no open opportunities right now.'}
                </EmptyState>
              ) : (
                <>
                  <ul className="card-list">
                    {items.map((item) => (
                      <li key={item.id}>
                        <OpportunityCard
                          item={item}
                          canSave={isStudent}
                          onSavedChange={() => setSavedChanges((n) => n + 1)}
                        />
                      </li>
                    ))}
                  </ul>
                  <Pager
                    label="Opportunity pages"
                    page={query.page}
                    hasNext={items.length === FEED_PAGE_SIZE}
                    onChange={(page) => show(query.filters, page)}
                  />
                </>
              )
            }
          </AsyncContent>
        </section>

        {showActivity && <StudentActivityPanel key={savedChanges} />}
      </div>
    </>
  )
}

function resultCount(count: number, page: number) {
  if (count === 0) return 'No opportunities found.'
  const noun = count === 1 ? 'opportunity' : 'opportunities'
  return page > 0 ? `Showing ${count} ${noun} on page ${page + 1}.` : `Showing ${count} ${noun}.`
}

function StudentActivityPanel() {
  const activity = useApiData(getStudentActivity)
  return (
    <div>
      <Panel title="My activity" headingId="activity-heading">
        <AsyncContent result={activity} loadingLabel="Loading your activity…">
          {(a) => (
            <ul className="rows">
              <li className="row">
                <div>
                  <strong>Responses</strong>
                  <span className="hint">Opportunities you've contacted</span>
                </div>
                <StatusPill>{a.activeResponses} active</StatusPill>
              </li>
              <li className="row">
                <div>
                  <strong>Saved</strong>
                  <span className="hint">Come back to these later</span>
                </div>
                <StatusPill>{a.saved} saved</StatusPill>
              </li>
            </ul>
          )}
        </AsyncContent>
      </Panel>
    </div>
  )
}

function FeedFilters({
  filters,
  onApply,
}: {
  filters: StudentFeedFilters
  onApply: (filters: StudentFeedFilters) => void
}) {
  const id = useId()
  const [organizationError, setOrganizationError] = useState<string>()
  const formRef = useRef<HTMLFormElement>(null)

  // Show the URL's filters in the fields (on load, Back/Forward, or a shared link). The fields
  // are updated in place rather than remounted, so focus stays on "Apply filters" after a search.
  const applied = JSON.stringify(filters)
  useEffect(() => {
    const form = formRef.current
    if (!form) return
    const current: StudentFeedFilters = JSON.parse(applied)
    for (const name of FILTER_NAMES) {
      const field = form.elements.namedItem(name)
      if (field instanceof HTMLInputElement || field instanceof HTMLSelectElement) {
        field.value = current[name] ?? ''
      }
    }
    if (current.organizationId) form.querySelector('details')?.setAttribute('open', '')
  }, [applied])

  const submit = (e: FormEvent<HTMLFormElement>) => {
    e.preventDefault()
    const form = e.currentTarget
    const data = new FormData(form)
    const value = (name: string) => String(data.get(name) ?? '').trim() || undefined
    const organizationId = value('organizationId')?.toLowerCase()

    const problem = organizationId ? uuidError(organizationId, 'organization ID') : undefined
    setOrganizationError(problem)
    if (problem) {
      // Open the disclosure first; a field inside a closed <details> can't take focus.
      form.querySelector('details')?.setAttribute('open', '')
      form.querySelector<HTMLElement>('[name="organizationId"]')?.focus()
      return
    }
    onApply({
      keyword: value('keyword'),
      category: value('category'),
      sourceLabel: value('sourceLabel'),
      deadlineOnOrBefore: value('deadlineOnOrBefore'),
      organizationId,
    })
  }

  return (
    <form
      ref={formRef}
      className="filters"
      role="search"
      aria-label="Filter opportunities"
      onSubmit={submit}
      noValidate
    >
      <div className="filter">
        <label htmlFor={`${id}-keyword`}>Keyword</label>
        <input id={`${id}-keyword`} name="keyword" type="search" placeholder="Search by keyword" />
      </div>
      <div className="filter">
        <label htmlFor={`${id}-category`}>Category</label>
        <select id={`${id}-category`} name="category" defaultValue="">
          <option value="">All categories</option>
          {OPPORTUNITY_CATEGORIES.map((c) => (
            <option key={c.value} value={c.value}>
              {c.label}
            </option>
          ))}
        </select>
      </div>
      <div className="filter">
        <label htmlFor={`${id}-source`}>Publisher</label>
        <select id={`${id}-source`} name="sourceLabel" defaultValue="">
          <option value="">All verified publishers</option>
          {SOURCE_LABELS.map((s) => (
            <option key={s.value} value={s.value}>
              {s.label}
            </option>
          ))}
        </select>
      </div>
      <div className="filter">
        <label htmlFor={`${id}-deadline`}>Closes on or before</label>
        <input
          id={`${id}-deadline`}
          name="deadlineOnOrBefore"
          type="date"
          aria-describedby={`${id}-deadline-hint`}
        />
        <span id={`${id}-deadline-hint`} className="hint">
          Puerto Rico date
        </span>
      </div>
      <details className="filter more-filters">
        <summary>More filters</summary>
        <label htmlFor={`${id}-organization`}>Organization ID</label>
        <input
          id={`${id}-organization`}
          name="organizationId"
          autoComplete="off"
          spellCheck={false}
          aria-invalid={organizationError ? true : undefined}
          aria-describedby={organizationError ? `${id}-organization-error` : undefined}
        />
        {organizationError && (
          <span id={`${id}-organization-error`} className="field-error">
            {organizationError}
          </span>
        )}
      </details>
      <button type="submit" className="secondary">
        Apply filters
      </button>
    </form>
  )
}

/** One listing in the feed or the Saved page. Save is offered only to students (#23). */
export function OpportunityCard({
  item,
  canSave,
  initiallySaved,
  onSavedChange,
}: {
  item: FeedItem
  canSave: boolean
  initiallySaved?: boolean
  onSavedChange?: (saved: boolean) => void
}) {
  const [opened, setOpened] = useState(false)
  const headingId = `opportunity-${item.id}`
  const detailsId = `opportunity-details-${item.id}`
  return (
    <article className="card" aria-labelledby={headingId}>
      <div className="card-head">
        <div>
          <h3 id={headingId}>{item.title}</h3>
          <p className="hint">
            {item.source} · Posted <time dateTime={item.postedAt}>{shortDate(item.postedAt)}</time>{' '}
            · Closes <time dateTime={item.deadline}>{dateWithYear(item.deadline)}</time>
          </p>
          <ListingSourceLabel label={item.sourceLabel} />
        </div>
        <span className="tag">{item.type}</span>
      </div>
      <p>{item.summary}</p>
      {item.tags.length > 0 && (
        <ul className="tags" aria-label="Topics">
          {item.tags.map((tag) => (
            <li key={tag} className="tag">
              {tag}
            </li>
          ))}
        </ul>
      )}
      <div id={detailsId}>
        {opened && (
          <ListingDetails
            id={item.id}
            organization={item.source}
            canApply={item.sourceLabel !== 'Verified student project'}
          />
        )}
      </div>
      <div className="card-actions">
        <button
          type="button"
          aria-expanded={opened}
          aria-controls={detailsId}
          onClick={() => setOpened(!opened)}
        >
          {opened ? 'Close details' : 'View details'}
        </button>
        {canSave && (
          <SaveListingButton
            listingId={item.id}
            initiallySaved={initiallySaved}
            onChange={onSavedChange}
          />
        )}
        <ReportListingDialog item={item} />
      </div>
    </article>
  )
}

function ListingDetails({
  id,
  organization,
  canApply,
}: {
  id: string
  organization: string
  /** Organization listings take applications; student team projects don't (#50). */
  canApply: boolean
}) {
  const load = useCallback(() => getListingDetail(id), [id])
  const result = useApiData(load)
  if (
    result.status === 'error' &&
    result.error instanceof ApiError &&
    result.error.status === 404
  ) {
    // Closed, hidden or expired since the feed loaded: say so instead of offering a retry.
    return (
      <EmptyState>
        This opportunity is no longer available. It may have closed or been removed.
      </EmptyState>
    )
  }
  return (
    <AsyncContent result={result} loadingLabel="Loading listing details">
      {(detail) => (
        <section aria-label="Listing details">
          <h4>{detail.title}</h4>
          <p>{detail.summary}</p>
          {detail.categoryDetail && (
            <p>
              <strong>
                {!canApply
                  ? 'Support needed'
                  : detail.category && detail.category in companyCategories
                    ? companyCategories[detail.category as keyof typeof companyCategories].field
                    : 'Details'}
              </strong>{' '}
              {detail.categoryDetail}
            </p>
          )}
          {detail.category === 'RESEARCH_PARTICIPATION' && detail.externalFormUrl && (
            <p>
              <a href={detail.externalFormUrl}>Open research participation form</a>
            </p>
          )}
          {canApply ? (
            <Apply listing={id} organization={organization} />
          ) : (
            <ExpressInterest projectId={id} />
          )}
          <p>
            {canApply ? 'Application deadline:' : 'Project closes:'}{' '}
            <time dateTime={detail.deadline}>{dateWithYear(detail.deadline)}</time>
          </p>
        </section>
      )}
    </AsyncContent>
  )
}
