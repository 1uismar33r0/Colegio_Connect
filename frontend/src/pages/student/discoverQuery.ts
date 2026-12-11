import { isUuid } from '../../api/ids'
import { OPPORTUNITY_CATEGORIES, SOURCE_LABELS } from '../../api/listingOptions'
import type { StudentFeedFilters } from '../../api/roleData'

// Discover filters and page live in the URL (#22), so Back, Forward, reload and shared links
// restore the same results. Hand-edited values the backend would reject (an unknown category,
// a partial ID, a malformed date) are dropped here instead of turning the whole page into a 400.

export type DiscoverQuery = { filters: StudentFeedFilters; page: number }

export const FILTER_NAMES = [
  'keyword',
  'category',
  'sourceLabel',
  'deadlineOnOrBefore',
  'organizationId',
] as const satisfies readonly (keyof StudentFeedFilters)[]

const CATEGORY_VALUES = new Set<string>(OPPORTUNITY_CATEGORIES.map((c) => c.value))
const SOURCE_VALUES = new Set<string>(SOURCE_LABELS.map((s) => s.value))
/** Same bounds as the backend: page 0–10000, keyword 1–100 characters. */
const MAX_PAGE = 10_000
const MAX_KEYWORD = 100

function isIsoDate(value: string) {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) return false
  const date = new Date(`${value}T00:00:00Z`)
  return !Number.isNaN(date.getTime()) && date.toISOString().startsWith(value)
}

const valid: Record<(typeof FILTER_NAMES)[number], (value: string) => boolean> = {
  keyword: (v) => v.length <= MAX_KEYWORD,
  category: (v) => CATEGORY_VALUES.has(v),
  sourceLabel: (v) => SOURCE_VALUES.has(v),
  deadlineOnOrBefore: isIsoDate,
  organizationId: isUuid,
}

export function readDiscoverQuery(params: URLSearchParams): DiscoverQuery {
  const filters: StudentFeedFilters = {}
  for (const name of FILTER_NAMES) {
    const raw = params.get(name)?.trim()
    const value = name === 'organizationId' ? raw?.toLowerCase() : raw
    if (value && valid[name](value)) filters[name] = value
  }
  const page = Number(params.get('page'))
  return {
    filters,
    page: Number.isInteger(page) && page > 0 && page <= MAX_PAGE ? page : 0,
  }
}

/** Only set filters and a non-zero page are written, so the default view keeps a clean URL. */
export function writeDiscoverQuery({ filters, page }: DiscoverQuery): URLSearchParams {
  const params = new URLSearchParams()
  for (const name of FILTER_NAMES) {
    const value = filters[name]
    if (value) params.set(name, value)
  }
  if (page > 0) params.set('page', String(page))
  return params
}
