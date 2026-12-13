import { expect, test, type Locator, type Page } from '@playwright/test'
import { FEED, mockBackend } from './mockBackend'

// #22 AC1 / #28: the primary discovery tasks done with the keyboard only. No mouse clicks;
// every step moves focus with Tab/Shift+Tab and acts with Enter, Space, arrows or Escape.
// The manual checklist in docs/testing/accessibility/keyboard-checklist.md mirrors these steps.

/** Tab forward until `target` has focus; fails if it is not reachable within `max` presses. */
async function tabTo(page: Page, target: Locator, max = 40) {
  for (let i = 0; i < max; i++) {
    if (await target.evaluate((el) => el === document.activeElement)) return
    await page.keyboard.press('Tab')
  }
  throw new Error(`Not reachable with Tab: ${target}`)
}

/** The focused element draws a visible focus indicator (outline or box-shadow). */
async function expectVisibleFocus(target: Locator) {
  await expect(target).toBeFocused()
  const style = await target.evaluate((el) => {
    const s = getComputedStyle(el)
    return { outline: s.outlineStyle, width: parseFloat(s.outlineWidth), shadow: s.boxShadow }
  })
  expect(
    (style.outline !== 'none' && style.width > 0) || style.shadow !== 'none',
    `focus indicator on ${target}`,
  ).toBe(true)
}

test('a student signs in, searches, opens details and reports a listing by keyboard', async ({
  page,
}) => {
  const backend = await mockBackend(page, { loginRoles: ['STUDENT'] })
  await page.goto('/student')

  // Sign in: the guard sends the visitor to /login and back to Discover afterwards.
  const email = page.getByLabel('Email')
  await tabTo(page, email)
  await page.keyboard.type('student.synthetic@example.test')
  await page.keyboard.press('Tab')
  await expect(page.getByLabel('Password')).toBeFocused()
  await page.keyboard.type('synthetic-password-1')
  await page.keyboard.press('Enter')
  await expect(page).toHaveURL(/\/student$/)
  await expect(page.getByText('Showing 3 opportunities.')).toBeVisible()

  // Search: keyword, then a category picked with the arrow keys, then Enter on Apply.
  const keyword = page.getByLabel('Keyword')
  await tabTo(page, keyword)
  await expectVisibleFocus(keyword)
  await page.keyboard.type('software')
  await page.keyboard.press('Tab')
  const category = page.getByLabel('Category')
  await expect(category).toBeFocused()
  // A closed native select changes its value with the arrow keys.
  for (let i = 0; i < 10 && (await category.inputValue()) !== 'INTERNSHIP'; i++) {
    await page.keyboard.press('ArrowDown')
  }
  await expect(category).toHaveValue('INTERNSHIP')
  const apply = page.getByRole('button', { name: 'Apply filters' })
  await tabTo(page, apply)
  await expectVisibleFocus(apply)
  await page.keyboard.press('Enter')
  await expect(page).toHaveURL(/\?keyword=software&category=INTERNSHIP$/)
  await expect(page.getByText('Showing 1 opportunity.')).toBeVisible()
  await expect(apply).toBeFocused()
  expect(backend.feedRequests.at(-1)?.get('category')).toBe('INTERNSHIP')

  // Details: open with Enter, close with Space; the toggle reports its state.
  const card = page.getByRole('article', { name: FEED[1].title })
  const toggle = card.getByRole('button', { name: 'View details' })
  await tabTo(page, toggle)
  await expectVisibleFocus(toggle)
  await page.keyboard.press('Enter')
  await expect(card.getByRole('region', { name: 'Listing details' })).toBeVisible()
  const close = card.getByRole('button', { name: 'Close details' })
  await expect(close).toBeFocused()
  await expect(close).toHaveAttribute('aria-expanded', 'true')
  await page.keyboard.press('Space')
  await expect(card.getByRole('region', { name: 'Listing details' })).toHaveCount(0)

  // Report: the modal takes focus, Escape cancels and focus returns to the opener; then a
  // second report is typed and submitted.
  const report = card.getByRole('button', { name: 'Report listing' })
  await tabTo(page, report)
  await page.keyboard.press('Enter')
  const dialog = page.getByRole('dialog', { name: `Report ${FEED[1].title}` })
  await expect(dialog).toBeVisible()
  await expect(dialog.getByLabel('Reason')).toBeFocused()
  await page.keyboard.press('Escape')
  await expect(dialog).toBeHidden()
  await expect(report).toBeFocused()

  await page.keyboard.press('Enter')
  await expect(dialog.getByLabel('Reason')).toBeFocused()
  await page.keyboard.type('Synthetic report: the deadline in the summary is out of date.')
  await page.keyboard.press('Tab')
  await expect(dialog.getByRole('button', { name: 'Submit report' })).toBeFocused()
  await page.keyboard.press('Enter')
  await expect(card.getByText('Report received.')).toBeVisible()

  // Browser Back restores the unfiltered feed and empties the fields. Alt+Left is a browser-UI
  // shortcut that headless Chromium does not map to history, so the Back command is issued
  // directly; the manual checklist covers the real shortcut.
  await page.goBack()
  await expect(page).toHaveURL(/\/student$/)
  await expect(page.getByText('Showing 3 opportunities.')).toBeVisible()
  await expect(keyword).toHaveValue('')
  expect(backend.unhandled).toEqual([])
})

test('the feed pager and the More filters disclosure work by keyboard', async ({ page }) => {
  const many = Array.from({ length: 25 }, (_, i) => ({
    ...FEED[0],
    id: `0190eeee-0000-7000-8000-${String(100 + i).padStart(12, '0')}`,
    title: `Synthetic opportunity ${i + 1}`,
  }))
  const backend = await mockBackend(page, { roles: ['STUDENT'], feed: many })
  await page.goto('/student')
  await expect(page.getByText('Showing 20 opportunities.')).toBeVisible()

  const next = page.getByRole('button', { name: 'Next page' })
  await tabTo(page, next, 200)
  await page.keyboard.press('Enter')
  await expect(page).toHaveURL(/\?page=1$/)
  await expect(page.getByText('Showing 5 opportunities on page 2.')).toBeVisible()

  // An invalid organization ID opens the disclosure and moves focus to the field.
  await page.goto('/student')
  const more = page.getByText('More filters')
  await tabTo(page, more)
  await page.keyboard.press('Enter')
  const org = page.getByLabel('Organization ID')
  await page.keyboard.press('Tab')
  await expect(org).toBeFocused()
  await page.keyboard.type('not-a-uuid')
  await page.keyboard.press('Enter')
  await expect(org).toBeFocused()
  await expect(org).toHaveAttribute('aria-invalid', 'true')
  expect(backend.unhandled).toEqual([])
})

test('a student saves a listing, revisits it from Saved and removes it by keyboard (#23)', async ({
  page,
}) => {
  const backend = await mockBackend(page, { roles: ['STUDENT'] })
  await page.goto('/student')
  await expect(page.getByText('Showing 3 opportunities.')).toBeVisible()

  // Save: Enter on the card's Save button; focus stays on the toggle, which now offers removal.
  const card = page.getByRole('article', { name: FEED[1].title })
  const save = card.getByRole('button', { name: 'Save' })
  await tabTo(page, save)
  await expectVisibleFocus(save)
  await page.keyboard.press('Enter')
  const remove = card.getByRole('button', { name: 'Remove from saved' })
  await expect(remove).toBeFocused()
  await expect(card.getByText(/^Saved\./)).toBeVisible()

  // Revisit: the sidebar link opens Saved, and the listing's details open from there.
  const nav = page.getByRole('navigation', { name: 'Student sections' })
  await tabTo(page, nav.getByRole('link', { name: 'Saved opportunities' }), 80)
  await page.keyboard.press('Enter')
  await expect(page).toHaveURL(/\/student\/saved$/)
  const saved = page.getByRole('article', { name: FEED[1].title })
  await expect(saved).toBeVisible()
  const details = saved.getByRole('button', { name: 'View details' })
  await tabTo(page, details)
  await page.keyboard.press('Enter')
  await expect(saved.getByRole('region', { name: 'Listing details' })).toBeVisible()

  // Remove: the card leaves the list and focus moves to the list heading, not the page top.
  await tabTo(page, saved.getByRole('button', { name: 'Remove from saved' }))
  await page.keyboard.press('Enter')
  await expect(page.getByText("You haven't saved any opportunities yet.")).toBeVisible()
  await expect(page.getByRole('heading', { level: 2, name: 'Your saved list' })).toBeFocused()
  expect(backend.unhandled).toEqual([])
})
