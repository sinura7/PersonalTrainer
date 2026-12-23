-- Temper Phase 1 / Phase 5: read-only RLS and advisor verification.
-- Safe to paste into the Supabase SQL editor. This script does not CREATE,
-- ALTER, DROP, GRANT, REVOKE, INSERT, UPDATE, or DELETE.
--
-- Every statement in this file is self-contained and can run on its own.
--
-- Checks:
--   1. Every currently synced public table exists and has RLS enabled.
--   2. Every synced table has SELECT / INSERT / UPDATE / DELETE policies
--      scoped TO authenticated, using (select auth.uid()) = user_id,
--      with UPDATE carrying both USING and WITH CHECK, and no auth.role().
--      Postgres stores that predicate as ( SELECT auth.uid() AS uid) = user_id
--      in pg_policies.qual and pg_policies.with_check. The check accepts both
--      the written form and that stored form, and rejects a bare auth.uid().
--   3. authenticated has SELECT, INSERT, UPDATE, and DELETE on every synced
--      table. RLS without those GRANTs still blocks PostgREST.
--   4. No SECURITY DEFINER function in public is executable by anon or
--      authenticated.
--   5. public.set_updated_at_ms, if present, has a fixed search_path.
--   6. Required indexes: (user_id, updated_at_ms) on every synced table
--      that stores updated_at_ms, and (user_id, gym_id) on program_cycles.
--
-- Run after docs/supabase/phase-1-account-sync-ddl.sql and
-- docs/supabase/harden-account-sync-rls.sql have been applied on the
-- rehearsal project, and again on the live project iefnyqwjjctrssmtpndj
-- after the owner approves that apply. Then run the Supabase security and
-- performance advisors and record both results.

WITH synced_tables(table_name) AS (
    VALUES
        ('activity_sessions'),
        ('activity_blocks'),
        ('activity_strength_sets'),
        ('activity_cardio_intervals'),
        ('schedule_rules'),
        ('schedule_occurrences'),
        ('routines'),
        ('routine_exercises'),
        ('activity_templates'),
        ('custom_exercises'),
        ('custom_exercise_muscles'),
        ('bodyweight_entries'),
        ('measurable_goals'),
        ('coach_prefs'),
        ('reminder_prefs'),
        ('display_prefs'),
        ('account_profiles'),
        ('micro_routine_checkins'),
        ('program_cycles'),
        ('capability_benchmarks')
),
table_state AS (
    SELECT
        s.table_name,
        c.oid AS table_oid,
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
                WHEN pol.cmd = 'SELECT' THEN
                    (
                        pol.using_expr ILIKE '%select auth.uid()%'
                        OR pol.using_expr ILIKE '%SELECT auth.uid() AS uid%'
                    )
                    AND pol.using_expr ILIKE '%user_id%'
                    AND regexp_replace(
                            regexp_replace(lower(pol.using_expr), '\s+', ' ', 'g'),
                            'select auth\.uid\(\)( as uid)?',
                            '',
                            'g'
                        ) NOT ILIKE '%auth.uid()%'
                WHEN pol.cmd = 'INSERT' THEN
                    (
                        pol.check_expr ILIKE '%select auth.uid()%'
                        OR pol.check_expr ILIKE '%SELECT auth.uid() AS uid%'
                    )
                    AND pol.check_expr ILIKE '%user_id%'
                    AND regexp_replace(
                            regexp_replace(lower(pol.check_expr), '\s+', ' ', 'g'),
                            'select auth\.uid\(\)( as uid)?',
                            '',
                            'g'
                        ) NOT ILIKE '%auth.uid()%'
                WHEN pol.cmd = 'UPDATE' THEN
                    (
                        pol.using_expr ILIKE '%select auth.uid()%'
                        OR pol.using_expr ILIKE '%SELECT auth.uid() AS uid%'
                    )
                    AND pol.using_expr ILIKE '%user_id%'
                    AND regexp_replace(
                            regexp_replace(lower(pol.using_expr), '\s+', ' ', 'g'),
                            'select auth\.uid\(\)( as uid)?',
                            '',
                            'g'
                        ) NOT ILIKE '%auth.uid()%'
                    AND (
                        pol.check_expr ILIKE '%select auth.uid()%'
                        OR pol.check_expr ILIKE '%SELECT auth.uid() AS uid%'
                    )
                    AND pol.check_expr ILIKE '%user_id%'
                    AND regexp_replace(
                            regexp_replace(lower(pol.check_expr), '\s+', ' ', 'g'),
                            'select auth\.uid\(\)( as uid)?',
                            '',
                            'g'
                        ) NOT ILIKE '%auth.uid()%'
                WHEN pol.cmd = 'DELETE' THEN
                    (
                        pol.using_expr ILIKE '%select auth.uid()%'
                        OR pol.using_expr ILIKE '%SELECT auth.uid() AS uid%'
                    )
                    AND pol.using_expr ILIKE '%user_id%'
                    AND regexp_replace(
                            regexp_replace(lower(pol.using_expr), '\s+', ' ', 'g'),
                            'select auth\.uid\(\)( as uid)?',
                            '',
                            'g'
                        ) NOT ILIKE '%auth.uid()%'
                ELSE false
            END
        ) AS expressions_ok
    FROM table_state t
    LEFT JOIN policies pol ON pol.table_name = t.table_name
    GROUP BY t.table_name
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
grant_checks AS (
    SELECT
        t.table_name,
        CASE
            WHEN t.table_oid IS NULL THEN false
            ELSE
                has_table_privilege('authenticated', t.table_oid, 'SELECT')
                AND has_table_privilege('authenticated', t.table_oid, 'INSERT')
                AND has_table_privilege('authenticated', t.table_oid, 'UPDATE')
                AND has_table_privilege('authenticated', t.table_oid, 'DELETE')
        END AS authenticated_grants
    FROM table_state t
),
table_report AS (
    SELECT
        t.table_name,
        t.table_exists,
        t.rls_enabled,
        COALESCE(pc.select_count, 0) = 1
            AND COALESCE(pc.insert_count, 0) = 1
            AND COALESCE(pc.update_count, 0) = 1
            AND COALESCE(pc.delete_count, 0) = 1 AS four_policies,
        COALESCE(pc.all_authenticated, false) AS authenticated_only,
        COALESCE(pc.no_auth_role, false) AS no_auth_role,
        COALESCE(pc.expressions_ok, false) AS expressions_ok,
        COALESCE(gc.authenticated_grants, false) AS authenticated_grants,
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
            AND COALESCE(gc.authenticated_grants, false)
            AND ic.has_user_updated_idx
            AND ic.has_user_gym_idx
        ) AS pass
    FROM table_state t
    LEFT JOIN policy_checks pc ON pc.table_name = t.table_name
    LEFT JOIN index_checks ic ON ic.table_name = t.table_name
    LEFT JOIN grant_checks gc ON gc.table_name = t.table_name
)
SELECT
    table_name,
    table_exists,
    rls_enabled,
    four_policies,
    authenticated_only,
    no_auth_role,
    expressions_ok,
    authenticated_grants,
    has_user_updated_idx,
    has_user_gym_idx,
    CASE WHEN pass THEN 'PASS' ELSE 'FAIL' END AS result
FROM table_report
ORDER BY table_name;

-- SECURITY DEFINER exposure. Zero rows is the passing result.
-- Self-contained: does not read a CTE from the previous statement.
SELECT
    n.nspname AS schema_name,
    p.proname AS function_name,
    pg_get_function_identity_arguments(p.oid) AS args,
    'FAIL' AS result
FROM pg_proc p
JOIN pg_namespace n ON n.oid = p.pronamespace
WHERE n.nspname = 'public'
  AND p.prosecdef
  AND (
        has_function_privilege('anon', p.oid, 'EXECUTE')
        OR has_function_privilege('authenticated', p.oid, 'EXECUTE')
      )
ORDER BY function_name, args;

-- set_updated_at_ms search_path. Zero rows is the passing result.
-- A missing function also passes: there is nothing to pin.
SELECT
    n.nspname AS schema_name,
    p.proname AS function_name,
    p.proconfig,
    'FAIL' AS result
FROM pg_proc p
JOIN pg_namespace n ON n.oid = p.pronamespace
WHERE n.nspname = 'public'
  AND p.proname = 'set_updated_at_ms'
  AND (
        p.proconfig IS NULL
        OR NOT EXISTS (
            SELECT 1
            FROM unnest(p.proconfig) AS cfg
            WHERE cfg ILIKE 'search_path=%'
        )
      );

-- Fail the editor run when any required check is red.
DO $$
DECLARE
    failed_tables integer;
    missing_grants integer;
    exposed_definers integer;
    mutable_search_path integer;
BEGIN
    WITH synced_tables(table_name) AS (
        VALUES
            ('activity_sessions'),
            ('activity_blocks'),
            ('activity_strength_sets'),
            ('activity_cardio_intervals'),
            ('schedule_rules'),
            ('schedule_occurrences'),
            ('routines'),
            ('routine_exercises'),
            ('activity_templates'),
            ('custom_exercises'),
            ('custom_exercise_muscles'),
            ('bodyweight_entries'),
            ('measurable_goals'),
            ('coach_prefs'),
            ('reminder_prefs'),
            ('display_prefs'),
            ('account_profiles'),
            ('micro_routine_checkins'),
            ('program_cycles'),
            ('capability_benchmarks')
    ),
    table_state AS (
        SELECT
            s.table_name,
            c.oid AS table_oid,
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
                    WHEN pol.cmd = 'SELECT' THEN
                        (
                            pol.using_expr ILIKE '%select auth.uid()%'
                            OR pol.using_expr ILIKE '%SELECT auth.uid() AS uid%'
                        )
                        AND pol.using_expr ILIKE '%user_id%'
                        AND regexp_replace(
                                regexp_replace(lower(pol.using_expr), '\s+', ' ', 'g'),
                                'select auth\.uid\(\)( as uid)?',
                                '',
                                'g'
                            ) NOT ILIKE '%auth.uid()%'
                    WHEN pol.cmd = 'INSERT' THEN
                        (
                            pol.check_expr ILIKE '%select auth.uid()%'
                            OR pol.check_expr ILIKE '%SELECT auth.uid() AS uid%'
                        )
                        AND pol.check_expr ILIKE '%user_id%'
                        AND regexp_replace(
                                regexp_replace(lower(pol.check_expr), '\s+', ' ', 'g'),
                                'select auth\.uid\(\)( as uid)?',
                                '',
                                'g'
                            ) NOT ILIKE '%auth.uid()%'
                    WHEN pol.cmd = 'UPDATE' THEN
                        (
                            pol.using_expr ILIKE '%select auth.uid()%'
                            OR pol.using_expr ILIKE '%SELECT auth.uid() AS uid%'
                        )
                        AND pol.using_expr ILIKE '%user_id%'
                        AND regexp_replace(
                                regexp_replace(lower(pol.using_expr), '\s+', ' ', 'g'),
                                'select auth\.uid\(\)( as uid)?',
                                '',
                                'g'
                            ) NOT ILIKE '%auth.uid()%'
                        AND (
                            pol.check_expr ILIKE '%select auth.uid()%'
                            OR pol.check_expr ILIKE '%SELECT auth.uid() AS uid%'
                        )
                        AND pol.check_expr ILIKE '%user_id%'
                        AND regexp_replace(
                                regexp_replace(lower(pol.check_expr), '\s+', ' ', 'g'),
                                'select auth\.uid\(\)( as uid)?',
                                '',
                                'g'
                            ) NOT ILIKE '%auth.uid()%'
                    WHEN pol.cmd = 'DELETE' THEN
                        (
                            pol.using_expr ILIKE '%select auth.uid()%'
                            OR pol.using_expr ILIKE '%SELECT auth.uid() AS uid%'
                        )
                        AND pol.using_expr ILIKE '%user_id%'
                        AND regexp_replace(
                                regexp_replace(lower(pol.using_expr), '\s+', ' ', 'g'),
                                'select auth\.uid\(\)( as uid)?',
                                '',
                                'g'
                            ) NOT ILIKE '%auth.uid()%'
                    ELSE false
                END
            ) AS expressions_ok
        FROM table_state t
        LEFT JOIN policies pol ON pol.table_name = t.table_name
        GROUP BY t.table_name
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
    ),
    grant_checks AS (
        SELECT
            t.table_name,
            CASE
                WHEN t.table_oid IS NULL THEN false
                ELSE
                    has_table_privilege('authenticated', t.table_oid, 'SELECT')
                    AND has_table_privilege('authenticated', t.table_oid, 'INSERT')
                    AND has_table_privilege('authenticated', t.table_oid, 'UPDATE')
                    AND has_table_privilege('authenticated', t.table_oid, 'DELETE')
            END AS authenticated_grants
        FROM table_state t
    )
    SELECT
        COUNT(*) FILTER (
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
            )
        ),
        COUNT(*) FILTER (WHERE NOT COALESCE(gc.authenticated_grants, false))
    INTO failed_tables, missing_grants
    FROM table_state t
    LEFT JOIN policy_checks pc ON pc.table_name = t.table_name
    LEFT JOIN index_checks ic ON ic.table_name = t.table_name
    LEFT JOIN grant_checks gc ON gc.table_name = t.table_name;

    SELECT COUNT(*) INTO exposed_definers
    FROM pg_proc p
    JOIN pg_namespace n ON n.oid = p.pronamespace
    WHERE n.nspname = 'public'
      AND p.prosecdef
      AND (
            has_function_privilege('anon', p.oid, 'EXECUTE')
            OR has_function_privilege('authenticated', p.oid, 'EXECUTE')
          );

    SELECT COUNT(*) INTO mutable_search_path
    FROM pg_proc p
    JOIN pg_namespace n ON n.oid = p.pronamespace
    WHERE n.nspname = 'public'
      AND p.proname = 'set_updated_at_ms'
      AND (
            p.proconfig IS NULL
            OR NOT EXISTS (
                SELECT 1
                FROM unnest(p.proconfig) AS cfg
                WHERE cfg ILIKE 'search_path=%'
            )
          );

    IF failed_tables > 0
        OR missing_grants > 0
        OR exposed_definers > 0
        OR mutable_search_path > 0 THEN
        RAISE EXCEPTION
            'Phase 1 RLS verification failed: % table check(s) failed, % table(s) missing authenticated SELECT/INSERT/UPDATE/DELETE grants, % SECURITY DEFINER function(s) exposed to anon/authenticated, % function(s) with mutable search_path',
            failed_tables,
            missing_grants,
            exposed_definers,
            mutable_search_path;
    END IF;
END
$$;
