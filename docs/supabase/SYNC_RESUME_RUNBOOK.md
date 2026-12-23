# Sync resume runbook

Account sync is on (`AccountSyncGate.SYNC_PAUSED = false`). In-app account
deletion stays off (`IN_APP_DELETE_AVAILABLE = false`) until a server-side
delete exists.

Project ref for Temper Account: `iefnyqwjjctrssmtpndj`.

## Recorded live result — 2026-12-23

On 2026-12-23 the owner approved the live apply. These files were applied
to `iefnyqwjjctrssmtpndj` (Temper, Free tier, single user), in this order
after packets 2 and 3:

- `docs/supabase/phase-1-account-sync-ddl.sql`
- `docs/supabase/harden-account-sync-rls.sql`

`docs/supabase/verify-phase1-rls.sql` then passed **20/20** tables, with
all 80 `authenticated` policies and grants in place. The check found
0 exposed `SECURITY DEFINER` functions and 0 mutable `search_path`
functions. All 41 performance `auth_rls_initplan` warnings cleared.

The only skipped advisor item was Leaked Password Protection, which is
Pro-only and was not available on the Free tier.

This packet does not touch live Supabase. The apply and the 20/20 check
already happened on 2026-12-23. After that recorded pass,
`AccountSyncGate.SYNC_PAUSED` is now `false`.

## 1. Connect the Temper Supabase project

1. Open the Supabase dashboard for project `iefnyqwjjctrssmtpndj`.
2. Confirm this is Temper Account, not a rehearsal or a different product.
3. Confirm the app build has `AccountSyncGate.SYNC_PAUSED = false` and
   `IN_APP_DELETE_AVAILABLE = false`.
4. Do not paste service role keys into chat, tickets, or the phone.

## 2. Rehearse the Phase 1 DDL and hardening on a rehearsal project

1. Create or open a separate rehearsal project. Do not rehearse on
   `iefnyqwjjctrssmtpndj`.
2. Apply, in order:
   - `docs/supabase/packet-2-account-sync-ddl.sql` if those tables are missing
   - `docs/supabase/packet-3-account-sync-ddl.sql` if those tables are missing
   - `docs/supabase/phase-1-account-sync-ddl.sql`
   - `docs/supabase/harden-account-sync-rls.sql`
3. Confirm the three Phase 1 tables exist:
   `micro_routine_checkins`, `program_cycles`, `capability_benchmarks`.
4. Confirm `harden-account-sync-rls.sql` finished without error. That
   script is idempotent: it can be re-run. It drops the legacy `*_own`
   policies, writes four `authenticated` policies per table using
   `(select auth.uid()) = user_id`, grants `SELECT`, `INSERT`, `UPDATE`,
   and `DELETE` to `authenticated` on all 20 synced tables, revokes
   `EXECUTE` on `public.rls_auto_enable` from `PUBLIC`, `anon`, and
   `authenticated`, and pins `search_path` on `public.set_updated_at_ms`.
5. If any statement fails, stop. Fix the rehearsal, then start this
   section again. Do not continue to the live project.

## 3. Enable Leaked Password Protection

1. On the rehearsal project, open Authentication → Providers → Email
   (or Auth settings, depending on the dashboard layout).
2. Turn on **Leaked Password Protection** when the project plan offers it.
3. On `iefnyqwjjctrssmtpndj` this stayed skipped on 2026-12-23 because
   Temper is on the Free tier, and Leaked Password Protection is Pro-only.

## 4. Run the read-only RLS check and advisors

1. On the rehearsal project, run `docs/supabase/verify-phase1-rls.sql`.
   Every statement in that file is self-contained.
2. Every synced table row must say `PASS`, including
   `authenticated_grants`. The SECURITY DEFINER query must return zero
   rows. The `set_updated_at_ms` search_path query must return zero
   rows. The script raises if anything failed.
3. Open Database advisors (performance), Security advisors, and Auth
   advisors. Record a clean result. Performance advisors should no
   longer warn about bare `auth.uid()` in policies.
4. The live apply, verify script, and advisors already ran on
   `iefnyqwjjctrssmtpndj` on 2026-12-23 after the owner reviewed
   `phase-1-account-sync-ddl.sql` and `harden-account-sync-rls.sql`.
5. Save the SQL output and advisor screenshots with the date.

The Phase 1 DDL creates `(user_id, updated_at_ms)` on every Phase 1
table and `(user_id, gym_id)` on `program_cycles`. If the gym index
check fails, stop. Do not resume sync.

## 5. Owner sign-off gate

Sync resumed on 2026-12-23 after these were true:

1. JVM gate on the resume packet is green:
   `./gradlew testDebugUnitTest assembleDebug`.
2. Rehearsal RLS script passed.
3. Live RLS script passed on `iefnyqwjjctrssmtpndj` (20/20).
4. Security and performance advisors were clean on the live project.
   Leaked Password Protection stayed skipped on the Free tier.
5. ADR-031 decision 3 items are met, including last-write-wins
   confirmation.
6. The owner said yes, in plain language, to turning sync back on.

If a later live check fails, set `SYNC_PAUSED` back to `true` before
shipping another phone build.

## 6. Flip the pause gate

This resume packet flipped the gate after the recorded live pass.

1. `AccountSyncGate.SYNC_PAUSED` is `false`.
2. Keep `IN_APP_DELETE_AVAILABLE = false` until a server-side delete
   exists.
3. Run `./gradlew testDebugUnitTest assembleDebug` again.
4. Do not bump Room version in the resume packet.

## 7. Obtainium debug-live verification

The owner tests Temper Debug through Obtainium. Android Studio is not
the install path.

1. After merge, publish a GitHub pre-release tagged
   `debug-live-YYYY-MM-DD` (add `-2` on a same-day second drop).
2. Attach `PersonalTrainer-*-debug.apk`.
3. On the phone, open Obtainium for Temper Debug:
   `https://github.com/sinura7/PersonalTrainer`, include pre-releases,
   prefer `PersonalTrainer-*-debug.apk`.
4. Confirm the installed app is Temper Debug
   (`com.sinura.personaltrainer.debug`), not gym-floor Temper.
5. Sign in to Temper Account. Confirm Settings no longer shows sync
   paused.
6. After a resume drop: sign in, make one micro-routine check-in, and
   confirm the row appears for the signed-in user only.
7. Never point the gym-floor Obtainium entry at a `*-debug.apk`.
8. Never restore a backup over the gym-floor phone as a sync test.

## Stop rules

- No live Supabase mutation from an agent without the owner seeing the
  SQL first.
- No git tag from the verification packet.
- No `fallbackToDestructiveMigration`.
- Gym-floor history is not disposable test data.
