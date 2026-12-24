# Staging and production

How a change gets from a laptop to the live app without risking live data.

| | Local | Staging | Production |
|---|---|---|---|
| **What it's for** | Building | Trying a change on real hosting | The app people use |
| **Branch** | `feature/…` | `develop` | `main` |
| **Database** | Docker on your computer | Supabase project `carelink-staging` | Supabase project `carelink-production` |
| **App** | CareLink Local (`.local`) | CareLink Staging (`.staging`) | CareLink |
| **Data** | Demo seed | Made-up test data | Live data, never copied to the other two |
| **How it updates** | You run it | Automatically, on merge to `develop` | On merge to `main`, after you approve |
| **Where the app is** | Android Studio | Actions run → Artifacts | GitHub Releases |

The three apps have different ids, so they install side by side.

## What happens on a deployment

`.github/workflows/deploy.yml` runs the same steps for both environments, so staging is a rehearsal of production.

1. **Checks.** Build, lint, unit tests and database tests.
2. **Approval** (production only). Nothing runs, and no secret can be read, until you click *Approve*.
3. **Right target?** `check-target.sh` stops if the settings belong to different Supabase projects.
4. **Build and sign the app.** This comes before the database, so a broken build changes nothing.
5. **Back up, then rehearse.** The backup is restored into a throwaway database, row counts are compared, and the new migrations run on that copy. A migration that breaks on real rows fails here.
6. **Migrate** the real database.
7. **Smoke test.** The API is up, and strangers can't read anything.
8. **Publish** the app. If any step above fails, nobody gets the new version.

## Set it up

### 1. Merge the open pull requests

Merge them in order, using **Create a merge commit**. Deployments stay off until step 6.

### 2. Create the branch, environments and rules on GitHub

Look first, then apply:

```bash
scripts/setup-github.sh
```

```bash
scripts/setup-github.sh --apply
```

### 3. Create the Supabase project

At [supabase.com/dashboard](https://supabase.com/dashboard), create `carelink-staging` with a generated password using **letters and digits only** (symbols break the connection string). Save it in your password manager.

The free plan allows **two active projects across your whole account**; paused ones don't count.

Under **Database → Settings → SSL Configuration**, turn on **Enforce SSL on incoming connections**, so the server refuses unencrypted connections. The backup tool doesn't insist on encryption by itself.

Then set what isn't in the migrations, under **Authentication**:

- Minimum password length **8**, requiring **letters and digits**. The app enforces the same rule.
- **Confirm email**: off. Supabase's built-in mail only reaches members of your own Supabase team, so with it on nobody else could register. Before real people use production, set up custom SMTP and turn it on.

### 4. Create two keys, once

Keep both files, and their passwords, in your password manager. **Neither can be recovered.**

The backup key. Only the public half goes to GitHub, so GitHub can make backups but can't open them:

```bash
brew install age
```

```bash
age-keygen -o ~/carelink-backup-key.txt
```

The app signing key. Android only accepts an update signed with the same key:

```bash
"/Applications/Android Studio.app/Contents/jbr/Contents/Home/bin/keytool" -genkeypair -keystore ~/carelink-release.jks -alias carelink -keyalg RSA -keysize 4096 -validity 10000
```

### 5. Give GitHub the settings

Each command asks for its value, so nothing lands in your shell history. Values come from the Supabase project's **Connect** button and **Settings → API Keys**.

| Name | Value |
|---|---|
| `PROJECT_REF` | the 20 letters in the project's address |
| `SUPABASE_URL` | `https://<ref>.supabase.co` |
| `SUPABASE_PUBLISHABLE_KEY` | starts with `sb_publishable_`. Never the secret key |
| `BACKUP_PUBLIC_KEY` | starts with `age1` |
| `SUPABASE_DB_URL` (secret) | the **Session pooler** string, port 5432, with your password filled in |

```bash
for v in PROJECT_REF SUPABASE_URL SUPABASE_PUBLISHABLE_KEY BACKUP_PUBLIC_KEY; do gh variable set $v --env staging; done
```

```bash
gh secret set SUPABASE_DB_URL --env staging
```

```bash
gh secret set ANDROID_KEYSTORE_PASSWORD --env staging
```

```bash
base64 -i ~/carelink-release.jks | gh secret set ANDROID_KEYSTORE_BASE64 --env staging
```

### 6. Switch staging on

```bash
gh variable set DEPLOY_TO --body "staging"
```

```bash
gh workflow run deploy.yml --ref develop
```

Install the app from the run's **Artifacts** and register some test accounts. Everyone registers as a resident; make staff in the Supabase **SQL Editor**:

```sql
update public.profiles set role = 'CARE_COORDINATOR'  -- or SUPPORT_WORKER, SAFEGUARDING_REVIEWER
where id = (select id from auth.users where email = 'someone@example.com');
```

Never load `supabase/seed.sql` into a hosted project: its passwords are public.

### 7. Production, when staging has worked for a while

Repeat step 3 for `carelink-production` and step 5 with `--env production`. The nightly backup has its own environment, because it can't wait for an approval:

```bash
gh variable set BACKUP_PUBLIC_KEY --env production-backup
```

```bash
gh secret set SUPABASE_DB_URL --env production-backup
```

```bash
gh variable set DEPLOY_TO --body "staging production"
```

The next merge to `main` then waits for you under **Actions → Review deployments**.

## Everyday work

1. Branch from `develop`, build and test locally.
2. Open a pull request into `develop`. Merging it deploys to staging.
3. Try it in CareLink Staging.
4. Open a pull request from `develop` into `main`. Merge, approve, and it's live.

**Urgent fix:** branch from `main`, open the pull request into `main`, then merge `main` back into `develop`.

### Changing the database

Create a file with `supabase migration new <name>` and test it with `supabase db reset` and `supabase test db`.

- **Never edit a migration that has been merged.** Add another one. The pull request check enforces this.
- **Grant access explicitly.** A new table needs `enable row level security`, policies and a `grant`.
- **Keep the previous app working.** People update when they like, so old and new versions use the database together. Add first, move the app over, and remove the old column a release or more later.
- SQL that can destroy data needs a `-- destructive-ok: <why>` line.

## When something goes wrong

| What happened | What to do |
|---|---|
| Failed before *Migrate* | Nothing changed. Fix it and merge again. |
| Failed at *Migrate* | Each migration runs on its own, so earlier ones in the batch may have applied. Read the log, then add a corrected migration. |
| Failed at the smoke test | The database has changed but the new app isn't published. Fix it with a new migration. |
| The new app is broken | Revert the pull request on GitHub and merge the revert. It ships as a higher version, because Android won't install a lower one. **Don't revert a migration file**; undo it with a new migration. |
| Data was lost or damaged | Restore from a backup, below. |

Production migrations go forward only. An "undo" script tends to delete whatever was written since the release.

### Restore a backup

Restore into a **new** project, check it, then switch over. Never overwrite the damaged one: it may hold rows the backup doesn't.

1. Download the backup from its Actions run and open it:

   ```bash
   age -d -i ~/carelink-backup-key.txt backup.tar.gz.age | tar -xz
   ```

2. `backup/info.txt` names the commit and `backup/migrations.txt` lists the migrations the database had. Check that commit out and move any migration file that isn't on the list out of `supabase/migrations`.
3. Create the new project, set its Session pooler string as `NEW_DB_URL`, and load the schema, then the data:

   ```bash
   supabase db push --remote="$NEW_DB_URL"
   ```

   ```bash
   (echo "set session_replication_role = replica;"; cat backup/data.sql) | docker run --rm -i postgres:17 psql "$NEW_DB_URL" --single-transaction -v ON_ERROR_STOP=1
   ```

4. Compare with `backup/row-counts.txt`, point the GitHub settings at the new project, and deploy. Everyone has to install that version, since the server address is built into the app.

Practise this once on staging before you need it.

## Limits to know about

- **Backups** are nightly, plus one before each deployment, so up to a day of data can be lost. They're kept 30 and 90 days. Supabase's Pro plan adds its own daily backups.
- **Pausing:** Supabase pauses free projects after about a week of low activity. Resume from the dashboard; the data is kept.
- **Schedules:** GitHub turns off scheduled workflows after 60 days without repository activity. Re-enable the backup under **Actions**.
- **Authentication settings** are set by hand, so change them in both projects.
- **Uploaded files** aren't backed up. The app has none yet.
