-- Temper MCP Phase 2 proposal tables.
-- Commit this file under mcp-server/. Do not apply it to the live Temper Account
-- project until the owner has reviewed it. Assigned `program_cycles` rows are
-- never updated by these tables.

CREATE TABLE IF NOT EXISTS public.program_proposals (
    id TEXT PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES auth.users (id) ON DELETE CASCADE,
    name TEXT NOT NULL,
    status TEXT NOT NULL DEFAULT 'DRAFT',
    current_version INTEGER NOT NULL,
    created_at_ms BIGINT NOT NULL,
    updated_at_ms BIGINT NOT NULL,
    deleted_at_ms BIGINT
);

CREATE INDEX IF NOT EXISTS program_proposals_user_updated_idx
    ON public.program_proposals (user_id, updated_at_ms);

ALTER TABLE public.program_proposals ENABLE ROW LEVEL SECURITY;

CREATE POLICY program_proposals_select ON public.program_proposals
    FOR SELECT TO authenticated
    USING ((select auth.uid()) = user_id);

CREATE POLICY program_proposals_insert ON public.program_proposals
    FOR INSERT TO authenticated
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY program_proposals_update ON public.program_proposals
    FOR UPDATE TO authenticated
    USING ((select auth.uid()) = user_id)
    WITH CHECK ((select auth.uid()) = user_id);

CREATE TABLE IF NOT EXISTS public.program_proposal_versions (
    proposal_id TEXT NOT NULL,
    user_id UUID NOT NULL REFERENCES auth.users (id) ON DELETE CASCADE,
    version INTEGER NOT NULL,
    summary TEXT NOT NULL DEFAULT '',
    snapshot_json TEXT NOT NULL,
    created_at_ms BIGINT NOT NULL,
    created_by TEXT NOT NULL DEFAULT 'chat',
    deleted_at_ms BIGINT,
    PRIMARY KEY (user_id, proposal_id, version)
);

CREATE INDEX IF NOT EXISTS program_proposal_versions_user_updated_idx
    ON public.program_proposal_versions (user_id, created_at_ms);

ALTER TABLE public.program_proposal_versions ENABLE ROW LEVEL SECURITY;

CREATE POLICY program_proposal_versions_select ON public.program_proposal_versions
    FOR SELECT TO authenticated
    USING ((select auth.uid()) = user_id);

CREATE POLICY program_proposal_versions_insert ON public.program_proposal_versions
    FOR INSERT TO authenticated
    WITH CHECK ((select auth.uid()) = user_id);

-- Versions are immutable: no UPDATE policy. A later edit inserts version n+1.
