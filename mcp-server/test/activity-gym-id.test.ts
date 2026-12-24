import { describe, expect, it } from 'vitest';
import { SupabaseTemperRepository } from '../src/repository/supabaseRepository.js';
import { SEED_USER_ID } from '../src/seed/ownerSeed.js';
import { historyExerciseByGym, historyPrs } from '../src/tools/handlers.js';

function fakeClient(rowsByTable: Record<string, Array<Record<string, unknown>>>) {
  return {
    from(table: string) {
      const builder: Record<string, unknown> = {};
      const chain = () => builder;
      builder.select = () => chain();
      builder.eq = () => chain();
      builder.is = () => chain();
      builder.then = (resolve: (value: unknown) => unknown) =>
        Promise.resolve(resolve({ data: rowsByTable[table] ?? [], error: null }));
      return builder;
    },
  };
}

function historyRows(gymId: string | null) {
  return {
    gyms: [
      {
        id: 'gym-af-contrelle',
        user_id: SEED_USER_ID,
        name: 'Anytime Fitness Cotrelle',
        short_name: 'Cotrelle',
        badge: 'AF',
        sort_order: 1,
        archived_at_ms: null,
        created_at_ms: 1,
        updated_at_ms: 1,
      },
      {
        id: 'gym-af-weston',
        user_id: SEED_USER_ID,
        name: 'Anytime Fitness Weston',
        short_name: 'Weston',
        badge: 'AF',
        sort_order: 2,
        archived_at_ms: null,
        created_at_ms: 1,
        updated_at_ms: 1,
      },
    ],
    custom_exercises: [],
    workout_sessions: [],
    set_logs: [],
    activity_sessions: [
      {
        id: 'activity-1',
        user_id: SEED_USER_ID,
        status: 'COMPLETED',
        gym_id: gymId,
        deleted_at_ms: null,
      },
    ],
    activity_blocks: [
      {
        id: 'block-1',
        user_id: SEED_USER_ID,
        session_id: 'activity-1',
        exercise_id: 'ex-machine-chest-press',
        deleted_at_ms: null,
      },
    ],
    activity_strength_sets: [
      {
        id: 'set-1',
        user_id: SEED_USER_ID,
        block_id: 'block-1',
        weight_kg: 70,
        reps: 8,
        rpe: 8,
        is_warmup: false,
        completed_at_ms: 100,
        deleted_at_ms: null,
      },
    ],
  };
}

describe('activity_sessions.gym_id history reads', () => {
  it('reads a non-null activity session gym_id into gym-scoped history and PRs', async () => {
    const repo = new SupabaseTemperRepository({
      url: 'https://example.supabase.co',
      key: 'anon',
      accessToken: 'user-token',
      userId: SEED_USER_ID,
      usingServiceRole: false,
      client: fakeClient(historyRows('gym-af-contrelle')) as never,
    });

    const sets = await repo.listHistorySets('ex-machine-chest-press');
    expect(sets).toHaveLength(1);
    expect(sets[0]?.gymId).toBe('gym-af-contrelle');

    const atCotrelle = await historyExerciseByGym(repo, {
      exerciseId: 'ex-machine-chest-press',
      gymId: 'gym-af-contrelle',
    });
    const atWeston = await historyExerciseByGym(repo, {
      exerciseId: 'ex-machine-chest-press',
      gymId: 'gym-af-weston',
    });
    expect((atCotrelle.data as { sets: unknown[] }).sets).toHaveLength(1);
    expect((atWeston.data as { sets: unknown[] }).sets).toHaveLength(0);

    const prs = await historyPrs(repo, { gymId: 'gym-af-contrelle', exerciseId: 'ex-machine-chest-press' });
    expect(prs.ok).toBe(true);
    expect(JSON.stringify(prs.data)).toContain('gym-af-contrelle');
  });

  it('treats a null activity session gym_id as unassigned machine history', async () => {
    const repo = new SupabaseTemperRepository({
      url: 'https://example.supabase.co',
      key: 'anon',
      accessToken: 'user-token',
      userId: SEED_USER_ID,
      usingServiceRole: false,
      client: fakeClient(historyRows(null)) as never,
    });

    const sets = await repo.listHistorySets('ex-machine-chest-press');
    expect(sets[0]?.gymId).toBeNull();

    const atCotrelle = await historyExerciseByGym(repo, {
      exerciseId: 'ex-machine-chest-press',
      gymId: 'gym-af-contrelle',
    });
    expect((atCotrelle.data as { sets: unknown[] }).sets).toHaveLength(0);

    const prs = await historyPrs(repo, { gymId: 'gym-af-contrelle', exerciseId: 'ex-machine-chest-press' });
    expect(prs.ok).toBe(true);
    expect(JSON.stringify(prs.data)).not.toContain('"weightKg":70');
  });
});
