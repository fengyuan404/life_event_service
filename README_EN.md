English | [简体中文](README.md)

# Life Event Service Management System

[![CI](https://github.com/fengyuan404/life_event_service/actions/workflows/verify.yml/badge.svg?branch=main)](https://github.com/fengyuan404/life_event_service/actions/workflows/verify.yml)
[![tests](https://img.shields.io/endpoint?url=https%3A%2F%2Fraw.githubusercontent.com%2Ffengyuan404%2Flife_event_service%2Fbadges%2Ftests.json&style=flat-square)](https://github.com/fengyuan404/life_event_service/actions/workflows/verify.yml)
![Java 17](https://img.shields.io/badge/Java-17-f89820?style=flat-square&logo=openjdk&logoColor=white)
![Spring Boot 3.3](https://img.shields.io/badge/Spring%20Boot-3.3-6DB33F?style=flat-square&logo=springboot&logoColor=white)
![Vue 3.5](https://img.shields.io/badge/Vue-3.5-42B883?style=flat-square&logo=vuedotjs&logoColor=white)
![MySQL 8](https://img.shields.io/badge/MySQL-8.0-4479A1?style=flat-square&logo=mysql&logoColor=white)
[![License: MIT](https://img.shields.io/badge/License-MIT-f5b32b?style=flat-square)](LICENSE)

> A back-office console that treats each grave plot as the unit of management, tying together family and
> deceased records, burial leases, payment registration, and memorial-visit bookings.

**Back-office system for funeral and memorial service providers** — a full-stack project with a separated
frontend and backend (Vue 3 + Element Plus ｜ Spring Boot 3 + MyBatis-Plus + MySQL 8). It covers the whole
chain from resource registration through service handling, billing, and follow-up, with role-based access for
administrator / receptionist / finance.

## Why this project

China has a large elderly population and a fast-aging demographic (the *14th Five-Year Plan for National
Causes of Aging and the Elderly Care Service System*). As the age structure shifts, demand from elderly people
and their families extends from long-term care to hospice and end-of-life affairs, opening a new supply
direction at the end of the service chain. Funeral and memorial services are the part with the finest
management granularity and the most explicit compliance requirements: plot occupancy, lease terms, payment
receipts, and visit schedules. If any one of them lacks system support, accounting accuracy and service
traceability suffer directly.

This project moves that work into a system: **graves are treated as constrained resources, leases and payments
as auditable accounts, and memorial bookings as stateful service vouchers** — all governed by a single
permission model and validation rule set.

Industry and policy references:

- [State Council, *14th Five-Year Plan for National Causes of Aging and the Elderly Care Service System*
  (Guofa [2021] No. 35)](https://www.gov.cn/zhengce/content/2022-02/21/content_5674844.htm)
- [General Office of the State Council, *Opinions on Developing the Silver Economy and Improving the
  Well-being of the Elderly* (Guobanfa [2024] No. 1)](https://www.gov.cn/zhengce/zhengceku/202401/content_6926088.htm)
- [*Regulations on the Administration of Funerals and Interments* (State Council Decree No. 824, promulgated
  12 Dec 2025, effective 30 Mar 2026)](https://www.gov.cn/gongbao/2026/issue_12506/202601/content_7055203.html);
  funeral services are administered by civil affairs authorities

## Features

**Family and deceased records**

- Create, search, edit, and paginate family records; each family links to deceased records for a
  family-level archive view
- Deceased records carry epitaph, burial specification, and relationship details, searchable by name,
  family, or ID number
- Families that already have deceased records cannot be physically deleted, so historical data stays intact

**Sections and plots**

- Two-level resource registration (section → plot) with four plot states: available / leased / expired /
  under maintenance
- Real-time pool of available plots, so a lease can select a plot by section, code, or price

**Leases and payments**

- Create lease orders against family, deceased, plot, and handling staff; plot status follows the order
  automatically
- Expiry reminders filter effective orders due or overdue within a 90-day threshold
- Payment registration links to a lease order with a unique invoice number; totals by payment type and method
  feed the monthly revenue trend on the dashboard

**Memorial bookings**

- Booking, on-site check-in, and cancellation as a three-state flow; illegal transitions are rejected
  (a checked-in booking cannot be checked in again or cancelled)

**Dashboard and permissions**

- Dashboard: family count, deceased count, available plots, effective leases, monthly income, pending
  bookings, and a monthly revenue chart
- Three roles: administrator (everything), receptionist (business and archives, read-only resources), finance
  (billing and revenue, read-only leases)

## Tech stack

| Layer | Choice |
| --- | --- |
| Frontend | Vue 3.5 · Vite 6 · Element Plus · Pinia · Vue Router · Axios · ECharts |
| Backend | Java 17 · Spring Boot 3.3 · MyBatis-Plus 3.5 · Lombok · Maven |
| Database | MySQL 8.0 (foreign keys, CHECK constraints, generated columns and unique indexes; views encode available-resource, expiry-reminder, and monthly-revenue definitions) |
| Quality | JUnit 5 + MockMvc (integration) · Vitest (unit) · test / build gates · GitHub Actions as remote review |
| Delivery | Spring Boot executable jar + frontend static bundle; Vite proxy for local development |

## Engineering design

- **Contract first**: a single response envelope `{code, message, data}`, with error codes mapped strictly to
  HTTP statuses (400/401/403/404/405/500); list endpoints consistently accept `keyword` + `page` + `size`.
  The contract is asserted by tests, not remembered by people
- **Centralized authorization**: the access matrix for three roles across every endpoint is decided in one
  interceptor, and the frontend menu and route guards derive from the same role table, so the two sides cannot
  disagree. Any permission change must come with a negative (unauthorized) case
- **Converged error handling**: business exceptions, data-constraint violations, request parsing failures, and
  routing/method errors each map to a definite status code; 500 responses are logged but never leak stack traces
  or database details, and the response body is covered by assertions
- **Regressable**: backend integration tests are black-box (HTTP in, response and persisted state out), run
  against a separate test database, roll back per test case, and do not rely on seed data; frontend tests cover
  login-state persistence and route guards
- **Gates before merge**: local test and build must be green before merging; CI is remote review only. Manual
  spot checks are needed only for interface changes — API behavior is the tests' job
- **Controlled versions**: the semantic version has a single source in the backend build file; the release
  script syncs the frontend version and creates an annotated tag; `GET /api/version` lets a running instance
  state its own version
- **Decisions and changes on record**: significant choices go into ADRs (such as the versioning and release
  policy), version differences go into CHANGELOG, and commit messages are validated by an in-repo hook
- **Single source of schema**: `db/schema.sql` is the only source of the database structure, shared by
  deployment and integration tests (the test database is rebuilt from it, and each case creates its own data and
  rolls back); the schema carries a version marker, and changes must update the version and the CHANGELOG

## Getting started

Prerequisites: JDK 17+, Maven 3.6+, Node.js 18+, MySQL 8.0.

```bash
# 1. Initialize the database (schema + a minimal initial account)
mysql -u root -p -e "CREATE DATABASE IF NOT EXISTS life_event_service DEFAULT CHARACTER SET utf8mb4 DEFAULT COLLATE utf8mb4_0900_ai_ci;"
mysql -u root -p life_event_service < backend/src/main/resources/db/schema.sql
mysql -u root -p life_event_service < backend/src/main/resources/db/seed-minimal.sql

# 2. Backend: http://localhost:8080
cd backend && mvn spring-boot:run

# 3. Frontend: http://localhost:5173
cd frontend && npm install && npm run dev

# 4. Gates
cd backend && mvn test
cd frontend && npm test && npm run build
```

After initialization the database contains only the table structure and one administrator account whose
password is a placeholder in `seed-minimal.sql` — **change it before use**. Business data is empty; sign in and
enter it in the order: sections → plots → families → deceased → leases → payments.

The database connection defaults to `root` / `123456`; override it with the `DB_USERNAME` and `DB_PASSWORD`
environment variables, or edit `backend/src/main/resources/application.yml`. In development the frontend proxies
`/api` to the backend on port 8080.

## Documentation

- [CHANGELOG.md](CHANGELOG.md) — release history
- [docs/adr/0001-版本控制与发布策略.md](docs/adr/0001-版本控制与发布策略.md) — versioning and release decisions
  (Chinese)

## License

[MIT](LICENSE)
