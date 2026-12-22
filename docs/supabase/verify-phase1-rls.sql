-- Temper Phase 1 / Phase 5: read-only RLS and advisor verification.
-- Safe to paste into the Supabase SQL editor. This script does not CREATE,
-- ALTER, DROP, GRANT, REVOKE, INSERT, UPDATE, or DELETE.
--
-- Checks:
--   1. Every currently synced public table exists and has RLS enabled.
--   2. Phase 1 tables have SELECT / INSERT / UPDATE / DELETE policies
--      scoped TO authenticated, using (select auth.uid()) = user_id,
--      with UPDATE carrying both USING and WITH CHECK, and no auth.role().
--   3. Older synced tables still have authenticated policies keyed to
--      auth.uid() and user_id, and do not use auth.role().
--   4. No SECURITY DEFINER function in public is executable by anon or
--      authenticated.
--   5. Required indexes: (user_id, updated_at_ms) on every synced table
--      that stores updated_at_ms, and (user_id, gym_id) on program_cycles.
--
-- Run after docs/supabase/phase-1-account-sync-ddl.sql has been applied
-- on the rehearsal project, and again on the live project
-- iefnyqwjjctrssmtpndj after the owner approves that apply.
-- Then run the Supabase security advisors and record both results.

WITH synced_tables(table_name, phase1) AS (
    VALUES
        ('activity_sessions', false),
        ('activity_blocks', false),
        ('activity_strength_sets', false),
        ('activity_cardio_intervals', false),
        ('schedule_rules', false),
        ('schedule_occurrences', false),
        ('routines', false),
        ('routine_exercises', false),
        ('activity_templates', false),
        ('custom_exercises', false),
        ('custom_exercise_muscles', false),
        ('bodyweight_entries', false),
        ('measurable_goals', false),
        ('coach_prefs', false),
        ('reminder_prefs', false),
        ('display_prefs', false),
        ('account_profiles', false),
        ('micro_routine_checkins', true),
        ('program_cycles', true),
        ('capability_benchmarks', true)
),
table_state AS (
    SELECT
        s.table_name,
        s.phase1,
        c.oid IS NOT NULL AS table_exists,
        COALESCE(c.relrowsecurity, false) AS rls_enabled
    FROM synced_tables s
    LEFT JOIN pg_namespace n ON n.nspname = 'public'
    LEFT JOIN pg_class c
        ON c.relnamespace = n.oid
       AND c.relname = s.table_name
       AND c.relkind = 'r'
),
policies AS (
    SELECT
        p.tablename AS table_name,
        p.policyname,
        p.cmd,
        p.roles,
        COALESCE(p.qual, '') AS using_expr,
        COALESCE(p.with_check, '') AS check_expr
    FROM pg_policies p
    WHERE p.schemaname = 'public'
),
policy_checks AS (
    SELECT
        t.table_name,
        t.phase1,
        COUNT(*) FILTER (WHERE pol.cmd = 'SELECT') AS select_count,
        COUNT(*) FILTER (WHERE pol.cmd = 'INSERT') AS insert_count,
        COUNT(*) FILTER (WHERE pol.cmd = 'UPDATE') AS update_count,
        COUNT(*) FILTER (WHERE pol.cmd = 'DELETE') AS delete_count,
        BOOL_AND(
            pol.roles = ARRAY['authenticated']::name[]
        ) AS all_authenticated,
        BOOL_AND(
            pol.using_expr NOT ILIKE '%auth.role()%'
            AND pol.check_expr NOT ILIKE '%auth.role()%'
        ) AS no_auth_role,
        BOOL_AND(
            CASE
                WHEN t.phase1 AND pol.cmd = 'SELECT' THEN
                    pol.using_expr ILIKE '%select auth.uid()%'
                    AND pol.using_expr ILIKE '%user_id%'
                WHEN t.phase1 AND pol.cmd = 'INSERT' THEN
                    pol.check_expr ILIKE '%select auth.uid()%'
                    AND pol.check_expr ILIKE '%user_id%'
                WHEN t.phase1 AND pol.cmd = 'UPDATE' THEN
                    pol.using_expr ILIKE '%select auth.uid()%'
                    AND pol.using_expr ILIKE '%user_id%'
                    AND pol.check_expr ILIKE '%select auth.uid()%'
                    AND pol.check_expr ILIKE '%user_id%'
                WHEN t.phase1 AND pol.cmd = 'DELETE' THEN
                    pol.using_expr ILIKE '%select auth.uid()%'
                    AND pol.using_expr ILIKE '%user_id%'
                WHEN NOT t.phase1 AND pol.cmd IN ('SELECT', 'DELETE') THEN
                    pol.using_expr ILIKE '%auth.uid()%'
                    AND pol.using_expr ILIKE '%user_id%'
                WHEN NOT t.phase1 AND pol.cmd = 'INSERT' THEN
                    pol.check_expr ILIKE '%auth.uid()%'
                    AND pol.check_expr ILIKE '%user_id%'
                WHEN NOT t.phase1 AND pol.cmd = 'UPDATE' THEN
                    pol.using_expr ILIKE '%auth.uid()%'
                    AND pol.using_expr ILIKE '%user_id%'
                    AND pol.check_expr ILIKE '%auth.uid()%'
                    AND pol.check_expr ILIKE '%user_id%'
                ELSE false
            END
        ) AS expressions_ok
    FROM table_state t
    LEFT JOIN policies pol ON pol.table_name = t.table_name
    GROUP BY t.table_name, t.phase1
),
index_defs AS (
    SELECT
        tablename AS table_name,
        indexdef
    FROM pg_indexes
    WHERE schemaname = 'public'
),
index_checks AS (
    SELECT
        t.table_name,
        EXISTS (
            SELECT 1
            FROM index_defs i
            WHERE i.table_name = t.table_name
              AND i.indexdef ILIKE '%user_id%'
              AND (
                    i.indexdef ILIKE '%updated_at_ms%'
                    OR i.indexdef ILIKE '%updated_at%'
                  )
        ) AS has_user_updated_idx,
        CASE
            WHEN t.table_name = 'program_cycles' THEN EXISTS (
                SELECT 1
                FROM index_defs i
                WHERE i.table_name = t.table_name
                  AND i.indexdef ILIKE '%user_id%'
                  AND i.indexdef ILIKE '%gym_id%'
            )
            ELSE true
        END AS has_user_gym_idx
    FROM table_state t
),
definer_exposed AS (
    SELECT
        n.nspname AS schema_name,
        p.proname AS function_name,
        pg_get_function_identity_arguments(p.oid) AS args
    FROM pg_proc p
    JOIN pg_namespace n ON n.oid = p.pronamespace
    WHERE n.nspname = 'public'
      AND p.prosecdef
      AND (
            has_function_privilege('anon', p.oid, 'EXECUTE')
            OR has_function_privilege('authenticated', p.oid, 'EXECUTE')
          )
),
table_report AS (
    SELECT
        t.table_name,
        t.phase1,
        t.table_exists,
        t.rls_enabled,
        COALESCE(pc.select_count, 0) = 1
            AND COALESCE(pc.insert_count, 0) = 1
            AND COALESCE(pc.update_count, 0) = 1
            AND COALESCE(pc.delete_count, 0) = 1 AS four_policies,
        COALESCE(pc.all_authenticated, false) AS authenticated_only,
        COALESCE(pc.no_auth_role, false) AS no_auth_role,
        COALESCE(pc.expressions_ok, false) AS expressions_ok,
        ic.has_user_updated_idx,
        ic.has_user_gym_idx,
        (
            t.table_exists
            AND t.rls_enabled
            AND COALESCE(pc.select_count, 0) = 1
            AND COALESCE(pc.insert_count, 0) = 1
            AND COALESCE(pc.update_count, 0) = 1
            AND COALESCE(pc.delete_count, 0) = 1
            AND COALESCE(pc.all_authenticated, false)
            AND COALESCE(pc.no_auth_role, false)
            AND COALESCE(pc.expressions_ok, false)
            AND ic.has_user_updated_idx
            AND ic.has_user_gym_idx
        ) AS pass
    FROM table_state t
    LEFT JOIN policy_checks pc ON pc.table_name = t.table_name
    LEFT JOIN index_checks ic ON ic.table_name = t.table_name
)
SELECT
    table_name,
    CASE WHEN phase1 THEN 'phase1' ELSE 'prior' END AS lane,
    table_exists,
    rls_enabled,
    four_policies,
    authenticated_only,
    no_auth_role,
    expressions_ok,
    has_user_updated_idx,
    has_user_gym_idx,
    CASE WHEN pass THEN 'PASS' ELSE 'FAIL' END AS result
FROM table_report
ORDER BY phase1 DESC, table_name;

-- SECURITY DEFINER exposure. Zero rows is the passing result.
SELECT
    schema_name,
    function_name,
    args,
    'FAIL' AS result
FROM definer_exposed
ORDER BY function_name, args;

-- Fail the editor run when any required check is red.
DO $$
DECLARE
    failed_tables integer;
    exposed_definers integer;
BEGIN
    WITH synced_tables(table_name, phase1) AS (
        VALUES
            ('activity_sessions', false),
            ('activity_blocks', false),
            ('activity_strength_sets', false),
            ('activity_cardio_intervals', false),
            ('schedule_rules', false),
            ('schedule_occurrences', false),
            ('routines', false),
            ('routine_exercises', false),
            ('activity_templates', false),
            ('custom_exercises', false),
            ('custom_exercise_muscles', false),
            ('bodyweight_entries', false),
            ('measurable_goals', false),
            ('coach_prefs', false),
            ('reminder_prefs', false),
            ('display_prefs', false),
            ('account_profiles', false),
            ('micro_routine_checkins', true),
            ('program_cycles', true),
            ('capability_benchmarks', true)
    ),
    table_state AS (
        SELECT
            s.table_name,
            s.phase1,
            c.oid IS NOT NULL AS table_exists,
            COALESCE(c.relrowsecurity, false) AS rls_enabled
        FROM synced_tables s
        LEFT JOIN pg_namespace n ON n.nspname = 'public'
        LEFT JOIN pg_class c
            ON c.relnamespace = n.oid
           AND c.relname = s.table_name
           AND c.relkind = 'r'
    ),
    policies AS (
        SELECT
            p.tablename AS table_name,
            p.cmd,
            p.roles,
            COALESCE(p.qual, '') AS using_expr,
            COALESCE(p.with_check, '') AS check_expr
        FROM pg_policies p
        WHERE p.schemaname = 'public'
    ),
    policy_checks AS (
        SELECT
            t.table_name,
            COUNT(*) FILTER (WHERE pol.cmd = 'SELECT') AS select_count,
            COUNT(*) FILTER (WHERE pol.cmd = 'INSERT') AS insert_count,
            COUNT(*) FILTER (WHERE pol.cmd = 'UPDATE') AS update_count,
            COUNT(*) FILTER (WHERE pol.cmd = 'DELETE') AS delete_count,
            BOOL_AND(pol.roles = ARRAY['authenticated']::name[]) AS all_authenticated,
            BOOL_AND(
                pol.using_expr NOT ILIKE '%auth.role()%'
                AND pol.check_expr NOT ILIKE '%auth.role()%'
            ) AS no_auth_role,
            BOOL_AND(
                CASE
                    WHEN t.phase1 AND pol.cmd = 'SELECT' THEN
                        pol.using_expr ILIKE '%select auth.uid()%'
                        AND pol.using_expr ILIKE '%user_id%'
                    WHEN t.phase1 AND pol.cmd = 'INSERT' THEN
                        pol.check_expr ILIKE '%select auth.uid()%'
                        AND pol.check_expr ILIKE '%user_id%'
                    WHEN t.phase1 AND pol.cmd = 'UPDATE' THEN
                        pol.using_expr ILIKE '%select auth.uid()%'
                        AND pol.using_expr ILIKE '%user_id%'
                        AND pol.check_expr ILIKE '%select auth.uid()%'
                        AND pol.check_expr ILIKE '%user_id%'
                    WHEN t.phase1 AND pol.cmd = 'DELETE' THEN
                        pol.using_expr ILIKE '%select auth.uid()%'
                        AND pol.using_expr ILIKE '%user_id%'
                    WHEN NOT t.phase1 AND pol.cmd IN ('SELECT', 'DELETE') THEN
                        pol.using_expr ILIKE '%auth.uid()%'
                        AND pol.using_expr ILIKE '%user_id%'
                    WHEN NOT t.phase1 AND pol.cmd = 'INSERT' THEN
                        pol.check_expr ILIKE '%auth.uid()%'
                        AND pol.check_expr ILIKE '%user_id%'
                    WHEN NOT t.phase1 AND pol.cmd = 'UPDATE' THEN
                        pol.using_expr ILIKE '%auth.uid()%'
                        AND pol.using_expr ILIKE '%user_id%'
                        AND pol.check_expr ILIKE '%auth.uid()%'
                        AND pol.check_expr ILIKE '%user_id%'
                    ELSE false
                END
            ) AS expressions_ok
        FROM table_state t
        LEFT JOIN policies pol ON pol.table_name = t.table_name
        GROUP BY t.table_name, t.phase1
    ),
    index_checks AS (
        SELECT
            t.table_name,
            EXISTS (
                SELECT 1
                FROM pg_indexes i
                WHERE i.schemaname = 'public'
                  AND i.tablename = t.table_name
                  AND i.indexdef ILIKE '%user_id%'
                  AND (
                        i.indexdef ILIKE '%updated_at_ms%'
                        OR i.indexdef ILIKE '%updated_at%'
                      )
            ) AS has_user_updated_idx,
            CASE
                WHEN t.table_name = 'program_cycles' THEN EXISTS (
                    SELECT 1
                    FROM pg_indexes i
                    WHERE i.schemaname = 'public'
                      AND i.tablename = t.table_name
                      AND i.indexdef ILIKE '%user_id%'
                      AND i.indexdef ILIKE '%gym_id%'
                )
                ELSE true
            END AS has_user_gym_idx
        FROM table_state t
    )
    SELECT COUNT(*) INTO failed_tables
    FROM table_state t
    LEFT JOIN policy_checks pc ON pc.table_name = t.table_name
    LEFT JOIN index_checks ic ON ic.table_name = t.table_name
    WHERE NOT (
        t.table_exists
        AND t.rls_enabled
        AND COALESCE(pc.select_count, 0) = 1
        AND COALESCE(pc.insert_count, 0) = 1
        AND COALESCE(pc.update_count, 0) = 1
        AND COALESCE(pc.delete_count, 0) = 1
        AND COALESCE(pc.all_authenticated, false)
        AND COALESCE(pc.no_auth_role, false)
        AND COALESCE(pc.expressions_ok, false)
        AND ic.has_user_updated_idx
        AND ic.has_user_gym_idx
    );

    SELECT COUNT(*) INTO exposed_definers
    FROM pg_proc p
    JOIN pg_namespace n ON n.oid = p.pronamespace
    WHERE n.nspname = 'public'
      AND p.prosecdef
      AND (
            has_function_privilege('anon', p.oid, 'EXECUTE')
            OR has_function_privilege('authenticated', p.oid, 'EXECUTE')
          );

    IF failed_tables > 0 OR exposed_definers > 0 THEN
        RAISE EXCEPTION
            'Phase 1 RLS verification failed: % table check(s) failed, % SECURITY DEFINER function(s) exposed to anon/authenticated',
            failed_tables,
            exposed_definers;
    END IF;
END
$$;
