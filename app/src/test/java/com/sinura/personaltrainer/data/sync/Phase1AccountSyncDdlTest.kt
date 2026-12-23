package com.sinura.personaltrainer.data.sync

import com.sinura.personaltrainer.domain.AccountSyncGate
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The committed Account sync DDL, hardening SQL, read-only RLS check,
 * and resume runbook have to name the same tables, grants, policies,
 * and function lockdowns. A live apply is out of scope here; this only
 * keeps the files from drifting apart.
 */
class Phase1AccountSyncDdlTest {
    @Test
    fun phase1DdlCreatesTheIndexesTheRlsCheckRequires() {
        val ddl = source("docs/supabase/phase-1-account-sync-ddl.sql").readText()
        val verify = source("docs/supabase/verify-phase1-rls.sql").readText()
        val runbook = source("docs/supabase/SYNC_RESUME_RUNBOOK.md").readText()

        assertFalse(AccountSyncGate.SYNC_PAUSED)
        assertFalse(AccountSyncGate.IN_APP_DELETE_AVAILABLE)
        assertTrue(verify.contains("(user_id, gym_id) on program_cycles"))
        assertTrue(verify.contains("i.indexdef ILIKE '%user_id%'"))
        assertTrue(verify.contains("i.indexdef ILIKE '%gym_id%'"))
        assertTrue(verify.contains("i.indexdef ILIKE '%updated_at_ms%'"))

        for (table in PHASE1_TABLES) {
            assertTrue(
                "$table is missing from the Phase 1 DDL",
                ddl.contains("CREATE TABLE IF NOT EXISTS public.$table"),
            )
            assertTrue(
                "$table is missing ENABLE ROW LEVEL SECURITY",
                ddl.contains("ALTER TABLE public.$table ENABLE ROW LEVEL SECURITY"),
            )
            assertTrue(
                "$table is missing the (user_id, updated_at_ms) index",
                ddl.contains(
                    "CREATE INDEX IF NOT EXISTS ${table}_user_updated_idx\n" +
                        "    ON public.$table (user_id, updated_at_ms);",
                ),
            )
            assertAuthenticatedSelectPolicies(ddl, table)
            assertGrant(ddl, table)
        }

        assertTrue(
            ddl.contains(
                "CREATE INDEX IF NOT EXISTS program_cycles_user_gym_idx\n" +
                    "    ON public.program_cycles (user_id, gym_id);",
            ),
        )
        assertFalse(ddl.contains("auth.role()"))

        assertTrue(runbook.contains("docs/supabase/phase-1-account-sync-ddl.sql"))
        assertTrue(runbook.contains("docs/supabase/verify-phase1-rls.sql"))
        assertTrue(runbook.contains("(user_id, gym_id)"))
        assertFalse(
            "runbook still claims the gym index is missing from the DDL",
            runbook.contains("creates `(user_id, updated_at_ms)` only"),
        )
        assertFalse(runbook.contains("A later packet must add that index"))
    }

    @Test
    fun packetDdlGrantsAuthenticatedAndUsesInitplanAuthUid() {
        val packet2 = source("docs/supabase/packet-2-account-sync-ddl.sql").readText()
        val packet3 = source("docs/supabase/packet-3-account-sync-ddl.sql").readText()

        for (table in PACKET2_TABLES) {
            assertAuthenticatedSelectPolicies(packet2, table)
            assertGrant(packet2, table)
            assertFalse(
                "$table packet-2 still uses a bare auth.uid()",
                packet2.contains("user_id = auth.uid()"),
            )
        }
        for (table in PACKET3_TABLES) {
            assertAuthenticatedSelectPolicies(packet3, table)
            assertGrant(packet3, table)
            assertFalse(
                "$table packet-3 still uses a bare auth.uid()",
                packet3.contains("user_id = auth.uid()"),
            )
        }
    }

    @Test
    fun hardeningSqlLocksDownPoliciesGrantsAndFunctions() {
        val harden = source("docs/supabase/harden-account-sync-rls.sql").readText()
        val verify = source("docs/supabase/verify-phase1-rls.sql").readText()
        val runbook = source("docs/supabase/SYNC_RESUME_RUNBOOK.md").readText()

        assertTrue(harden.contains("Idempotent"))
        for (table in ALL_SYNCED_TABLES) {
            assertTrue(
                "$table is missing from the hardening SQL",
                harden.contains("ALTER TABLE public.$table ENABLE ROW LEVEL SECURITY"),
            )
            assertAuthenticatedSelectPolicies(harden, table)
            assertGrant(harden, table)
            assertTrue(verify.contains("('$table')"))
        }
        for (table in LEGACY_OWN_TABLES) {
            assertTrue(
                "$table hardening must drop the legacy *_own policy",
                harden.contains("DROP POLICY IF EXISTS ${table}_own ON public.$table;"),
            )
        }

        assertTrue(harden.contains("REVOKE EXECUTE ON FUNCTION %s FROM PUBLIC"))
        assertTrue(harden.contains("REVOKE EXECUTE ON FUNCTION %s FROM anon"))
        assertTrue(harden.contains("REVOKE EXECUTE ON FUNCTION %s FROM authenticated"))
        assertTrue(harden.contains("p.proname = 'rls_auto_enable'"))
        assertTrue(harden.contains("FROM pg_proc p"))
        assertTrue(harden.contains("p.proname = 'set_updated_at_ms'"))
        assertTrue(harden.contains("SET search_path = %L"))
        assertTrue(harden.contains("DO $$"))

        assertTrue(verify.contains("has_table_privilege('authenticated'"))
        assertTrue(verify.contains("authenticated_grants"))
        assertTrue(verify.contains("SELECT auth.uid() AS uid"))
        assertTrue(verify.contains("missing authenticated SELECT/INSERT/UPDATE/DELETE grants"))
        assertFalse(
            "SECURITY DEFINER query still depends on a CTE from the previous statement",
            verify.contains("FROM definer_exposed"),
        )
        assertTrue(verify.contains("p.proname = 'set_updated_at_ms'"))

        assertTrue(runbook.contains("docs/supabase/harden-account-sync-rls.sql"))
        assertTrue(runbook.contains("Leaked Password Protection"))
        val phase1At = runbook.indexOf("docs/supabase/phase-1-account-sync-ddl.sql")
        val hardenAt = runbook.indexOf("docs/supabase/harden-account-sync-rls.sql")
        val verifyAt = runbook.indexOf("docs/supabase/verify-phase1-rls.sql")
        assertTrue(phase1At >= 0 && hardenAt > phase1At && verifyAt > hardenAt)
        assertTrue(runbook.contains("AccountSyncGate.SYNC_PAUSED = false"))
        assertFalse(runbook.contains("AccountSyncGate.SYNC_PAUSED = true"))
        assertTrue(runbook.contains("IN_APP_DELETE_AVAILABLE = false"))
        assertTrue(runbook.contains("2026-12-23"))
        assertTrue(runbook.contains("iefnyqwjjctrssmtpndj"))
        assertTrue(runbook.contains("20/20"))
    }

    private fun assertAuthenticatedSelectPolicies(sql: String, table: String) {
        assertTrue(
            "$table SELECT policy must be TO authenticated with (select auth.uid()) = user_id",
            sql.contains(
                "CREATE POLICY ${table}_select ON public.$table\n" +
                    "    FOR SELECT TO authenticated\n" +
                    "    USING ((select auth.uid()) = user_id);",
            ),
        )
        assertTrue(
            "$table INSERT policy must be TO authenticated with (select auth.uid()) = user_id",
            sql.contains(
                "CREATE POLICY ${table}_insert ON public.$table\n" +
                    "    FOR INSERT TO authenticated\n" +
                    "    WITH CHECK ((select auth.uid()) = user_id);",
            ),
        )
        assertTrue(
            "$table UPDATE policy must carry USING and WITH CHECK",
            sql.contains(
                "CREATE POLICY ${table}_update ON public.$table\n" +
                    "    FOR UPDATE TO authenticated\n" +
                    "    USING ((select auth.uid()) = user_id)\n" +
                    "    WITH CHECK ((select auth.uid()) = user_id);",
            ),
        )
        assertTrue(
            "$table DELETE policy must be TO authenticated with (select auth.uid()) = user_id",
            sql.contains(
                "CREATE POLICY ${table}_delete ON public.$table\n" +
                    "    FOR DELETE TO authenticated\n" +
                    "    USING ((select auth.uid()) = user_id);",
            ),
        )
    }

    private fun assertGrant(sql: String, table: String) {
        assertTrue(
            "$table is missing GRANT SELECT, INSERT, UPDATE, DELETE TO authenticated",
            sql.contains(
                "GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.$table TO authenticated;",
            ),
        )
    }

    private fun source(relative: String): File {
        val candidates = listOf(
            File(relative),
            File("../$relative"),
        )
        return candidates.first { it.isFile }
    }

    private companion object {
        val PHASE1_TABLES = listOf(
            "micro_routine_checkins",
            "program_cycles",
            "capability_benchmarks",
        )
        val PACKET2_TABLES = listOf(
            "custom_exercises",
            "custom_exercise_muscles",
            "bodyweight_entries",
        )
        val PACKET3_TABLES = listOf(
            "measurable_goals",
            "coach_prefs",
            "reminder_prefs",
            "display_prefs",
            "account_profiles",
        )
        val LEGACY_OWN_TABLES = listOf(
            "activity_sessions",
            "activity_blocks",
            "activity_strength_sets",
            "activity_cardio_intervals",
            "activity_templates",
            "routines",
            "routine_exercises",
            "schedule_rules",
            "schedule_occurrences",
        )
        val ALL_SYNCED_TABLES =
            LEGACY_OWN_TABLES + PACKET2_TABLES + PACKET3_TABLES + PHASE1_TABLES
    }
}
