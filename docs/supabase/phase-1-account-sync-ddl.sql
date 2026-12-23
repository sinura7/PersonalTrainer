-- Temper Account sync — Phase 1 (micro-routine check-ins, program cycles, capability checks)
-- Commit this file in the repository. Do not apply it to the live project until the owner
-- has reviewed it and live RLS / security advisors have been checked.
-- Sync stays paused (`AccountSyncGate.SYNC_PAUSED`) until that check is recorded.

-- Daily morning/evening 10-minute micro-routine check-ins. Separate from strength
-- sessions and from missed-workout tracking.
CREATE TABLE IF NOT EXISTS public.micro_routine_checkins (
    id TEXT PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES auth.users (id) ON DELETE CASCADE,
    local_epoch_day BIGINT NOT NULL,
    slot TEXT NOT NULL,
    status TEXT NOT NULL,
    completed_items_json TEXT NOT NULL DEFAULT '[]',
    zone_id TEXT NOT NULL,
    offset_seconds INTEGER NOT NULL,
    created_at_ms BIGINT NOT NULL,
    updated_at_ms BIGINT NOT NULL,
    deleted_at_ms BIGINT,
    UNIQUE (user_id, local_epoch_day, slot)
);

CREATE INDEX IF NOT EXISTS micro_routine_checkins_user_updated_idx
    ON public.micro_routine_checkins (user_id, updated_at_ms);

ALTER TABLE public.micro_routine_checkins ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS micro_routine_checkins_select ON public.micro_routine_checkins;
DROP POLICY IF EXISTS micro_routine_checkins_insert ON public.micro_routine_checkins;
DROP POLICY IF EXISTS micro_routine_checkins_update ON public.micro_routine_checkins;
DROP POLICY IF EXISTS micro_routine_checkins_delete ON public.micro_routine_checkins;

CREATE POLICY micro_routine_checkins_select ON public.micro_routine_checkins
    FOR SELECT TO authenticated
    USING ((select auth.uid()) = user_id);

CREATE POLICY micro_routine_checkins_insert ON public.micro_routine_checkins
    FOR INSERT TO authenticated
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY micro_routine_checkins_update ON public.micro_routine_checkins
    FOR UPDATE TO authenticated
    USING ((select auth.uid()) = user_id)
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY micro_routine_checkins_delete ON public.micro_routine_checkins
    FOR DELETE TO authenticated
    USING ((select auth.uid()) = user_id);

GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.micro_routine_checkins TO authenticated;

-- Structured 12-week program cycles (Kinobody A/B, blocks 1–3, deload weeks 4/8/12).
CREATE TABLE IF NOT EXISTS public.program_cycles (
    id TEXT PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES auth.users (id) ON DELETE CASCADE,
    name TEXT NOT NULL,
    split_kind TEXT NOT NULL,
    start_epoch_day BIGINT NOT NULL,
    weeks INTEGER NOT NULL,
    current_week INTEGER NOT NULL,
    block_index INTEGER NOT NULL,
    is_deload BOOLEAN NOT NULL DEFAULT false,
    history_scope TEXT NOT NULL,
    gym_id TEXT,
    status TEXT NOT NULL,
    created_at_ms BIGINT NOT NULL,
    updated_at_ms BIGINT NOT NULL,
    deleted_at_ms BIGINT
);

CREATE INDEX IF NOT EXISTS program_cycles_user_updated_idx
    ON public.program_cycles (user_id, updated_at_ms);

CREATE INDEX IF NOT EXISTS program_cycles_user_gym_idx
    ON public.program_cycles (user_id, gym_id);

ALTER TABLE public.program_cycles ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS program_cycles_select ON public.program_cycles;
DROP POLICY IF EXISTS program_cycles_insert ON public.program_cycles;
DROP POLICY IF EXISTS program_cycles_update ON public.program_cycles;
DROP POLICY IF EXISTS program_cycles_delete ON public.program_cycles;

CREATE POLICY program_cycles_select ON public.program_cycles
    FOR SELECT TO authenticated
    USING ((select auth.uid()) = user_id);

CREATE POLICY program_cycles_insert ON public.program_cycles
    FOR INSERT TO authenticated
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY program_cycles_update ON public.program_cycles
    FOR UPDATE TO authenticated
    USING ((select auth.uid()) = user_id)
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY program_cycles_delete ON public.program_cycles
    FOR DELETE TO authenticated
    USING ((select auth.uid()) = user_id);

GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.program_cycles TO authenticated;

-- Week 1 baseline vs Week 12 diagnostic across the seven observable metrics.
CREATE TABLE IF NOT EXISTS public.capability_benchmarks (
    id TEXT PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES auth.users (id) ON DELETE CASCADE,
    cycle_id TEXT NOT NULL,
    week_kind TEXT NOT NULL,
    local_epoch_day BIGINT NOT NULL,
    squat_depth_control INTEGER NOT NULL,
    knee_comfort_under_load INTEGER NOT NULL,
    lower_back_hold_load INTEGER NOT NULL,
    single_leg_rdl_balance INTEGER NOT NULL,
    dead_hang_seconds INTEGER NOT NULL,
    core_hold_seconds INTEGER NOT NULL,
    rpt_top_set_kg DOUBLE PRECISION NOT NULL,
    rpt_top_set_reps INTEGER NOT NULL,
    notes TEXT NOT NULL DEFAULT '',
    created_at_ms BIGINT NOT NULL,
    updated_at_ms BIGINT NOT NULL,
    deleted_at_ms BIGINT,
    UNIQUE (user_id, cycle_id, week_kind)
);

CREATE INDEX IF NOT EXISTS capability_benchmarks_user_updated_idx
    ON public.capability_benchmarks (user_id, updated_at_ms);

ALTER TABLE public.capability_benchmarks ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS capability_benchmarks_select ON public.capability_benchmarks;
DROP POLICY IF EXISTS capability_benchmarks_insert ON public.capability_benchmarks;
DROP POLICY IF EXISTS capability_benchmarks_update ON public.capability_benchmarks;
DROP POLICY IF EXISTS capability_benchmarks_delete ON public.capability_benchmarks;

CREATE POLICY capability_benchmarks_select ON public.capability_benchmarks
    FOR SELECT TO authenticated
    USING ((select auth.uid()) = user_id);

CREATE POLICY capability_benchmarks_insert ON public.capability_benchmarks
    FOR INSERT TO authenticated
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY capability_benchmarks_update ON public.capability_benchmarks
    FOR UPDATE TO authenticated
    USING ((select auth.uid()) = user_id)
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY capability_benchmarks_delete ON public.capability_benchmarks
    FOR DELETE TO authenticated
    USING ((select auth.uid()) = user_id);

GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.capability_benchmarks TO authenticated;
