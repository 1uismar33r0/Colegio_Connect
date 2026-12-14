import type { Page, Route } from '@playwright/test'
import type { components } from '../src/api/schema'

// Synthetic stand-in for the backend in browser tests (#28). Shapes come from the generated
// OpenAPI schema, so a contract change fails typecheck here. No real people or organizations.

type Schemas = components['schemas']
type Role = NonNullable<Schemas['UserResponse']['roles']>[number]

const id = (group: string, n: number) =>
  `0190${group}-0000-7000-8000-${String(n).padStart(12, '0')}`

export const FEED: Schemas['FeedItem'][] = [
  {
    id: id('eeee', 1),
    title: 'Community Health Data Project',
    source: 'University Office',
    sourceLabel: 'Verified UPRM institution',
    postedAt: '2026-11-08T16:00:00Z',
    deadline: '2027-05-30T16:00:00Z',
    type: 'Capstone sponsorship',
    summary: 'Build a practical data dashboard for community health outreach.',
    tags: ['Data science', 'Team project'],
  },
  {
    id: id('eeee', 2),
    title: 'Summer Software Internship',
    source: 'Northstar Labs',
    sourceLabel: 'Approved external company',
    postedAt: '2026-11-05T16:00:00Z',
    deadline: '2027-06-14T16:00:00Z',
    type: 'Internship',
    summary: 'Join a supervised product team focused on accessible web applications.',
    tags: ['Software', 'Summer'],
  },
  {
    id: id('eeee', 3),
    title: 'Campus Accessibility Project',
    source: 'Campus Design Team',
    sourceLabel: 'Verified student project',
    postedAt: '2026-11-04T16:00:00Z',
    deadline: '2027-04-30T16:00:00Z',
    type: 'Capstone sponsorship',
    summary: 'Help a capstone team improve accessible campus maps.',
    tags: [],
  },
]

const CATEGORY: Record<string, Schemas['ListingDetail']['category']> = {
  'Capstone sponsorship': 'CAPSTONE',
  Internship: 'INTERNSHIP',
}

export type MockOptions = {
  /** Roles of the signed-in synthetic user; omit for an anonymous visitor. */
  roles?: Role[]
  accountType?: Schemas['UserResponse']['accountType']
  /** Signing in through /api/auth/login grants these roles. */
  loginRoles?: Role[]
  /** Feed items to serve; filtering by keyword and category is applied on top. */
  feed?: Schemas['FeedItem'][]
  /** Listing IDs whose /details answer 404, as if they closed after the feed loaded. */
  goneIds?: string[]
  /** Answer the feed with a 500 problem. */
  feedFails?: boolean
  /** Listing IDs already saved; a saved ID in goneIds is served as no longer available. */
  saved?: string[]
}

export type MockBackend = { feedRequests: URLSearchParams[]; unhandled: string[] }

const problem = (status: number, title: string) => ({
  status,
  contentType: 'application/problem+json',
  body: JSON.stringify({ type: 'about:blank', title, status }),
})

export async function mockBackend(page: Page, options: MockOptions = {}): Promise<MockBackend> {
  const state: MockBackend = { feedRequests: [], unhandled: [] }
  let roles = options.roles
  const feed = options.feed ?? FEED
  // Saved listings (#23), newest first, kept for the page's lifetime like the real backend.
  const saved = new Map((options.saved ?? []).map((s, n) => [s, `2026-11-1${n}T16:00:00Z`]))
  const available = (listingId: string) =>
    !options.goneIds?.includes(listingId) && feed.some((f) => f.id === listingId)
  const json = (route: Route, body: unknown, status = 200) =>
    route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) })

  // Only the backend's /api paths: a glob like **/api/** would also catch Vite's /src/api modules.
  await page.route(
    (url) => url.pathname.startsWith('/api/'),
    async (route) => {
      const request = route.request()
      const url = new URL(request.url())
      const path = url.pathname
      const method = request.method()
      const key = `${method} ${path}`

      if (key === 'GET /api/auth/csrf') {
        return route.fulfill({
          status: 204,
          headers: { 'set-cookie': 'XSRF-TOKEN=synthetic-csrf; Path=/; SameSite=Lax' },
        })
      }
      if (key === 'GET /api/auth/me') {
        if (!roles) return route.fulfill(problem(401, 'Unauthorized'))
        return json(route, {
          id: id('aaaa', 9),
          email: 'student.synthetic@example.test',
          accountType: options.accountType ?? 'UPRM_MEMBER',
          roles,
        } satisfies Schemas['UserResponse'])
      }
      if (key === 'POST /api/auth/login') {
        roles = options.loginRoles ?? ['STUDENT']
        return json(route, { id: id('aaaa', 9), email: 'student.synthetic@example.test', roles })
      }
      if (key === 'POST /api/auth/logout') {
        roles = undefined
        return route.fulfill({ status: 204 })
      }
      if (!roles) return route.fulfill(problem(401, 'Unauthorized'))

      if (key === 'GET /api/listings/feed') {
        state.feedRequests.push(url.searchParams)
        if (options.feedFails) return route.fulfill(problem(500, 'Synthetic failure'))
        const keyword = url.searchParams.get('keyword')?.toLowerCase()
        const category = url.searchParams.get('category')
        const pageIndex = Number(url.searchParams.get('page') ?? 0)
        const items = feed.filter(
          (item) =>
            (!keyword || `${item.title} ${item.summary}`.toLowerCase().includes(keyword)) &&
            (!category || CATEGORY[item.type] === category),
        )
        const size = Number(url.searchParams.get('size') ?? 20)
        return json(route, items.slice(pageIndex * size, (pageIndex + 1) * size))
      }
      const detail = path.match(/^\/api\/listings\/([^/]+)\/details$/)
      if (method === 'GET' && detail) {
        const item = feed.find((f) => f.id === detail[1])
        if (!item || options.goneIds?.includes(item.id))
          return route.fulfill(problem(404, 'Listing not found.'))
        return json(route, {
          ...item,
          category: CATEGORY[item.type] ?? 'JOB',
          categoryDetail: null,
          organizationId: null,
        } satisfies Schemas['ListingDetail'])
      }
      const savedItem = path.match(/^\/api\/me\/saved-listings\/([^/]+)$/)
      if (savedItem) {
        const listingId = savedItem[1]
        if (method === 'GET') return json(route, { saved: saved.has(listingId) })
        if (method === 'DELETE') {
          saved.delete(listingId)
          return route.fulfill({ status: 204 })
        }
        if (method === 'PUT') {
          if (!available(listingId)) return route.fulfill(problem(404, 'Listing not found.'))
          if (!saved.has(listingId)) saved.set(listingId, new Date().toISOString())
          return route.fulfill({ status: 204 })
        }
      }
      if (key === 'GET /api/me/saved-listings') {
        const rows = [...saved].sort(([, a], [, b]) => b.localeCompare(a))
        return json(
          route,
          rows.map(([listingId, savedAt]) => {
            const listing = available(listingId) ? feed.find((f) => f.id === listingId) : undefined
            return { listingId, savedAt, available: !!listing, listing }
          }) satisfies Schemas['SavedListing'][],
        )
      }
      if (method === 'POST' && /^\/api\/listings\/[^/]+\/reports$/.test(path))
        return route.fulfill({ status: 201, contentType: 'application/json', body: '{}' })

      switch (key) {
        case 'GET /api/me/activity':
          return json(route, { activeResponses: 1, saved: saved.size })
        case 'GET /api/student/applications':
          return json(route, [] satisfies Schemas['Receipt'][])
        case 'GET /api/student/application-profile':
          return json(route, { studyArea: 'ENGINEERING', studyLevel: 'UNDERGRADUATE' })
        case 'GET /api/institution/overview':
          return json(route, {
            stats: { published: 2, newResponses: 1, drafts: 1 },
            recent: [
              {
                id: id('eeee', 11),
                title: 'Student Research Assistant',
                type: 'Research position',
                sourceLabel: 'Verified UPRM institution',
                newResponses: 1,
                status: 'PUBLISHED',
              },
            ],
          })
        case 'GET /api/company/dashboard':
          return json(route, {
            stats: { activeListings: 1, responses: 2, approvalStatus: 'APPROVED' },
            active: [
              {
                id: id('eeee', 21),
                title: 'Summer Software Internship',
                type: 'Internship',
                sourceLabel: 'Approved external company',
                closesAt: '2027-06-14T16:00:00Z',
                responses: 2,
              },
            ],
            attention: { newResponses: 1 },
          })
        case 'GET /api/company/listings':
          return json(route, [])
        case 'GET /api/admin/review-queue':
          return json(route, {
            stats: { awaitingReview: 1, pendingVerification: 1, reportedListings: 0 },
            items: [
              {
                id: id('bbbb', 2),
                submission: 'Green Block Network',
                submittedBy: 'Green Block Network',
                sourceLabel: null,
                reason: 'NEW_ORGANIZATION',
                receivedAt: null,
              },
            ],
          })
        case 'GET /api/admin/audit-events':
          return json(route, { items: [], page: 0, size: 20, totalElements: 0, totalPages: 0 })
        case 'GET /api/admin/organizations/pending':
          return json(route, { items: [], page: 0, size: 20, totalElements: 0, totalPages: 0 })
        case 'GET /api/admin/organizations/offices':
          return json(route, [
            {
              id: id('bbbb', 10),
              name: 'Office of Student Research',
              type: 'UPRM_OFFICE',
              members: 1,
            },
          ])
        case 'GET /api/admin/companies':
          return json(route, [])
      }

      // Anything else is a gap in this mock, not a backend answer: fail loudly in the test.
      state.unhandled.push(key)
      return route.fulfill(problem(501, `Not mocked: ${key}`))
    },
  )
  return state
}
