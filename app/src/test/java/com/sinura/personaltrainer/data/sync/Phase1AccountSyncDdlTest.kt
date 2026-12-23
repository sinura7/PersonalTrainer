package com.sinura.personaltrainer.data.sync

import com.sinura.personaltrainer.domain.AccountSyncGate
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The committed Phase 1 DDL, the read-only RLS check, and the resume
 * runbook have to name the same indexes. A live apply is out of scope
 * here; this only keeps the three files from drifting apart.
 */
class Phase1AccountSyncDdlTest {
    @Test
    fun phase1DdlCreatesTheIndexesTheRlsCheckRequires() {
        val ddl = source("docs/supabase/phase-1-account-sync-ddl.sql").readText()
        val verify = source("docs/supabase/verify-phase1-rls.sql").readText()
        val runbook = source("docs/supabase/SYNC_RESUME_RUNBOOK.md").readText()

        assertTrue(AccountSyncGate.SYNC_PAUSED)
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
            assertTrue(
                "$table SELECT policy must be TO authenticated with (select auth.uid()) = user_id",
                ddl.contains(
                    "CREATE POLICY ${table}_select ON public.$table\n" +
                        "    FOR SELECT TO authenticated\n" +
                        "    USING ((select auth.uid()) = user_id);",
                ),
            )
            assertTrue(
                "$table INSERT policy must be TO authenticated with (select auth.uid()) = user_id",
                ddl.contains(
                    "CREATE POLICY ${table}_insert ON public.$table\n" +
                        "    FOR INSERT TO authenticated\n" +
                        "    WITH CHECK ((select auth.uid()) = user_id);",
                ),
            )
            assertTrue(
                "$table UPDATE policy must carry USING and WITH CHECK",
                ddl.contains(
                    "CREATE POLICY ${table}_update ON public.$table\n" +
                        "    FOR UPDATE TO authenticated\n" +
                        "    USING ((select auth.uid()) = user_id)\n" +
                        "    WITH CHECK ((select auth.uid()) = user_id);",
                ),
            )
            assertTrue(
                "$table DELETE policy must be TO authenticated with (select auth.uid()) = user_id",
                ddl.contains(
                    "CREATE POLICY ${table}_delete ON public.$table\n" +
                        "    FOR DELETE TO authenticated\n" +
                        "    USING ((select auth.uid()) = user_id);",
                ),
            )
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
    }
}
