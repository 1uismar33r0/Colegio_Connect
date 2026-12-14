import AxeBuilder from '@axe-core/playwright'
import { expect, test, type Page, type TestInfo } from '@playwright/test'
import { FEED, mockBackend, type MockOptions } from './mockBackend'

// #28 / #22 AC2: axe-core in a real browser, so color contrast and rendered state are checked
// (jsdom in Vitest cannot). The gate is the issue's acceptance: no Critical or Serious
// violations. Moderate and minor findings are attached to the report for the sprint log.

const WCAG_TAGS = ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa']

async function scan(page: Page, testInfo: TestInfo) {
  const results = await new AxeBuilder({ page }).withTags(WCAG_TAGS).analyze()
  const summary = results.violations.map((v) => ({
    id: v.id,
    impact: v.impact,
    help: v.help,
    targets: v.nodes.map((n) => n.target.join(' ')),
  }))
  await testInfo.attach('axe-violations.json', {
    body: JSON.stringify(summary, null, 2),
    contentType: 'application/json',
  })
  const blocking = summary.filter((v) => v.impact === 'critical' || v.impact === 'serious')
  expect(blocking, 'Critical/Serious axe violations').toEqual([])
}

type PageCase = {
  name: string
  path: string
  mock?: MockOptions
  /** Wait for this text before scanning, so the loaded state is what gets checked. */
  ready: string | RegExp
  act?: (page: Page) => Promise<void>
}

const student: MockOptions = { roles: ['STUDENT'] }

const cases: PageCase[] = [
  { name: 'home', path: '/', ready: 'Colegio Connect' },
  { name: 'sign in', path: '/login', ready: 'Sign in' },
  { name: 'create account', path: '/register', ready: 'Create account' },
  { name: 'verify email', path: '/verify', ready: /verify/i },
  { name: 'page not found', path: '/no-such-page', ready: /not found/i },
  { name: 'discover feed', path: '/student', mock: student, ready: 'Showing 3 opportunities.' },
  {
    name: 'discover with filters from the URL',
    path: '/student?keyword=software&category=INTERNSHIP',
    mock: student,
    ready: 'Showing 1 opportunity.',
  },
  {
    name: 'discover empty result',
    path: '/student?keyword=nothing-matches',
    mock: student,
    ready: 'No opportunities match these filters.',
  },
  {
    name: 'discover load error',
    path: '/student',
    mock: { ...student, feedFails: true },
    ready: /try again/i,
  },
  {
    name: 'discover with details open, including Apply',
    path: '/student',
    mock: student,
    ready: 'Showing 3 opportunities.',
    act: async (page) => {
      const card = page.getByRole('article', { name: FEED[1].title })
      await card.getByRole('button', { name: 'View details' }).click()
      await expect(card.getByRole('region', { name: 'Listing details' })).toBeVisible()
      await expect(card.getByText(/Loading/)).toHaveCount(0)
    },
  },
  {
    name: 'discover detail no longer available',
    path: '/student',
    mock: { ...student, goneIds: [FEED[0].id] },
    ready: 'Showing 3 opportunities.',
    act: async (page) => {
      const card = page.getByRole('article', { name: FEED[0].title })
      await card.getByRole('button', { name: 'View details' }).click()
      await expect(card.getByText(/no longer available/)).toBeVisible()
    },
  },
  {
    name: 'report listing dialog',
    path: '/student',
    mock: student,
    ready: 'Showing 3 opportunities.',
    act: async (page) => {
      await page
        .getByRole('article', { name: FEED[0].title })
        .getByRole('button', { name: 'Report listing' })
        .click()
      await expect(page.getByRole('dialog')).toBeVisible()
    },
  },
  {
    name: 'saved opportunities, including one no longer available',
    path: '/student/saved',
    mock: { ...student, saved: [FEED[1].id, '0190eeee-0000-7000-8000-000000000099'] },
    ready: 'Opportunity no longer available',
  },
  {
    name: 'saved opportunities empty',
    path: '/student/saved',
    mock: student,
    ready: /haven't saved any opportunities yet/,
  },
  {
    name: 'student responses',
    path: '/student/responses',
    mock: student,
    ready: 'My applications',
  },
  {
    name: 'student profile',
    path: '/student/profile',
    mock: student,
    ready: 'Application profile',
  },
  {
    name: 'institution overview',
    path: '/institution',
    mock: { roles: ['INSTITUTIONAL'] },
    ready: 'Student Research Assistant',
  },
  {
    name: 'company dashboard',
    path: '/company',
    mock: { roles: ['COMPANY'], accountType: 'EXTERNAL_ORGANIZATION' },
    ready: 'Summer Software Internship',
  },
  {
    name: 'moderation review queue',
    path: '/moderation',
    mock: { roles: ['MODERATOR'] },
    ready: 'Green Block Network',
  },
  {
    name: 'moderation organizations',
    path: '/moderation/organizations',
    mock: { roles: ['MODERATOR'] },
    ready: 'Office of Student Research',
  },
]

for (const c of cases) {
  test(`axe: ${c.name}`, async ({ page }, testInfo) => {
    const backend = await mockBackend(page, c.mock)
    await page.goto(c.path)
    await expect(page.getByText(c.ready).first()).toBeVisible()
    await c.act?.(page)
    await scan(page, testInfo)
    expect(backend.unhandled, 'requests the mock does not answer').toEqual([])
  })
}
