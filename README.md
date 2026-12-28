# Mukuyu Independent (Android)

School-related but **independent** Android app. It is **NOT linked to the
Mukuyu website or database** — all records live in a local Room/SQLite
database on the phone and work fully offline. Internet is used only to
check GitHub Releases for app updates.

Package: `com.mukuyujuniorschool.independent` (different from the portal
app, so both can be installed side by side). Java/XML, minSdk 23
(Android 6+), Mukuyu maroon/gold branding. Starts empty — add your own
real learners; there is no sample data.

## Modules
- **Dashboard** — counts + quick actions
- **Learners / Staff** — add, edit, delete (name, admission no, grade,
  stream, guardian, phone / role, subject, phone)
- **Marks** — score out of 100 per learner/subject/term/year
- **Analysis** — learner ranking by total, subject means, school mean.
  Grading EE1 ≥90, EE2 ≥75, ME1 ≥58, ME2 ≥41, AE1 ≥31, AE2 ≥21,
  BE1 ≥11, BE2 below. Missing marks are excluded, never counted as 0.
- **Report Cards** — view, save PDF, print (Android print), share
- **Timetable** — lessons by day/time/grade/subject/teacher
- **Documents** — import files into app storage, open/share, delete
- **Settings** — school name, motto, year; JSON backup export/import;
  manual update check

## Install
1. Open the latest release: https://github.com/ian-tech1/mukuyu-independent-android/releases
2. Download `Mukuyu-Independent.apk` on the phone and tap it.
3. Allow "Install unknown apps" for your browser/files app if asked.

## Auto-update
Every push to `main` runs GitHub Actions: unit tests → release APK
(version `1.0.<run number>`) → published as a GitHub Release.
The installed app checks Releases (once a day, or Settings → Check for
update), downloads the new APK and opens the installer. Installing over
the old app **keeps all data** (same package + same signing key).

### Signing secrets (required once, for install-over updates)
Add in repo Settings → Secrets and variables → Actions:
`ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`,
`ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`.
Without them CI falls back to a debug key: first install works, but a
later APK signed with a different key cannot update it keeping data.
Never commit the keystore or passwords.

## Backup
Settings → Export backup saves one JSON with learners, staff, marks,
timetable and settings. Import restores it (learner ids remapped).
Document files themselves are not inside the JSON.

## Build locally
`./gradlew testReleaseUnitTest assembleRelease` (JDK 17, Android SDK 35).

## Teacher sync (share between teachers)
Other teachers install the same APK, create an account, and join the
school with an invite code. Learners, staff, marks and timetable sync
phone-to-phone through a **dedicated free Supabase project for this app
only** (not the Mukuyu website database). Report cards/analysis are
computed on-device from learners+marks, so they stay in sync too.
Offline-first: everything works with no internet; sync runs automatically
when connectivity returns, or Settings → Sync now. Conflicts resolve
last-write-wins (updatedAt, then deviceId); deletions sync as tombstones.
Roles: school creator = admin, joiners = teacher (RLS: members only).

### One-time backend setup (admin, ~10 min, free)
1. supabase.com → New project (free) e.g. `mukuyu-independent`
   (use a NEW project; do not reuse the website database).
2. SQL Editor → paste `supabase/schema.sql` → Run.
3. Authentication → Providers → Email: enable. For easiest teacher
   signup, turn OFF "Confirm email" (or teachers confirm via email link).
4. Project Settings → API: copy Project URL + anon (publishable) key.
   NEVER use/commit the service_role key.
5. GitHub repo → Settings → Secrets and variables → Actions: add
   `SUPABASE_URL` and `SUPABASE_ANON_KEY`. Push any commit to `main`:
   CI builds a new release and the app auto-updates with sync enabled.
6. Admin opens app → Settings → Create teacher account → Sign in →
   Create school → share the invite code with teachers.
7. Each teacher: install APK → Settings → Create account → Sign in →
   Join school with invite code → Sync now.
Without steps 1–5 the app still works fully offline/local; sync section
in Settings explains it is not configured. Verify with two teacher
accounts/phones before relying on it with real records.

## v2 website-parity UI (2026-12-28)
Drawer in website order: Overview, Textbooks, Learners, Enter marks, Timetable,
School Services, Documents, Parents Feedback, Notifications, Newsletters,
Analysis, Report cards, Mark lists, Students progress, Staff, Mail log,
Settings, Calendar, Music/Videos/TV (internet-required streaming links).
Maroon/gold branding, Hard Work Pays, Grade 7-9 hero. Generic local records
for textbooks/services/feedback/notifications/newsletters/mail log/calendar.
Still independent: local DB + own Supabase teacher sync, not website DB.

## v3 website-style marks
- 9 real subjects, CAT 1/CAT 2 exam field (Room v4 migration, non-destructive), term/year.
- Grade/stream/term/year/exam filters + learner search on Learners, Enter marks,
  Analysis, Report cards, Mark lists, Students progress. Totals/mean/position/
  EE1–BE2 grading; missing marks excluded. Position is within learner's class.
- Backup import/export and Supabase sync preserve exam; re-import dedupes
  learners and marks. Real learner/marks data is never in repo — import privately.

## v4 bundled assets (>10 MB APK)
High-resolution branding/background/thumbnail images in `app/src/main/assets/images/`
(hero, library, 9 subjects, calendar, music/TV, report, teachers, textbooks, welcome,
analysis, staff, events) used on Overview/Textbooks/Calendar/Music-TV, plus offline
CBC library notes Grade 7-9 for all 9 subjects and help/calendar/schemes guides in
`assets/library/`, readable in Textbooks → Offline Library.

## v5 website-style Teacher Login + login fixes
- First screen (until signed in) is a website-style login: maroon/gold/cream,
  MUKUYU JUNIOR SCHOOL PORTAL, "A brighter school day starts here",
  Motto · Hard Work Pays, email+password card, Sign in / Create account toggle,
  show/hide password, Forgot password, Continue offline. After login:
  create school (admin, invite code) or join with invite code, Sync now, Sign out.
  Settings now links to Teacher Login instead of burying the form.
- Fixes: Prefer:return=minimal no longer sent on auth/RPC (it emptied
  create/join-school responses); access-token refresh before expiry + one
  401 retry (login previously broke after ~1 hour); school membership
  restored automatically after sign-in on a new phone; email trimmed/lowercased
  with validation, password >=6, invite code 8 chars; plain-English errors
  (wrong password, email not confirmed, already registered, invalid code,
  no internet, timeout, rate limit); sign-out clears session + server logout;
  CI fails loudly if SUPABASE_URL/SUPABASE_ANON_KEY secrets are missing and
  build.gradle trims/strips stray quotes from them.
- Backend unchanged: dedicated Supabase project, confirm-email OFF recommended.
  Optional: re-run supabase/schema.sql to add my_school() RPC (app also works
  without it via school_members query).

## v6 — all website features (independent)
Attendance, homework, holiday wishes, parent contacts, report codes/slips/bulk paste learners, learner gender/status/cohort, staff email/initials/permissions, timetable periods, school profile, grading remarks, database usage, hide/show sections, roles/download block setting, generic records sync (textbooks/services/feedback/notifications/newsletters/mail/calendar/homework/attendance/wishes/periods/subjects). Email auto-sending/streaming remain internet-only and are labelled; share intents provided.


## v7 parity loop
Self Check tab (auto error check), Download update tab, duplicate-variable compile fix, all website modules retained.
