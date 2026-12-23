# Temper Account sync (personal build)

- **Authority:** [ADR-004](ADR-004-offline-core-and-entitlements.md), [ADR-031](ADR-031-trusted-server-sync-lane.md) (trusted-server personal lane, not E2EE; amends [ADR-009](ADR-009-backup-privacy-sync.md) §14–15; the bar for resuming is its decision 3)
- **Paused (22 September 2026, whole-app audit packet S0a):** `domain/AccountSyncGate.SYNC_PAUSED` stops every pass. `PausableSyncScheduler` wraps the one WorkManager scheduler, and `SyncCoordinator(paused)` makes `requestSync` and `runPass` no-ops (a job persisted by an older build runs, does nothing, and reports success). Authoring hooks still write `sync_outbox` while signed in. Reason at the time: pull applied rows with Room `REPLACE` / delete+insert, and FK cascades then dropped child rows (activity sets, routine lifts, `workout_sessions.routineId`). Packet S0b fixed the pull (below); the pause stays until packet S1 meets [ADR-031](ADR-031-trusted-server-sync-lane.md) decision 3 and the owner says yes. Everything below describes sync when it runs.
- **Pull writes in place (packet S0b):** a pulled update changes that row and nothing under it. Activity sessions, blocks, sets, intervals, templates and routines go through Room `@Upsert` (`ActivityDao.upsert*InPlace`, `RoutineDao.upsertRoutineInPlace`), which updates an existing row instead of deleting it first; a set or interval already on the phone no longer throws and stalls the tables after it. Pulled deletes still cascade, as they should. A custom-lift delete that a row on this phone still references (RESTRICT keys on `set_logs`, `session_exercises`, `routine_exercises`) is held and retried once routine lifts are pulled, because the other phone deleted the routine lift first; a lift this phone's own history uses is kept, with its muscle credits. `SyncPullInPlaceTest` covers each case.
- **Local-first:** Room on the phone remains gym-floor source of truth. Sync runs only when Temper Account is signed in and the device is online.
- **Backup:** Google Drive whole-file backup is unchanged and is not sync.
- **Settings → Account (signed out):** An entry screen (headline + “Open account”) runs before email/password. **Not now** or the subpage back control returns to Settings without signing in. Home, Plan, History, and live workouts are never gated.
- **Cold start (process):** A short branded Compose intro (Temper mark + wordmark) overlays the root UI once per process; tap skips or it auto-advances in ~2s. Not sign-in, not first-launch plan onboarding. Rotation / warm return within the same process does not replay it.
- **First install save posture ([ADR-028](ADR-028-save-posture-and-account-sync-target.md)):** After that intro, a one-time chooser offers Temper Account (Settings → Account) or continue on this phone, with an optional jump to Settings → Backup for Google Drive. Persisted in DataStore (`save_posture`, `save_posture_chosen`). The chooser blocks touches, Back and TalkBack from reaching Home beneath it, and scrolls; after Account or Drive the permission walk waits until a tab other than Settings is on screen ([ADR-028](ADR-028-save-posture-and-account-sync-target.md) §2, audit Q1). Settings → **How you save** can change the posture later. Upgrades with prior permissions, plan setup, Drive, or Account skip the chooser.

## Scope (Phase 11 steps 4–5)

| Direction | Tables |
|-----------|--------|
| Push + pull | `activity_sessions`, `activity_blocks`, `activity_strength_sets`, `activity_cardio_intervals`, `activity_templates`, `schedule_rules`, `schedule_occurrences`, `routines`, `routine_exercises`, `custom_exercises`, `custom_exercise_muscles`, `bodyweight_entries`, `measurable_goals`, `coach_prefs`, `reminder_prefs`, `display_prefs`, `account_profiles`, `micro_routine_checkins`, `program_cycles`, `capability_benchmarks` |
| Deferred | Built-in catalog seed (98 rows); display name / avatar profile fields (no UI yet) |

## Mechanics

- **Outbox:** `sync_outbox` rows enqueue on completed activity writes, schedule mutations, routine/template edits, custom exercise edits, bodyweight weigh-ins, measurable goal edits, coach/reminder/display/account-profile preference writes, and after backup restore of plan/library/goals/prefs rows. Live (`ACTIVE`) sessions are not uploaded. Sign-in bootstraps a one-time upload queue snapshot for existing custom lifts, weigh-ins, goals, and preference snapshots.
- **Worker:** WorkManager drains the outbox to Supabase PostgREST, then pulls rows with `updated_at_ms` greater than per-table cursors in `sync_table_cursors`. Each table loops PostgREST pages (500 rows) within one worker pass until a short page, so large restores are not stranded across extra wakes.
- **Conflicts:** Per-entity `revision` (activity sessions) or `updated_at_ms` (schedule, routines, templates, custom exercises, bodyweight with revision `0`); higher revision wins, then later `updated_at_ms`. Child rows (`routine_exercises`, `custom_exercise_muscles`, activity blocks/sets/intervals) apply server tombstones whenever the same child is not waiting in the upload outbox, and upserts only when the parent row also exists locally (local queued edits win until pushed). Soft deletes use `deleted_at_ms` tombstones on the server (routine delete, custom exercise delete, and removed lifts enqueue tombstones).

Supabase column names are **snake_case** in PostgREST payloads; Room keeps **camelCase** locally.

## Sign-out and outbox

- **Local data stays** on the phone (ADR-004). Sign-out clears the **upload queue** only (`abandonOutboxOnSignOut`); it does not delete workouts or plan rows. When pending uploads &gt; 0, Settings → Account shows a confirm dialog before sign-out (cancel keeps the session; confirm drops the queue then signs out).
- Edits after the next sign-in enqueue fresh outbox rows. A failed upload does not block **pull** in the same worker pass (downloads still run).

## Privacy, Data Safety, account deletion (Phase 11 step 7) — done

- [docs/PRIVACY.md](../PRIVACY.md) and [docs/DATA_SAFETY.md](../DATA_SAFETY.md) describe Temper Account (trusted-server, not E2EE).
- Settings → **About** and Settings → **Account** open the published privacy policy URL.
- Settings → **Account** (signed in) → **Delete Temper Account…** is **off** (`AccountSyncGate.IN_APP_DELETE_AVAILABLE = false`, packet S0a). It ran blocking HTTP on the main thread and, after deleting the server rows, called `DELETE /auth/v1/user`, which Supabase Auth does not offer to a signed-in user. Settings → Account now points to [PRIVACY.md](../PRIVACY.md), which says how to request deletion. A server-side delete (RPC or Edge Function) brings the button back.

## Target vs today (ADR-028)

Signed-in Temper Account users should eventually have workouts, plan, settings, and
account details cloud-backed with Room as cache. **Today** the tables in
[Scope](#scope-phase-11-steps-45) replicate, including **custom exercises** (not built-in
catalog seed), **bodyweight weigh-ins**, **measurable goals** (including pause), **coach prefs**,
**reminder prefs**, **display prefs**, and **account profile** (save posture). Display name and
avatar are not stored in Temper today and are not synced.

## Supabase DDL

Apply on the Temper Account project before multi-device testing:

- [docs/supabase/packet-2-account-sync-ddl.sql](../supabase/packet-2-account-sync-ddl.sql) — custom exercises + bodyweight
- [docs/supabase/packet-3-account-sync-ddl.sql](../supabase/packet-3-account-sync-ddl.sql) — goals + settings prefs (Packet 3)
- [docs/supabase/phase-1-account-sync-ddl.sql](../supabase/phase-1-account-sync-ddl.sql) — Phase 1 tables. Committed here; not applied to the live project until the owner reviews it and RLS is checked.
- [docs/supabase/harden-account-sync-rls.sql](../supabase/harden-account-sync-rls.sql) — idempotent RLS, grant, and function hardening. Apply after the Phase 1 DDL. Not applied to the live project until the owner reviews it.
- [docs/supabase/verify-phase1-rls.sql](../supabase/verify-phase1-rls.sql) — read-only RLS, grant, and function check. Run after the hardening script.

## Deferred (needs product / later Phase 11+)

- **E2EE** cloud lane; **Google Sign-In**.
- **Built-in catalog seed** sync (owner customs replicate; 98 built-ins stay device-local).
- **Profile display name / avatar** (no Settings UI yet; email remains Supabase Auth only).
