# Sync resume runbook

Account sync stays paused (`AccountSyncGate.SYNC_PAUSED = true`) until every
step below is done and the owner says yes. This packet does not flip the
gate, does not apply SQL to a live project, and does not publish a phone
build.

Project ref for Temper Account: `iefnyqwjjctrssmtpndj`.

## 1. Connect the Temper Supabase project

1. Open the Supabase dashboard for project `iefnyqwjjctrssmtpndj`.
2. Confirm this is Temper Account, not a rehearsal or a different product.
3. Confirm the app build still has `AccountSyncGate.SYNC_PAUSED = true`.
4. Do not paste service role keys into chat, tickets, or the phone.

## 2. Rehearse the Phase 1 DDL on a rehearsal project

1. Create or open a separate rehearsal project. Do not rehearse on
   `iefnyqwjjctrssmtpndj`.
2. Apply, in order:
   - `docs/supabase/packet-2-account-sync-ddl.sql` if those tables are missing
   - `docs/supabase/packet-3-account-sync-ddl.sql` if those tables are missing
   - `docs/supabase/phase-1-account-sync-ddl.sql`
3. Confirm the three Phase 1 tables exist:
   `micro_routine_checkins`, `program_cycles`, `capability_benchmarks`.
4. If any statement fails, stop. Fix the rehearsal, then start this
   section again. Do not continue to the live project.

## 3. Run the read-only RLS check and security advisors

1. On the rehearsal project, run `docs/supabase/verify-phase1-rls.sql`.
2. Every synced table row must say `PASS`. The SECURITY DEFINER query
   must return zero rows. The script raises if anything failed.
3. Open Database advisors and Security advisors. Record a clean result.
4. Repeat steps 1 to 3 on `iefnyqwjjctrssmtpndj` only after the owner
   has reviewed `phase-1-account-sync-ddl.sql` and approved applying it.
5. Save the SQL output and advisor screenshots with the date.

Known follow-up: `program_cycles` stores `gym_id`, and this check
requires a `(user_id, gym_id)` index. The committed Phase 1 DDL currently
creates `(user_id, updated_at_ms)` only. If the gym index check fails,
stop. Do not resume sync. A later packet must add that index.

## 4. Owner sign-off gate

Sync may resume only when all of these are true:

1. JVM gate on the resume packet is green:
   `./gradlew testDebugUnitTest assembleDebug`.
2. Rehearsal RLS script passed.
3. Live RLS script passed on `iefnyqwjjctrssmtpndj`.
4. Security advisors are clean on the live project.
5. ADR-031 decision 3 items are met, including last-write-wins
   confirmation.
6. The owner says yes, in plain language, to turning sync back on.

If any item is missing, leave `SYNC_PAUSED = true`.

## 5. Flip the pause gate

This step is a later packet. It is not part of Phase 5 verification.

1. After the owner yes, set `AccountSyncGate.SYNC_PAUSED` to `false`.
2. Keep `IN_APP_DELETE_AVAILABLE = false` until a server-side delete
   exists.
3. Run `./gradlew testDebugUnitTest assembleDebug` again.
4. Do not bump Room version in the resume packet.

## 6. Obtainium debug-live verification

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
5. Sign in to Temper Account. Confirm Settings shows sync paused until
   the resume packet ships.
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
