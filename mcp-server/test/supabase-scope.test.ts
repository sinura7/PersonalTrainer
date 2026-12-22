import { describe, expect, it } from 'vitest';
import { assertUserScope, SupabaseTemperRepository } from '../src/repository/supabaseRepository.js';
import { SEED_USER_ID } from '../src/seed/ownerSeed.js';

function fakeClient(handler: (table: string, filters: Array<{ op: string; column: string; value: unknown }>) => unknown) {
  return {
    from(table: string) {
      const filters: Array<{ op: string; column: string; value: unknown }> = [];
      const builder: Record<string, unknown> = {};
      const chain = () => builder;
      builder.select = () => chain();
      builder.insert = async (row: unknown) => {
        handler(table, filters);
        capturedWrites.push({ table, row });
        return { error: null };
      };
      builder.update = () => chain();
      builder.eq = (column: string, value: unknown) => {
        filters.push({ op: 'eq', column, value });
        return chain();
      };
      builder.is = (column: string, value: unknown) => {
        filters.push({ op: 'is', column, value });
        return chain();
      };
      builder.then = (resolve: (value: unknown) => unknown) => {
        const data = handler(table, filters);
        return Promise.resolve(resolve({ data, error: null }));
      };
      return builder;
    },
  };
}

const capturedWrites: Array<{ table: string; row: unknown }> = [];

describe('Supabase adapter user scoping', () => {
  it('requires every query filter list to include Allen user_id', () => {
    expect(() => assertUserScope([{ column: 'id', value: 'x' }], SEED_USER_ID)).toThrow(/user_id/);
    expect(() =>
      assertUserScope([{ column: 'user_id', value: SEED_USER_ID }], SEED_USER_ID),
    ).not.toThrow();
  });

  it('filters program_cycles by user_id and never writes that table on propose', async () => {
    capturedWrites.length = 0;
    const seen: Array<{ table: string; filters: Array<{ column: string; value: unknown }> }> = [];
    const client = fakeClient((table, filters) => {
      seen.push({ table, filters: filters.map((filter) => ({ column: filter.column, value: filter.value })) });
      if (table === 'program_cycles') {
        return [
          {
            id: 'cycle-kinobody-assigned',
            user_id: SEED_USER_ID,
            name: 'Kinobody A/B — assigned',
            split_kind: 'KINOBODY_AB',
            start_epoch_day: 20454,
            weeks: 12,
            current_week: 1,
            block_index: 1,
            is_deload: false,
            history_scope: 'PER_GYM',
            gym_id: 'gym-af-contrelle',
            status: 'ACTIVE',
            created_at_ms: 1,
            updated_at_ms: 1,
            deleted_at_ms: null,
          },
        ];
      }
      return [];
    });

    const repo = new SupabaseTemperRepository({
      url: 'https://example.supabase.co',
      key: 'anon',
      accessToken: 'user-token',
      userId: SEED_USER_ID,
      usingServiceRole: false,
      client: client as never,
    });

    const cycles = await repo.listProgramCycles();
    expect(cycles[0]?.id).toBe('cycle-kinobody-assigned');
    expect(seen.some((entry) => entry.table === 'program_cycles')).toBe(true);
    for (const entry of seen) {
      expect(entry.filters.some((filter) => filter.column === 'user_id' && filter.value === SEED_USER_ID)).toBe(
        true,
      );
    }

    await repo.insertProposal({
      id: 'proposal-1',
      name: 'Draft',
      snapshot: {
        name: 'Draft',
        splitKind: 'KINOBODY_AB',
        weeks: 12,
        startEpochDay: 1,
        historyScope: 'PER_GYM',
        deloadWeeks: [4, 8, 12],
        days: [],
      },
      summary: 'Initial draft',
      nowMs: 10,
    });
    expect(capturedWrites.map((write) => write.table)).toEqual([
      'program_proposals',
      'program_proposal_versions',
    ]);
    expect(capturedWrites.some((write) => write.table === 'program_cycles')).toBe(false);
    const proposalRow = capturedWrites[0]?.row as { user_id: string };
    expect(proposalRow.user_id).toBe(SEED_USER_ID);
  });

  it('does not put the service role key on the repository surface', () => {
    const repo = new SupabaseTemperRepository({
      url: 'https://example.supabase.co',
      key: 'service-role-secret',
      accessToken: 'service-role-secret',
      userId: SEED_USER_ID,
      usingServiceRole: true,
      client: fakeClient(() => []) as never,
    });
    expect(JSON.stringify(repo)).not.toContain('service-role-secret');
    expect(repo.usesServiceRole()).toBe(true);
    expect(repo.userId).toBe(SEED_USER_ID);
  });
});
