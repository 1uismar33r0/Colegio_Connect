# Discovery performance · December 11, 2026

At workload revision `34918a4aca102707f66211c3313b51fbbf500dc3`, 25 authenticated virtual users completed **11,762 measured discovery requests** against a disposable local backend. The combined **p95 was 6.498 ms**, and **0/11,762 requests failed**. This sample met the proposal's local workload targets for I3 (p95 below 2,000 ms and errors below 1%). Sprint-to-sprint and deployment-environment evidence remain open. [Full result and resource samples](2026-12-11-discovery.json)

## Workload and latency

The application matches main `ee34ea5feb15210dac0ca6d394163e4b6dd7d0b1`. The run started at 23:30:18 in Bolivia (03:30:18 UTC, December 12). k6 reported 152.385 seconds total. The scenario scheduled 30 seconds of warm-up followed by 120 seconds of measurement, with 25 concurrent session holders and 250 ms of think time per request. The throughput figure is specific to that closed-loop pacing.

| Measured requests | Feed | Keyword search | Filters | Pagination |
| ---: | ---: | ---: | ---: | ---: |
| 11,762 | 4,708 | 3,527 | 2,352 | 1,175 |

| p50 | p95 | p99 | Throughput | Application errors | HTTP 5xx |
| ---: | ---: | ---: | ---: | ---: | ---: |
| 4.060 ms | 6.498 ms | 8.076 ms | 98.017 requests/s | 0 (0.00%) | 0 |

Each VU used a distinct verified synthetic account. CSRF bootstrap, login, authenticated session confirmation and the expected anonymous 401 ran before measurement. The measured positive requests checked status and result shape, with additional semantic checks for searches and category, source, organization and deadline filters. Unexpected authorization denials count as errors in the positive workload.

## Environment and integrity

Windows, Docker Desktop engine 29.5.2, 16 logical CPUs and 16,337,010,688 bytes of engine memory. Spring ran on Temurin 25, PostgreSQL 18.6 used tmpfs storage, and k6 1.4.2 used the same internal Docker network. The raw record includes the exact image IDs. One CPU each was available to the API and database. Measurements reflect same-host networking, a warm cache, synthetic data and memory-backed storage.

| Service | Memory limit | Mean CPU | Peak sampled CPU | Mean memory | Peak sampled memory |
| --- | ---: | ---: | ---: | ---: | ---: |
| API | 768 MiB | 12.52% | 37.58% | 301.04 MiB | 309.1 MiB |
| PostgreSQL | 512 MiB | 31.80% | 38.18% | 149.65 MiB | 151.8 MiB |

These are arithmetic means and observed maxima of 25 Docker stats samples per service between seconds 30 and 150 after readiness of the k6 sessions. Sampling reported no errors. The raw series also includes warm-up.

The seed created **5,000 listings, 1,000 users, 50 organizations and 25 teams**. Of 3,266 published listings, 3,099 were discoverable and 167 had expired. The eligibility check found zero mismatched publishers. There were 2,250 institutional listings, 2,250 company listings and 500 team projects. All six categories and all seven listing states were populated. A separate fresh database with the same UTC anchor reproduced the counts and listing digest `43494afa529b41f3d328c03d2a752399`. A second seed attempt in the populated database was refused by the guard.

## Reproduction and earlier run

With Java 25 selected, run `python load-tests/run.py` from the repository root. For the recorded fixture alone, run `python load-tests/run.py --seed-only --anchor 2026-12-12`. The runner builds from the checkout and disposes of its stack. The [workload instructions](../../load-tests/README.md) describe the session contract, isolation and manual Actions workflow. Both measured runs and the independent seed check exited successfully. No hosted application received benchmark traffic.

The first setup at `7446b7e` waited on a general health check that included SMTP. Discovery needs the API and database, so the workload uses Spring readiness with the database contributor. At `ea66099df7e0eb08d4ed8d24905b4eff1846ab93`, the initial category-filter workload measured 11,761 requests, p95 6.617 ms and zero errors. The final run expanded filter variety and checked returned values. Its results are reported separately. [Initial raw result](2026-12-11-discovery-initial.json)

The [hosted regression run](https://github.com/1uismar33r0/Colegio_Connect/actions/runs/48925457977) passed Backend, Frontend, Container and CI Gate on the exact workload revision, including 282 backend tests, 212 frontend unit tests and the Chromium suite. The manual benchmark workflow awaits registration on the default branch. #25/#66 remains open for human review and integration.
