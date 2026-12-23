-- Temper Account sync — RLS, grant, and function hardening
-- Idempotent. Apply after packet-2, packet-3, and phase-1 DDL.
-- Commit this file in the repository. Do not apply it to the live project until
-- the owner has reviewed it. Sync stays paused (`AccountSyncGate.SYNC_PAUSED`).
--
-- What this does:
--   * Drops legacy `*_own` ALL policies on the nine older synced tables.
--   * Recreates four authenticated policies on every synced table using
--     `(select auth.uid()) = user_id` so Performance Advisors stay clean.
--     Postgres stores that predicate as `( SELECT auth.uid() AS uid) = user_id`.
--   * GRANTs SELECT, INSERT, UPDATE, DELETE to authenticated on all 20 tables.
--   * Revokes EXECUTE on public.rls_auto_enable from PUBLIC, anon, authenticated.
--   * Pins search_path on public.set_updated_at_ms. The live body only uses
--     NEW.updated_at_ms and now(), which stay valid with search_path = ''.

-- Phase 1 indexes, including the gym lookup the RLS check requires.
CREATE INDEX IF NOT EXISTS micro_routine_checkins_user_updated_idx
    ON public.micro_routine_checkins (user_id, updated_at_ms);
CREATE INDEX IF NOT EXISTS program_cycles_user_updated_idx
    ON public.program_cycles (user_id, updated_at_ms);
CREATE INDEX IF NOT EXISTS program_cycles_user_gym_idx
    ON public.program_cycles (user_id, gym_id);
CREATE INDEX IF NOT EXISTS capability_benchmarks_user_updated_idx
    ON public.capability_benchmarks (user_id, updated_at_ms);

-- activity_sessions
ALTER TABLE public.activity_sessions ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS activity_sessions_own ON public.activity_sessions;
DROP POLICY IF EXISTS activity_sessions_select ON public.activity_sessions;
DROP POLICY IF EXISTS activity_sessions_insert ON public.activity_sessions;
DROP POLICY IF EXISTS activity_sessions_update ON public.activity_sessions;
DROP POLICY IF EXISTS activity_sessions_delete ON public.activity_sessions;

CREATE POLICY activity_sessions_select ON public.activity_sessions
    FOR SELECT TO authenticated
    USING ((select auth.uid()) = user_id);

CREATE POLICY activity_sessions_insert ON public.activity_sessions
    FOR INSERT TO authenticated
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY activity_sessions_update ON public.activity_sessions
    FOR UPDATE TO authenticated
    USING ((select auth.uid()) = user_id)
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY activity_sessions_delete ON public.activity_sessions
    FOR DELETE TO authenticated
    USING ((select auth.uid()) = user_id);

GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.activity_sessions TO authenticated;

-- activity_blocks
ALTER TABLE public.activity_blocks ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS activity_blocks_own ON public.activity_blocks;
DROP POLICY IF EXISTS activity_blocks_select ON public.activity_blocks;
DROP POLICY IF EXISTS activity_blocks_insert ON public.activity_blocks;
DROP POLICY IF EXISTS activity_blocks_update ON public.activity_blocks;
DROP POLICY IF EXISTS activity_blocks_delete ON public.activity_blocks;

CREATE POLICY activity_blocks_select ON public.activity_blocks
    FOR SELECT TO authenticated
    USING ((select auth.uid()) = user_id);

CREATE POLICY activity_blocks_insert ON public.activity_blocks
    FOR INSERT TO authenticated
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY activity_blocks_update ON public.activity_blocks
    FOR UPDATE TO authenticated
    USING ((select auth.uid()) = user_id)
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY activity_blocks_delete ON public.activity_blocks
    FOR DELETE TO authenticated
    USING ((select auth.uid()) = user_id);

GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.activity_blocks TO authenticated;

-- activity_strength_sets
ALTER TABLE public.activity_strength_sets ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS activity_strength_sets_own ON public.activity_strength_sets;
DROP POLICY IF EXISTS activity_strength_sets_select ON public.activity_strength_sets;
DROP POLICY IF EXISTS activity_strength_sets_insert ON public.activity_strength_sets;
DROP POLICY IF EXISTS activity_strength_sets_update ON public.activity_strength_sets;
DROP POLICY IF EXISTS activity_strength_sets_delete ON public.activity_strength_sets;

CREATE POLICY activity_strength_sets_select ON public.activity_strength_sets
    FOR SELECT TO authenticated
    USING ((select auth.uid()) = user_id);

CREATE POLICY activity_strength_sets_insert ON public.activity_strength_sets
    FOR INSERT TO authenticated
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY activity_strength_sets_update ON public.activity_strength_sets
    FOR UPDATE TO authenticated
    USING ((select auth.uid()) = user_id)
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY activity_strength_sets_delete ON public.activity_strength_sets
    FOR DELETE TO authenticated
    USING ((select auth.uid()) = user_id);

GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.activity_strength_sets TO authenticated;

-- activity_cardio_intervals
ALTER TABLE public.activity_cardio_intervals ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS activity_cardio_intervals_own ON public.activity_cardio_intervals;
DROP POLICY IF EXISTS activity_cardio_intervals_select ON public.activity_cardio_intervals;
DROP POLICY IF EXISTS activity_cardio_intervals_insert ON public.activity_cardio_intervals;
DROP POLICY IF EXISTS activity_cardio_intervals_update ON public.activity_cardio_intervals;
DROP POLICY IF EXISTS activity_cardio_intervals_delete ON public.activity_cardio_intervals;

CREATE POLICY activity_cardio_intervals_select ON public.activity_cardio_intervals
    FOR SELECT TO authenticated
    USING ((select auth.uid()) = user_id);

CREATE POLICY activity_cardio_intervals_insert ON public.activity_cardio_intervals
    FOR INSERT TO authenticated
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY activity_cardio_intervals_update ON public.activity_cardio_intervals
    FOR UPDATE TO authenticated
    USING ((select auth.uid()) = user_id)
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY activity_cardio_intervals_delete ON public.activity_cardio_intervals
    FOR DELETE TO authenticated
    USING ((select auth.uid()) = user_id);

GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.activity_cardio_intervals TO authenticated;

-- activity_templates
ALTER TABLE public.activity_templates ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS activity_templates_own ON public.activity_templates;
DROP POLICY IF EXISTS activity_templates_select ON public.activity_templates;
DROP POLICY IF EXISTS activity_templates_insert ON public.activity_templates;
DROP POLICY IF EXISTS activity_templates_update ON public.activity_templates;
DROP POLICY IF EXISTS activity_templates_delete ON public.activity_templates;

CREATE POLICY activity_templates_select ON public.activity_templates
    FOR SELECT TO authenticated
    USING ((select auth.uid()) = user_id);

CREATE POLICY activity_templates_insert ON public.activity_templates
    FOR INSERT TO authenticated
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY activity_templates_update ON public.activity_templates
    FOR UPDATE TO authenticated
    USING ((select auth.uid()) = user_id)
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY activity_templates_delete ON public.activity_templates
    FOR DELETE TO authenticated
    USING ((select auth.uid()) = user_id);

GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.activity_templates TO authenticated;

-- routines
ALTER TABLE public.routines ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS routines_own ON public.routines;
DROP POLICY IF EXISTS routines_select ON public.routines;
DROP POLICY IF EXISTS routines_insert ON public.routines;
DROP POLICY IF EXISTS routines_update ON public.routines;
DROP POLICY IF EXISTS routines_delete ON public.routines;

CREATE POLICY routines_select ON public.routines
    FOR SELECT TO authenticated
    USING ((select auth.uid()) = user_id);

CREATE POLICY routines_insert ON public.routines
    FOR INSERT TO authenticated
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY routines_update ON public.routines
    FOR UPDATE TO authenticated
    USING ((select auth.uid()) = user_id)
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY routines_delete ON public.routines
    FOR DELETE TO authenticated
    USING ((select auth.uid()) = user_id);

GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.routines TO authenticated;

-- routine_exercises
ALTER TABLE public.routine_exercises ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS routine_exercises_own ON public.routine_exercises;
DROP POLICY IF EXISTS routine_exercises_select ON public.routine_exercises;
DROP POLICY IF EXISTS routine_exercises_insert ON public.routine_exercises;
DROP POLICY IF EXISTS routine_exercises_update ON public.routine_exercises;
DROP POLICY IF EXISTS routine_exercises_delete ON public.routine_exercises;

CREATE POLICY routine_exercises_select ON public.routine_exercises
    FOR SELECT TO authenticated
    USING ((select auth.uid()) = user_id);

CREATE POLICY routine_exercises_insert ON public.routine_exercises
    FOR INSERT TO authenticated
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY routine_exercises_update ON public.routine_exercises
    FOR UPDATE TO authenticated
    USING ((select auth.uid()) = user_id)
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY routine_exercises_delete ON public.routine_exercises
    FOR DELETE TO authenticated
    USING ((select auth.uid()) = user_id);

GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.routine_exercises TO authenticated;

-- schedule_rules
ALTER TABLE public.schedule_rules ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS schedule_rules_own ON public.schedule_rules;
DROP POLICY IF EXISTS schedule_rules_select ON public.schedule_rules;
DROP POLICY IF EXISTS schedule_rules_insert ON public.schedule_rules;
DROP POLICY IF EXISTS schedule_rules_update ON public.schedule_rules;
DROP POLICY IF EXISTS schedule_rules_delete ON public.schedule_rules;

CREATE POLICY schedule_rules_select ON public.schedule_rules
    FOR SELECT TO authenticated
    USING ((select auth.uid()) = user_id);

CREATE POLICY schedule_rules_insert ON public.schedule_rules
    FOR INSERT TO authenticated
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY schedule_rules_update ON public.schedule_rules
    FOR UPDATE TO authenticated
    USING ((select auth.uid()) = user_id)
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY schedule_rules_delete ON public.schedule_rules
    FOR DELETE TO authenticated
    USING ((select auth.uid()) = user_id);

GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.schedule_rules TO authenticated;

-- schedule_occurrences
ALTER TABLE public.schedule_occurrences ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS schedule_occurrences_own ON public.schedule_occurrences;
DROP POLICY IF EXISTS schedule_occurrences_select ON public.schedule_occurrences;
DROP POLICY IF EXISTS schedule_occurrences_insert ON public.schedule_occurrences;
DROP POLICY IF EXISTS schedule_occurrences_update ON public.schedule_occurrences;
DROP POLICY IF EXISTS schedule_occurrences_delete ON public.schedule_occurrences;

CREATE POLICY schedule_occurrences_select ON public.schedule_occurrences
    FOR SELECT TO authenticated
    USING ((select auth.uid()) = user_id);

CREATE POLICY schedule_occurrences_insert ON public.schedule_occurrences
    FOR INSERT TO authenticated
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY schedule_occurrences_update ON public.schedule_occurrences
    FOR UPDATE TO authenticated
    USING ((select auth.uid()) = user_id)
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY schedule_occurrences_delete ON public.schedule_occurrences
    FOR DELETE TO authenticated
    USING ((select auth.uid()) = user_id);

GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.schedule_occurrences TO authenticated;

-- custom_exercises
ALTER TABLE public.custom_exercises ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS custom_exercises_own ON public.custom_exercises;
DROP POLICY IF EXISTS custom_exercises_select ON public.custom_exercises;
DROP POLICY IF EXISTS custom_exercises_insert ON public.custom_exercises;
DROP POLICY IF EXISTS custom_exercises_update ON public.custom_exercises;
DROP POLICY IF EXISTS custom_exercises_delete ON public.custom_exercises;

CREATE POLICY custom_exercises_select ON public.custom_exercises
    FOR SELECT TO authenticated
    USING ((select auth.uid()) = user_id);

CREATE POLICY custom_exercises_insert ON public.custom_exercises
    FOR INSERT TO authenticated
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY custom_exercises_update ON public.custom_exercises
    FOR UPDATE TO authenticated
    USING ((select auth.uid()) = user_id)
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY custom_exercises_delete ON public.custom_exercises
    FOR DELETE TO authenticated
    USING ((select auth.uid()) = user_id);

GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.custom_exercises TO authenticated;

-- custom_exercise_muscles
ALTER TABLE public.custom_exercise_muscles ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS custom_exercise_muscles_own ON public.custom_exercise_muscles;
DROP POLICY IF EXISTS custom_exercise_muscles_select ON public.custom_exercise_muscles;
DROP POLICY IF EXISTS custom_exercise_muscles_insert ON public.custom_exercise_muscles;
DROP POLICY IF EXISTS custom_exercise_muscles_update ON public.custom_exercise_muscles;
DROP POLICY IF EXISTS custom_exercise_muscles_delete ON public.custom_exercise_muscles;

CREATE POLICY custom_exercise_muscles_select ON public.custom_exercise_muscles
    FOR SELECT TO authenticated
    USING ((select auth.uid()) = user_id);

CREATE POLICY custom_exercise_muscles_insert ON public.custom_exercise_muscles
    FOR INSERT TO authenticated
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY custom_exercise_muscles_update ON public.custom_exercise_muscles
    FOR UPDATE TO authenticated
    USING ((select auth.uid()) = user_id)
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY custom_exercise_muscles_delete ON public.custom_exercise_muscles
    FOR DELETE TO authenticated
    USING ((select auth.uid()) = user_id);

GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.custom_exercise_muscles TO authenticated;

-- bodyweight_entries
ALTER TABLE public.bodyweight_entries ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS bodyweight_entries_own ON public.bodyweight_entries;
DROP POLICY IF EXISTS bodyweight_entries_select ON public.bodyweight_entries;
DROP POLICY IF EXISTS bodyweight_entries_insert ON public.bodyweight_entries;
DROP POLICY IF EXISTS bodyweight_entries_update ON public.bodyweight_entries;
DROP POLICY IF EXISTS bodyweight_entries_delete ON public.bodyweight_entries;

CREATE POLICY bodyweight_entries_select ON public.bodyweight_entries
    FOR SELECT TO authenticated
    USING ((select auth.uid()) = user_id);

CREATE POLICY bodyweight_entries_insert ON public.bodyweight_entries
    FOR INSERT TO authenticated
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY bodyweight_entries_update ON public.bodyweight_entries
    FOR UPDATE TO authenticated
    USING ((select auth.uid()) = user_id)
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY bodyweight_entries_delete ON public.bodyweight_entries
    FOR DELETE TO authenticated
    USING ((select auth.uid()) = user_id);

GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.bodyweight_entries TO authenticated;

-- measurable_goals
ALTER TABLE public.measurable_goals ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS measurable_goals_own ON public.measurable_goals;
DROP POLICY IF EXISTS measurable_goals_select ON public.measurable_goals;
DROP POLICY IF EXISTS measurable_goals_insert ON public.measurable_goals;
DROP POLICY IF EXISTS measurable_goals_update ON public.measurable_goals;
DROP POLICY IF EXISTS measurable_goals_delete ON public.measurable_goals;

CREATE POLICY measurable_goals_select ON public.measurable_goals
    FOR SELECT TO authenticated
    USING ((select auth.uid()) = user_id);

CREATE POLICY measurable_goals_insert ON public.measurable_goals
    FOR INSERT TO authenticated
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY measurable_goals_update ON public.measurable_goals
    FOR UPDATE TO authenticated
    USING ((select auth.uid()) = user_id)
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY measurable_goals_delete ON public.measurable_goals
    FOR DELETE TO authenticated
    USING ((select auth.uid()) = user_id);

GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.measurable_goals TO authenticated;

-- coach_prefs
ALTER TABLE public.coach_prefs ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS coach_prefs_own ON public.coach_prefs;
DROP POLICY IF EXISTS coach_prefs_select ON public.coach_prefs;
DROP POLICY IF EXISTS coach_prefs_insert ON public.coach_prefs;
DROP POLICY IF EXISTS coach_prefs_update ON public.coach_prefs;
DROP POLICY IF EXISTS coach_prefs_delete ON public.coach_prefs;

CREATE POLICY coach_prefs_select ON public.coach_prefs
    FOR SELECT TO authenticated
    USING ((select auth.uid()) = user_id);

CREATE POLICY coach_prefs_insert ON public.coach_prefs
    FOR INSERT TO authenticated
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY coach_prefs_update ON public.coach_prefs
    FOR UPDATE TO authenticated
    USING ((select auth.uid()) = user_id)
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY coach_prefs_delete ON public.coach_prefs
    FOR DELETE TO authenticated
    USING ((select auth.uid()) = user_id);

GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.coach_prefs TO authenticated;

-- reminder_prefs
ALTER TABLE public.reminder_prefs ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS reminder_prefs_own ON public.reminder_prefs;
DROP POLICY IF EXISTS reminder_prefs_select ON public.reminder_prefs;
DROP POLICY IF EXISTS reminder_prefs_insert ON public.reminder_prefs;
DROP POLICY IF EXISTS reminder_prefs_update ON public.reminder_prefs;
DROP POLICY IF EXISTS reminder_prefs_delete ON public.reminder_prefs;

CREATE POLICY reminder_prefs_select ON public.reminder_prefs
    FOR SELECT TO authenticated
    USING ((select auth.uid()) = user_id);

CREATE POLICY reminder_prefs_insert ON public.reminder_prefs
    FOR INSERT TO authenticated
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY reminder_prefs_update ON public.reminder_prefs
    FOR UPDATE TO authenticated
    USING ((select auth.uid()) = user_id)
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY reminder_prefs_delete ON public.reminder_prefs
    FOR DELETE TO authenticated
    USING ((select auth.uid()) = user_id);

GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.reminder_prefs TO authenticated;

-- display_prefs
ALTER TABLE public.display_prefs ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS display_prefs_own ON public.display_prefs;
DROP POLICY IF EXISTS display_prefs_select ON public.display_prefs;
DROP POLICY IF EXISTS display_prefs_insert ON public.display_prefs;
DROP POLICY IF EXISTS display_prefs_update ON public.display_prefs;
DROP POLICY IF EXISTS display_prefs_delete ON public.display_prefs;

CREATE POLICY display_prefs_select ON public.display_prefs
    FOR SELECT TO authenticated
    USING ((select auth.uid()) = user_id);

CREATE POLICY display_prefs_insert ON public.display_prefs
    FOR INSERT TO authenticated
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY display_prefs_update ON public.display_prefs
    FOR UPDATE TO authenticated
    USING ((select auth.uid()) = user_id)
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY display_prefs_delete ON public.display_prefs
    FOR DELETE TO authenticated
    USING ((select auth.uid()) = user_id);

GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.display_prefs TO authenticated;

-- account_profiles
ALTER TABLE public.account_profiles ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS account_profiles_own ON public.account_profiles;
DROP POLICY IF EXISTS account_profiles_select ON public.account_profiles;
DROP POLICY IF EXISTS account_profiles_insert ON public.account_profiles;
DROP POLICY IF EXISTS account_profiles_update ON public.account_profiles;
DROP POLICY IF EXISTS account_profiles_delete ON public.account_profiles;

CREATE POLICY account_profiles_select ON public.account_profiles
    FOR SELECT TO authenticated
    USING ((select auth.uid()) = user_id);

CREATE POLICY account_profiles_insert ON public.account_profiles
    FOR INSERT TO authenticated
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY account_profiles_update ON public.account_profiles
    FOR UPDATE TO authenticated
    USING ((select auth.uid()) = user_id)
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY account_profiles_delete ON public.account_profiles
    FOR DELETE TO authenticated
    USING ((select auth.uid()) = user_id);

GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.account_profiles TO authenticated;

-- micro_routine_checkins
ALTER TABLE public.micro_routine_checkins ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS micro_routine_checkins_own ON public.micro_routine_checkins;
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

-- program_cycles
ALTER TABLE public.program_cycles ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS program_cycles_own ON public.program_cycles;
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

-- capability_benchmarks
ALTER TABLE public.capability_benchmarks ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS capability_benchmarks_own ON public.capability_benchmarks;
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

-- Lock down the SECURITY DEFINER helper if it exists. Signature-agnostic.
DO $$
DECLARE
    fn record;
BEGIN
    FOR fn IN
        SELECT p.oid::regprocedure AS sig
        FROM pg_proc p
        JOIN pg_namespace n ON n.oid = p.pronamespace
        WHERE n.nspname = 'public'
          AND p.proname = 'rls_auto_enable'
    LOOP
        EXECUTE format('REVOKE EXECUTE ON FUNCTION %s FROM PUBLIC', fn.sig);
        IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'anon') THEN
            EXECUTE format('REVOKE EXECUTE ON FUNCTION %s FROM anon', fn.sig);
        END IF;
        IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'authenticated') THEN
            EXECUTE format('REVOKE EXECUTE ON FUNCTION %s FROM authenticated', fn.sig);
        END IF;
    END LOOP;
END
$$;

-- Pin search_path so Security Advisor function_search_path_mutable clears.
-- The live function body is:
--   if new.updated_at_ms is null then
--     new.updated_at_ms := (extract(epoch from now()) * 1000)::bigint;
--   end if;
--   return new;
-- now() and extract() live in pg_catalog, which stays searchable when
-- search_path is empty. No unqualified table or type names are used.
DO $$
DECLARE
    fn record;
BEGIN
    FOR fn IN
        SELECT p.oid::regprocedure AS sig
        FROM pg_proc p
        JOIN pg_namespace n ON n.oid = p.pronamespace
        WHERE n.nspname = 'public'
          AND p.proname = 'set_updated_at_ms'
    LOOP
        EXECUTE format('ALTER FUNCTION %s SET search_path = %L', fn.sig, '');
    END LOOP;
END
$$;
