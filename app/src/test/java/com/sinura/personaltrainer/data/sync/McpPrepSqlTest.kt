package com.sinura.personaltrainer.data.sync

import com.sinura.personaltrainer.domain.AccountSyncGate
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class McpPrepSqlTest {
    @Test
    fun proposalDdlIsIdempotentAndKeepsVersionsImmutable() {
        val ddl = source("mcp-server/src/schema/phase-2-mcp-proposal-ddl.sql").readText()
        assertTrue(ddl.contains("DROP POLICY IF EXISTS program_proposals_select ON public.program_proposals;"))
        assertTrue(ddl.contains("DROP POLICY IF EXISTS program_proposals_insert ON public.program_proposals;"))
        assertTrue(ddl.contains("DROP POLICY IF EXISTS program_proposals_update ON public.program_proposals;"))
        assertTrue(ddl.contains("DROP POLICY IF EXISTS program_proposal_versions_select ON public.program_proposal_versions;"))
        assertTrue(ddl.contains("DROP POLICY IF EXISTS program_proposal_versions_insert ON public.program_proposal_versions;"))
        assertTrue(ddl.contains("(select auth.uid()) = user_id"))
        assertFalse(ddl.contains("auth.role()"))
        assertTrue(ddl.contains("REVOKE ALL ON TABLE public.program_proposals FROM anon;"))
        assertTrue(ddl.contains("REVOKE ALL ON TABLE public.program_proposal_versions FROM anon;"))
        assertTrue(ddl.contains("GRANT SELECT, INSERT, UPDATE, DELETE ON public.program_proposals TO authenticated;"))
        assertTrue(ddl.contains("GRANT SELECT, INSERT ON public.program_proposal_versions TO authenticated;"))
        assertFalse(ddl.contains("GRANT SELECT, INSERT, UPDATE, DELETE ON public.program_proposal_versions"))
        assertFalse(ddl.contains("CREATE POLICY program_proposal_versions_update"))
        assertFalse(ddl.contains("CREATE POLICY program_proposal_versions_delete"))
        assertFalse(AccountSyncGate.IN_APP_DELETE_AVAILABLE)
    }

    @Test
    fun activitySessionsGymIdSqlIsIdempotent() {
        val ddl = source("docs/supabase/activity-sessions-gym-id.sql").readText()
        assertTrue(ddl.contains("ALTER TABLE public.activity_sessions"))
        assertTrue(ddl.contains("ADD COLUMN IF NOT EXISTS gym_id TEXT;"))
        assertTrue(
            ddl.contains(
                "CREATE INDEX IF NOT EXISTS activity_sessions_user_gym_idx\n" +
                    "    ON public.activity_sessions (user_id, gym_id);",
            ),
        )
        assertFalse(AccountSyncGate.IN_APP_DELETE_AVAILABLE)
    }

    private fun source(relative: String): File {
        val candidates = listOf(
            File(relative),
            File("../$relative"),
        )
        return candidates.first { it.isFile }
    }
}
