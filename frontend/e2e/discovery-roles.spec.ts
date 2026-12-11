import { expect, test } from '@playwright/test'
import { FEED, mockBackend } from './mockBackend'

test('student and moderator share filtered listing details and browser history', async ({
  browser,
}) => {
  const url = '/student?keyword=software&category=INTERNSHIP'
  const sharedDetails: string[][] = []
  for (const role of ['STUDENT', 'MODERATOR'] as const) {
    const context = await browser.newContext()
    try {
      const page = await context.newPage()
      await mockBackend(page, { roles: [role] })
      const personal: string[] = []
      page.on('request', (req) => {
        const path = new URL(req.url()).pathname
        if (path === '/api/me/activity' || path.startsWith('/api/student/')) personal.push(path)
      })
      await page.goto(url)
      const card = page.getByRole('article', { name: FEED[1].title })
      await card.getByRole('button', { name: 'View details' }).click()
      const detail = card.getByRole('region', { name: 'Listing details' })
      await expect(detail.getByRole('heading')).toHaveText(FEED[1].title)
      sharedDetails.push(await detail.locator(':scope > h4, :scope > p').allTextContents())
      if (role === 'STUDENT') {
        await expect(detail.getByRole('button', { name: 'Apply', exact: true })).toBeVisible()
        await page.getByRole('link', { name: 'View my responses' }).click()
      } else {
        await expect(detail.getByRole('button', { name: 'Apply', exact: true })).toHaveCount(0)
        await page.getByRole('link', { name: 'Open moderation queue' }).click()
        await expect(page).toHaveURL(/\/moderation$/)
      }
      await page.goBack()
      await expect(page).toHaveURL(new RegExp('/student\\?keyword=software&category=INTERNSHIP$'))
      await expect(page.getByLabel('Keyword')).toHaveValue('software')
      await expect(page.getByLabel('Category')).toHaveValue('INTERNSHIP')
      await expect(card).toBeVisible()
      if (role === 'MODERATOR') expect(personal).toEqual([])
    } finally {
      await context.close()
    }
  }
  expect(sharedDetails[0]).toEqual(sharedDetails[1])
})
