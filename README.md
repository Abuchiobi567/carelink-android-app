# CareLink

[![Checks on main](https://github.com/Abuchiobi567/carelink-android-app/actions/workflows/deploy.yml/badge.svg?branch=main)](https://github.com/Abuchiobi567/carelink-android-app/actions/workflows/deploy.yml)
![Kotlin](https://img.shields.io/badge/Kotlin-2.4-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![Supabase](https://img.shields.io/badge/Supabase-Postgres%20%2B%20Auth-3FCF8E?logo=supabase&logoColor=white)
![Min SDK](https://img.shields.io/badge/minSdk-24-3DDC84?logo=android&logoColor=white)

**Welfare checks for the people you care about.** CareLink is an Android app that takes a welfare concern from the moment a family member raises it to the moment a safeguarding reviewer signs it off, with four roles, rules enforced on the server and a full audit trail.

<p align="center">
  <img src="docs/screenshots/walkthrough.gif" width="300" alt="Walkthrough: sign in, resident home, new request, request timeline, coordinator inbox, assigning a worker, a worker's visits, completing a visit, a safeguarding review, dark mode">
</p>

## How it works

A resident (or carer) asks for a welfare check. A **care coordinator** triages it and assigns a **support worker** with a deadline. The worker visits and records what they found. A **safeguarding reviewer** either verifies the outcome or escalates it, in which case the coordinator sends a worker back or closes the case and hands it to another service. The resident follows along the whole time, in plain words.

```mermaid
stateDiagram-v2
    direction LR
    [*] --> Draft
    Draft --> Submitted: resident submits
    Submitted --> UnderReview: coordinator starts review
    Submitted --> Assigned: coordinator assigns
    UnderReview --> Assigned: coordinator assigns
    Assigned --> VisitCompleted: worker records visit
    VisitCompleted --> Verified: reviewer verifies
    VisitCompleted --> Escalated: reviewer escalates
    Escalated --> Assigned: coordinator re-assigns
    Escalated --> Closed: coordinator closes
    Verified --> [*]
    Closed --> [*]
```

## Screenshots

| Resident | Request timeline | New request |
|---|---|---|
| <img src="docs/screenshots/resident-home.png" width="250" alt="Resident home with progress bars"> | <img src="docs/screenshots/request-detail.png" width="250" alt="Request detail with activity timeline"> | <img src="docs/screenshots/new-request.png" width="250" alt="New request form"> |

| Coordinator inbox | Assigning a worker | Audit log |
|---|---|---|
| <img src="docs/screenshots/coordinator-inbox.png" width="250" alt="Coordinator inbox with summary card and filters"> | <img src="docs/screenshots/assign.png" width="250" alt="Assign request form"> | <img src="docs/screenshots/audit-log.png" width="250" alt="Audit log"> |

| Team workload | Picking a worker | Updates for residents |
|---|---|---|
| <img src="docs/screenshots/team-workload.png" width="250" alt="Team workload: open, overdue and completed visits per support worker"> | <img src="docs/screenshots/worker-picker.png" width="250" alt="Worker picker listing the least busy worker first"> | <img src="docs/screenshots/updates.png" width="250" alt="Updates feed for residents, new items first"> |

| Worker's visits | Completing a visit | Safeguarding review |
|---|---|---|
| <img src="docs/screenshots/worker-visits.png" width="250" alt="Support worker visit list"> | <img src="docs/screenshots/complete-visit.png" width="250" alt="Complete visit form"> | <img src="docs/screenshots/review.png" width="250" alt="Safeguarding review"> |

| Dark mode | | |
|---|---|---|
| <img src="docs/screenshots/dark-home.png" width="250" alt="Resident home in dark mode"> | <img src="docs/screenshots/dark-inbox.png" width="250" alt="Coordinator inbox in dark mode"> | <img src="docs/screenshots/dark-account.png" width="250" alt="Account tab in dark mode"> |

## Architecture

```mermaid
flowchart LR
    subgraph Phone["Android app (Kotlin, Jetpack Compose)"]
        UI["Screens<br/>(Material 3)"] --> VM["ViewModels<br/>(StateFlow)"]
        VM --> Repo["CareLinkRepository"]
        Session["Encrypted session<br/>(Android Keystore)"]
    end
    subgraph Supabase
        Auth["Supabase Auth"]
        subgraph Postgres
            RLS["Row-level security<br/>per role"]
            RPC["transition_request()<br/>request_activity()<br/>worker_workload()"]
            Tables[("requests · visits ·<br/>reviews · audit_log")]
        end
    end
    Repo -- "sign in, refresh" --> Auth
    Auth -.-> Session
    Repo -- "reads" --> RLS --> Tables
    Repo -- "every status change" --> RPC --> Tables
```

### Design decisions

- **The server is the source of truth.** Every status change goes through one Postgres function, `transition_request()`. It checks the caller's role and ownership, then writes the new status, any visit or review row and the audit entry in a single transaction. The app's `RequestWorkflow.kt` mirrors the same rules, so it only offers buttons that will work.
- **Each role sees only what it may.** Row-level security filters every query. Residents never receive staff notes, which live in a separate `request_internal` table, and they see the outcome only as the message CareLink writes for them.
- **An append-only audit trail.** App users can't write to `audit_log` at all: rows are added only by the server's own functions. Triggers reject every update, delete and truncate, including ones run as the table owner. Draft edits are audited too. Someone with database admin rights could still disable the triggers, so in a real deployment that access would be kept to a few people and monitored.
- **A timeline without leaking names.** `request_activity()` gives the resident their request's history with "You" or a role ("A care coordinator"). Staff get names and details. The raw audit log stays staff-only.
- **Hardened on the phone.**
  - The Supabase session is stored AES-GCM encrypted with a Keystore key.
  - Android backups and device transfer are off.
  - Passwords live only in memory.
  - If your role changes on the server or your account is removed, you're signed out the next time you open the app.
- **Updates that respect privacy.** `my_updates()` gives residents one feed of what staff have done across all their requests, again showing roles instead of names. A badge counts what's new. What someone has read is stored on the server but can't be read through the API, so staff can't see whether a resident has looked.
- **Fair assignment.** `worker_workload()` gives coordinators every support worker's open, overdue, high-priority and recently completed visits in one query. It runs with the caller's row-level security and returns nothing to workers or residents. The Team tab suggests who's next in line, and the worker picker lists the least busy first.
- **Screen state in ViewModels.** Forms survive rotation, lists refresh when you come back to them and support pull-to-refresh, and the ViewModels with real logic (new request, assign, bulk assign, complete visit, safeguarding review, registration checks, team workload) are unit-tested against an in-memory fake.

## Tech stack

| Area | What's used |
|---|---|
| Language and UI | Kotlin 2.4, Jetpack Compose, Material 3, Navigation Compose |
| Architecture | ViewModel + StateFlow, a repository interface (`CareLinkData`) for testing |
| Backend | Supabase: Postgres, Auth, row-level security, PL/pgSQL functions |
| Client | supabase-kt 3.9 (Auth, PostgREST) on Ktor + OkHttp |
| Tests | JUnit + kotlinx-coroutines-test (53 unit tests), pgTAP (55 database tests) |
| Build and CI | Gradle 9.8 version catalog, AGP 9.5, GitHub Actions (build, lint, unit and database tests) |

## Run it locally

You need Android Studio (its bundled JDK is fine), Docker, and the [Supabase CLI](https://supabase.com/docs/guides/local-development).

1. Start the backend. This applies `supabase/migrations` and loads the demo data from `supabase/seed.sql`:

   ```bash
   supabase start
   ```

2. Point the app at it in `local.properties` (git-ignored), using the publishable key that `supabase start` prints. `10.0.2.2` is your computer as seen from the Android emulator.

   ```properties
   supabase.url=http://10.0.2.2:55321
   supabase.publishableKey=sb_publishable_...
   ```

3. Build and run from Android Studio, or:

   ```bash
   ./gradlew installLocalDebug
   ```

If Gradle can't find a JDK, use Android Studio's, for example on macOS:

```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
```

This project's local Supabase uses ports 553xx, so it can run beside other local Supabase projects. Only the publishable key ever goes in the app, never the secret or service-role key.

### Demo accounts

All use the password `password123`. They're for the local stack only; the seed is never loaded into a hosted project.

| Role | Email |
|---|---|
| Resident | resident@carelink.test |
| Care coordinator | coordinator@carelink.test |
| Support worker | worker@carelink.test |
| Safeguarding reviewer | reviewer@carelink.test |

### Tests

```bash
./gradlew testLocalDebugUnitTest lintLocalDebug   # workflow, ViewModels, presentation
supabase test db                                  # roles, row-level security, audit trail
```

## Environments and releases

Local, staging and production each have their own database, settings and app. `develop` deploys to staging; `main` deploys to production after a manual approval. Every deployment takes an encrypted backup, proves it restores, and tries the new migrations on that copy before touching the real database. The pipeline is in the repository but not switched on: no hosted environment exists yet. Setup, daily use and recovery are in [docs/environments.md](docs/environments.md).

## Project layout

```text
app/src/main/java/com/example/carelink/
  data/        repository interface, Supabase repository, auth, encrypted session
  domain/      RequestWorkflow: who may do what, in which status
  nav/         navigation graph and per-role bottom bar
  ui/          screens by role (resident, coordinator, worker, reviewer, shared),
               shared components and the theme
supabase/
  migrations/  schema, row-level security, workflow, activity and workload functions
  tests/       pgTAP database tests
  seed.sql     demo users and requests (local only)
scripts/       deployment safety checks: target, migrations, backup, smoke test
```

## Roadmap

- Photos or a signature when a visit is completed
- Search across requests

## Copyright

© 2026 [Abuchiobi567](https://github.com/Abuchiobi567). All rights reserved.

This is a portfolio project. You're welcome to read the code, but please ask before reusing any of it. Files that carry their own licence, such as the Gradle wrapper (Apache 2.0), stay under that licence.
