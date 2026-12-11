import { describe, expect, it } from 'vitest'
import { readDiscoverQuery, writeDiscoverQuery } from './discoverQuery'

const ORG = '0190bbbb-0000-7000-8000-000000000001'
const read = (search: string) => readDiscoverQuery(new URLSearchParams(search))

describe('discover URL query', () => {
  it('reads every approved filter and the page', () => {
    expect(
      read(
        `keyword=+software+&category=INTERNSHIP&sourceLabel=APPROVED_EXTERNAL_COMPANY` +
          `&deadlineOnOrBefore=2026-11-30&organizationId=${ORG.toUpperCase()}&page=2`,
      ),
    ).toEqual({
      filters: {
        keyword: 'software',
        category: 'INTERNSHIP',
        sourceLabel: 'APPROVED_EXTERNAL_COMPANY',
        deadlineOnOrBefore: '2026-11-30',
        organizationId: ORG,
      },
      page: 2,
    })
  })

  it('drops values the backend would reject instead of failing the page', () => {
    expect(
      read(
        'category=Event&sourceLabel=unknown&deadlineOnOrBefore=2026-02-30' +
          `&organizationId=0190bbbb&keyword=${'x'.repeat(101)}&field=Computing&page=-1`,
      ),
    ).toEqual({ filters: {}, page: 0 })
    for (const page of ['1.5', 'abc', '10001', '']) expect(read(`page=${page}`).page).toBe(0)
  })

  it('writes only set filters and a non-zero page, and round-trips', () => {
    expect(writeDiscoverQuery({ filters: {}, page: 0 }).toString()).toBe('')
    const query = { filters: { keyword: 'data lab', category: 'JOB' }, page: 3 }
    const written = writeDiscoverQuery(query)
    expect(written.toString()).toBe('keyword=data+lab&category=JOB&page=3')
    expect(readDiscoverQuery(written)).toEqual(query)
  })
})
