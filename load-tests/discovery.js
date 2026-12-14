import http from 'k6/http'
import exec from 'k6/execution'
import crypto from 'k6/crypto'
import { fail, sleep } from 'k6'
import { Counter, Rate, Trend } from 'k6/metrics'

const base = 'http://api:8080'
const feed = base + '/api/listings/feed'
const latency = new Trend('discovery_ms', true)
const failures = new Rate('discovery_errors')
const requests = new Counter('discovery_requests')
const serverErrors = new Counter('discovery_5xx')
const counts = {
  feed: new Counter('feed_requests'), search: new Counter('search_requests'),
  filter: new Counter('filter_requests'), page: new Counter('page_requests'),
}
const warmupSeconds = 30
const measuredSeconds = 120
export const options = {
  scenarios: { discovery: { executor: 'constant-vus', vus: 25, duration: '150s', gracefulStop: '10s' } },
  thresholds: { discovery_ms: ['p(95)<2000'], discovery_errors: ['rate<0.01'], discovery_requests: ['count>0'] },
  summaryTrendStats: ['med','p(95)','p(99)'],
}

export function setup() {
  const anonymous = http.get(feed, { responseCallback: http.expectedStatuses(401) })
  if (anonymous.status !== 401) fail('Anonymous preflight expected 401')
  const sessions = []
  const jar = http.cookieJar()
  for (let n = 1; n <= 25; n++) {
    jar.clear(base)
    const csrf = http.get(base + '/api/auth/csrf')
    if (csrf.status !== 204 || !csrf.cookies['XSRF-TOKEN']) fail('CSRF bootstrap failed')
    const login = http.post(base + '/api/auth/login', JSON.stringify({
      email: 'fixture' + (100 + n) + '@example.invalid', password: __ENV.FIXTURE_PASSWORD,
    }), { headers: { 'Content-Type': 'application/json', 'X-XSRF-TOKEN': csrf.cookies['XSRF-TOKEN'][0].value } })
    if (login.status !== 200 || !login.cookies.JSESSIONID || http.get(base + '/api/auth/me').status !== 200) {
      fail('Verified fixture login failed for VU ' + n)
    }
    sessions.push(login.cookies.JSESSIONID[0].value)
  }
  console.log('WORKLOAD_READY')
  return sessions
}

const topics = ['Coastal','Robotics','Energy','Materials','Ecology','Software','Design']
const categories = ['JOB','INTERNSHIP','COOP','RESEARCH_POSITION','RESEARCH_PARTICIPATION','CAPSTONE']
export default function (sessions) {
  const index = exec.vu.iterationInScenario + exec.vu.idInTest - 1
  const slot = index % 10
  let path = '?size=20'
  let operation = 'feed'
  let matches = () => true
  if (slot >= 4 && slot < 7) {
    operation = 'search'
    const topic = topics[index % topics.length]
    path += '&keyword=' + topic
    matches = row => row.title.startsWith(topic + ' ')
  } else if (slot >= 7 && slot < 9) {
    operation = 'filter'
    const turn = Math.floor(index / 10)
    switch ((turn + slot) % 4) {
      case 0: {
        const category = (Math.floor(turn / 4) + slot) % categories.length
        const labels = ['Job','Internship','Co-op','Research position','Research participation','Capstone sponsorship']
        path += '&category=' + categories[category]
        matches = row => row.type === labels[category]
        break
      }
      case 1: {
        const source = ['Verified UPRM institution','Approved external company','Verified student project'][turn % 3]
        path += '&sourceLabel=' + encodeURIComponent(source)
        matches = row => row.sourceLabel === source
        break
      }
      case 2: {
        const org = 1 + (turn % 50)
        const id = crypto.md5('org:' + org, 'hex').replace(/^(.{8})(.{4})(.{4})(.{4})(.{12})$/, '$1-$2-$3-$4-$5')
        path += '&organizationId=' + id
        matches = row => row.source === 'Synthetic partner ' + org
        break
      }
      case 3: {
        const date = new Date(exec.scenario.startTime + 45 * 86400000).toISOString().slice(0,10)
        path += '&deadlineOnOrBefore=' + date
        const exclusiveEnd = Date.parse(date + 'T00:00:00-04:00') + 86400000
        matches = row => Date.parse(row.deadline) < exclusiveEnd
      }
    }
  } else if (slot === 9) {
    operation = 'page'
    path += '&page=' + (1 + (Math.floor(index / 10) % 40))
  }
  const measured = Date.now() - exec.scenario.startTime >= warmupSeconds * 1000
  const response = http.get(feed + path, {cookies: {JSESSIONID: sessions[exec.vu.idInTest - 1]}, tags: {name: operation}})
  let valid = false
  if (response.status === 200) {
    try {
      const rows = response.json()
      valid = Array.isArray(rows) && rows.length > 0 && rows.length <= 20 &&
        (operation === 'filter' || rows.length === 20) &&
        rows.every(row => row.id && row.title && row.sourceLabel && matches(row))
    } catch (_) { /* Invalid JSON counts as an application failure. */ }
  }
  if (measured) {
    latency.add(response.timings.duration)
    failures.add(!valid)
    serverErrors.add(response.status >= 500 ? 1 : 0)
    requests.add(1)
    counts[operation].add(1)
  }
  sleep(0.25)
}

export function handleSummary(data) {
  const metrics = data.metrics
  if (!metrics.discovery_ms || !metrics.discovery_requests) return {stdout: 'No measured discovery requests\n'}
  const count = metrics.discovery_requests.values.count
  return {stdout: 'DISCOVERY_RESULT ' + JSON.stringify({
    vus:25, warmupSeconds, measuredSeconds, requests:count, requestsPerSecond:count/measuredSeconds,
    operations:Object.fromEntries(Object.keys(counts).map(op => [op, metrics[op + '_requests'].values.count])),
    runDurationSeconds:data.state.testRunDurationMs / 1000,
    milliseconds:metrics.discovery_ms.values, errorRate:metrics.discovery_errors.values.rate,
    errors:metrics.discovery_errors.values.passes, serverErrors:metrics.discovery_5xx.values.count,
    anonymousPreflightStatus:401,
  }) + '\n'}
}
