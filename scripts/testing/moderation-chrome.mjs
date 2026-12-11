// Invoked by moderation-chrome.ps1 against its fresh, labelled PostgreSQL container.
import assert from 'node:assert/strict'
import { execFileSync } from 'node:child_process'
import { randomBytes } from 'node:crypto'
import { createRequire } from 'node:module'

const { chromium } = createRequire(import.meta.url)(
  process.env.PLAYWRIGHT_CORE || 'playwright-core',
)
const database = process.env.MODERATION_TEST_CONTAINER
const base = process.env.MODERATION_UI_URL
assert.match(base, /^http:\/\/127\.0\.0\.1:\d+$/)
assert.equal(
  execFileSync(
    'docker',
    ['inspect', '--format', '{{ index .Config.Labels "colegio.test" }}', database],
    { encoding: 'utf8' },
  ).trim(),
  'issue39',
)
const sql = (statement) =>
  execFileSync(
    'docker',
    ['exec', '-i', database, 'psql', '-XqAt', '-v', 'ON_ERROR_STOP=1', '-U', 'postgres'],
    {
      input: statement,
      encoding: 'utf8',
      stdio: ['pipe', 'pipe', 'pipe'],
    },
  ).trim()
assert.equal(sql('SELECT count(*) FROM users'), '0')
const password = randomBytes(24).toString('hex')
sql(`CREATE EXTENSION pgcrypto;
  INSERT INTO users(email,password_hash,account_type,email_verified)
  SELECT name || '@upr.edu', '{bcrypt}' || crypt('${password}',gen_salt('bf',6)), 'UPRM_MEMBER', true
  FROM unnest(ARRAY['owner','mod','one','two','three']) name;
  INSERT INTO role_assignments(user_id,role) SELECT id,'MODERATOR' FROM users WHERE email='mod@upr.edu';
  INSERT INTO role_assignments(user_id,role) SELECT id,'STUDENT' FROM users WHERE email='owner@upr.edu';
  INSERT INTO capstone_teams(name,owner_user_id) SELECT 'Synthetic team',id FROM users WHERE email='owner@upr.edu';
  INSERT INTO listings(publisher_user_id,capstone_team_id,title,summary,opportunity_type,status,trust_label,closes_at,posted_at)
  SELECT t.owner_user_id,t.id,fixture.title,'Synthetic case for moderation review','CAPSTONE',fixture.state,
         'VERIFIED_STUDENT_PROJECT',now()+interval '5 days',CASE WHEN fixture.state='PUBLISHED' THEN now() END
    FROM capstone_teams t CROSS JOIN (VALUES ('Summer research','IN_REVIEW'),('Rejected project','IN_REVIEW'),
    ('Expiring project','PUBLISHED')) AS fixture(title,state);`)
assert.equal(sql('SELECT count(*) FROM organizations'), '0')
const id = (title) => sql(`SELECT id FROM listings WHERE title='${title}'`)
const ownerId = sql("SELECT id FROM users WHERE email='owner@upr.edu'")
const modId = sql("SELECT id FROM users WHERE email='mod@upr.edu'")
const main = 'Summer research',
  expired = 'Expiring project'
const browser = await chromium.launch({ executablePath: process.env.CHROME_PATH, headless: true })
const audits = []
try {
  async function login(name) {
    const page = await browser.newPage()
    page.setDefaultTimeout(10000)
    await page.goto(base + '/login')
    await page.locator('[name=email]').fill(name + '@upr.edu')
    await page.locator('[name=password]').fill(password)
    await page.getByRole('button', { name: 'Sign in' }).click()
    await page.waitForURL('**/dashboard')
    return page
  }
  const [mod, owner, one, two, three] = await Promise.all(
    ['mod', 'owner', 'one', 'two', 'three'].map(login),
  )
  async function report(page, title, reason) {
    await page.goto(base + '/listings')
    await page
      .getByRole('article', { name: title, exact: true })
      .getByRole('button', { name: 'Report listing' })
      .click()
    await page.getByRole('dialog').getByLabel('Reason', { exact: true }).fill(reason)
    const saved = page.waitForResponse(
      (r) => r.request().method() === 'POST' && r.url().endsWith('/reports'),
    )
    await page.getByRole('button', { name: 'Submit report' }).click()
    assert.equal((await saved).status(), 204)
    await page.getByText('Report received.', { exact: true }).waitFor()
  }
  async function visible(title, expected) {
    const loaded = one.waitForResponse(
      (r) => r.url().includes('/api/listings/feed') && r.status() === 200,
    )
    await one.goto(base + '/listings')
    const feed = await (await loaded).json()
    assert.equal(
      feed.some((i) => i.title === title),
      expected,
    )
    if (expected) await one.getByRole('article', { name: title, exact: true }).waitFor()
    else assert.equal(await one.getByRole('article', { name: title, exact: true }).count(), 0)
  }
  async function open(title) {
    await mod.goto(base + '/moderation')
    await mod.getByRole('button', { name: 'Review ' + title, exact: true }).click()
    await mod.getByText('Synthetic case for moderation review', { exact: true }).waitFor()
  }
  async function decide(title, button, state, event) {
    await open(title)
    await mod.getByRole('button', { name: button, exact: true }).click()
    const saved = mod.waitForResponse(
      (r) => r.request().method() === 'POST' && r.url().endsWith('/moderation'),
    )
    await mod.getByRole('button', { name: 'Confirm decision' }).click()
    const result = await saved
    assert.equal(result.status(), 200)
    assert.equal((await result.json()).status, state)
    await mod
      .getByText('Listing decision recorded. Status: ' + state + '.', { exact: true })
      .waitFor()
    audits.push([event, id(title)])
  }
  async function restrict(button, event) {
    await mod.goto(base + '/moderation/accounts?userId=' + ownerId)
    await mod.getByRole('button', { name: button, exact: true }).click()
    const saved = mod.waitForResponse(
      (r) => r.request().method() === 'POST' && r.url().endsWith('/restrictions'),
    )
    await mod.getByRole('button', { name: 'Confirm account action' }).click()
    const result = await saved
    assert.equal(result.status(), 200)
    audits.push([event, ownerId])
    return result.json()
  }
  await decide(main, 'Approve listing', 'PUBLISHED', 'LISTING_APPROVED')
  await decide('Rejected project', 'Reject listing', 'REJECTED', 'LISTING_REJECTED')
  await report(owner, main, 'Poster follow-up')
  for (const title of [main, expired]) {
    await report(one, title, 'First concern')
    await report(two, title, 'Second concern')
    await visible(title, true)
    await report(three, title, 'Third concern')
    await visible(title, false)
    audits.push(['LISTING_AUTO_HIDDEN', id(title)])
    await open(title)
    assert.equal(await mod.getByText(/Included in this hold/).count(), 3)
  }
  await decide(main, 'Clear hold', 'PUBLISHED', 'LISTING_CLEARED')
  await visible(main, true)
  assert.equal(
    sql(`SELECT detail FROM listing_reports WHERE listing_id='${id(main)}' AND status='OPEN'`),
    'Poster follow-up',
  )
  assert.equal(
    sql(`SELECT count(*) FROM listing_reports WHERE listing_id='${id(main)}' AND status='CLEARED'`),
    '3',
  )
  sql(`UPDATE listings SET closes_at=now()-interval '1 second' WHERE id='${id(expired)}'`)
  await decide(expired, 'Clear hold', 'CLOSED', 'LISTING_CLEARED')
  await visible(expired, false)
  await decide(main, 'Hide listing', 'HIDDEN', 'LISTING_HIDDEN')
  await decide(main, 'Confirm violation and remove listing', 'REMOVED', 'LISTING_REMOVED')
  await visible(main, false)
  assert.equal(sql(`SELECT listing_review_required FROM users WHERE id='${ownerId}'`), 't')
  assert.equal(sql("SELECT count(*) FROM listing_reports WHERE status='OPEN'"), '0')
  assert.deepEqual(await restrict('Clear poster flag', 'POSTER_FLAG_CLEARED'), {
    status: 'ACTIVE',
    reviewRequired: false,
  })
  assert.deepEqual(await restrict('Suspend account', 'ACCOUNT_SUSPENDED'), {
    status: 'SUSPENDED',
    reviewRequired: false,
  })
  assert.equal((await owner.request.get(base + '/api/auth/me')).status(), 403)
  const denied = await browser.newPage()
  await denied.goto(base + '/login')
  await denied.locator('[name=email]').fill('owner@upr.edu')
  await denied.locator('[name=password]').fill(password)
  const auth = denied.waitForResponse((r) => r.url().endsWith('/api/auth/login'))
  await denied.getByRole('button', { name: 'Sign in' }).click()
  assert.equal((await (await auth).json()).code, 'ACCOUNT_SUSPENDED')
  const audit = await mod.request.get(base + '/api/admin/audit-events')
  assert.equal(audit.status(), 200)
  const events = (await audit.json()).items
  assert.equal(events.length, audits.length)
  for (const [action, target] of audits) {
    const matches = events.filter((e) => e.action === action && e.targetId === target)
    assert.equal(matches.length, 1)
    const e = matches[0]
    assert.ok(Date.parse(e.occurredAt))
    if (action === 'LISTING_AUTO_HIDDEN') {
      assert.equal(e.actorKind, 'SYSTEM')
      assert.equal(e.actorId, null)
      assert.equal(e.reportCause.threshold, 3)
      assert.equal(e.reportCause.policyVersion, 1)
      assert.equal(e.reportCause.qualifyingCount, 3)
      assert.equal(
        e.reportCause.triggeringReportId,
        sql(
          `SELECT id FROM listing_reports WHERE listing_id='${target}' AND detail='Third concern'`,
        ),
      )
    } else {
      assert.equal(e.actorKind, 'USER')
      assert.equal(e.actorId, modId)
    }
  }
  assert.equal(sql('SELECT count(*) FROM organizations'), '0')
  console.log(
    'PASS Chrome ' +
      browser.version() +
      ' with PostgreSQL and zero organizations. Verified ' +
      events.length +
      ' audit events, cohort clearance, expiry, removal, flag clearance and suspension.',
  )
} finally {
  await browser.close()
}
