# CareLink – Welfare Check Coordination App

An Android app that coordinates welfare check visits between residents, care coordinators, support workers and safeguarding reviewers. Built in Kotlin with Jetpack Compose as a university module project.

## What it does

- **Residents** submit welfare requests and follow their progress on a status timeline.
- **Care coordinators** review an inbox of incoming requests and assign them to support workers, with deadlines.
- **Support workers** see their assigned visits and record each visit's outcome.
- **Safeguarding reviewers** work through a review queue and sign off completed visits.
- Every action is written to an **audit log**. Residents get a local **notification** when they submit a request; notifications for other status changes are not built yet.

## Technical highlights

- **Kotlin + Jetpack Compose** (Material 3) with Navigation Compose
- **Supabase backend**: Postgres for requests, visits, reviews and the audit log, plus Supabase Auth for sign-in
- **Access enforced on the server**: row-level security per role, so each user only receives the rows they may see
- **One workflow, two places**: `RequestWorkflow.kt` and the `transition_request()` database function define the same status changes; every action runs as a single server transaction and writes its own audit entry
- **Tested**: unit tests for the workflow and database tests for the access rules (`supabase test db`)

## Run it

Requirements:

- A current Android Studio. Its bundled JDK works; any JDK 17 or newer does too.
- Android SDK platform 37. Android Studio's SDK Manager installs it; Gradle also downloads it on first build if the SDK licences are accepted.

Toolchain: Gradle 9.8.2 (via the wrapper), Android Gradle Plugin 9.5, Kotlin 2.4. All library versions live in `gradle/libs.versions.toml`.

```bash
./gradlew assembleDebug
```

On Windows use `gradlew.bat assembleDebug`. Or open the folder in Android Studio and press **Run**.

If Gradle can't find a JDK, point `JAVA_HOME` at Android Studio's bundled one, for example on macOS:

```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
```

Every push and pull request runs `.github/workflows/build.yml`, which builds the debug APK, runs lint and unit tests, uploads the APK as a build artifact, and runs the database tests.

## Supabase

All data and sign-in live in [Supabase](https://supabase.com); the app keeps nothing but its session on the device. Name the project in `local.properties` (git-ignored). Without it, the app shows a setup message instead of starting.

```properties
supabase.url=https://<your-project>.supabase.co
supabase.publishableKey=sb_publishable_...
```

Only the publishable (anon) key goes in the app, never the secret or service-role key.

To run everything locally instead, start Docker and the [Supabase CLI](https://supabase.com/docs/guides/local-development) stack, which applies `supabase/migrations` and loads the demo data from `supabase/seed.sql`:

```bash
supabase start
```

Then point the emulator at it (`10.0.2.2` is your computer, as seen from the emulator), using the publishable key that `supabase start` prints:

```properties
supabase.url=http://10.0.2.2:55321
supabase.publishableKey=<publishable key from supabase start>
```

This project's local stack uses ports 553xx so it can run beside other local Supabase projects. Run the database tests with `supabase test db`.

## Demo accounts

The local stack loads these from `supabase/seed.sql`. Every demo account uses the password `password123` (local development only; never load the seed into a hosted project).

| Role | Email |
|---|---|
| Care Coordinator | coordinator@carelink.test |
| Support Worker | worker@carelink.test |
| Safeguarding Reviewer | reviewer@carelink.test |
| Resident | resident@carelink.test |

Each role only sees what the server allows it to: residents see their own requests and a message from CareLink, never staff notes; workers see their assigned visits; coordinators and reviewers see every submitted request and the audit log.
