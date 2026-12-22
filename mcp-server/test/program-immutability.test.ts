import { beforeEach, describe, expect, it } from 'vitest';
import { MemoryTemperRepository } from '../src/repository/memoryRepository.js';
import { ownerSeed } from '../src/seed/ownerSeed.js';
import {
  programDiff,
  programEdit,
  programList,
  programPreview,
  programPropose,
} from '../src/tools/handlers.js';

describe('proposal writes and assigned-program immutability', () => {
  let repo: MemoryTemperRepository;

  beforeEach(() => {
    repo = new MemoryTemperRepository(ownerSeed());
  });

  it('lists the assigned cycle and later drafts', async () => {
    const before = await programList(repo);
    const assigned = (before.data as { assigned: Array<{ id: string; status: string }> }).assigned;
    expect(assigned.some((row) => row.id === 'cycle-kinobody-assigned' && row.status === 'ACTIVE')).toBe(true);

    const proposed = await programPropose(repo, {
      name: '12-week Cotrelle A/B',
      startEpochDay: 20_454,
      defaultGymId: 'gym-af-contrelle',
    });
    expect(proposed.ok).toBe(true);
    const after = await programList(repo);
    const drafts = (after.data as { drafts: Array<{ name: string; currentVersion: number }> }).drafts;
    expect(drafts).toHaveLength(1);
    expect(drafts[0]?.currentVersion).toBe(1);
  });

  it('builds a 12-week preview with deload weeks 4/8/12 and gym names', async () => {
    const proposed = await programPropose(repo, {
      name: 'Preview cycle',
      startEpochDay: 20_454,
      defaultGymId: 'gym-af-contrelle',
      gymByWeekday: { FRIDAY: 'gym-af-weston' },
    });
    const preview = (proposed.data as { preview: string; snapshot: { deloadWeeks: number[]; days: Array<{ weekIndex: number; weekKind: string; weekday: string; plannedGymId: string | null }> } });
    expect(preview.snapshot.deloadWeeks).toEqual([4, 8, 12]);
    expect(preview.preview).toContain('Week 4 (deload)');
    expect(preview.preview).toContain('Week 8 (deload)');
    expect(preview.preview).toContain('Week 12 (deload)');
    expect(preview.preview).toContain('Anytime Fitness Cotrelle');
    expect(preview.preview).toContain('Anytime Fitness Weston');
    const week4 = preview.snapshot.days.filter((day) => day.weekIndex === 4);
    expect(week4.every((day) => day.weekKind === 'deload')).toBe(true);
    const friday = preview.snapshot.days.find((day) => day.weekIndex === 1 && day.weekday === 'FRIDAY');
    expect(friday?.plannedGymId).toBe('gym-af-weston');
  });

  it('creates version n+1 on edit and diffs the two drafts', async () => {
    const proposed = await programPropose(repo, {
      name: 'Editable draft',
      startEpochDay: 20_454,
      defaultGymId: 'gym-af-contrelle',
    });
    const proposalId = (proposed.data as { proposalId: string }).proposalId;
    const edited = await programEdit(repo, {
      proposalId,
      edit: { swapGym: { weekday: 'FRIDAY', gymId: 'gym-af-weston' } },
    });
    expect(edited.ok).toBe(true);
    expect((edited.data as { version: number }).version).toBe(2);

    const v1 = await repo.getProposalVersion(proposalId, 1);
    const v2 = await repo.getProposalVersion(proposalId, 2);
    expect(v1?.snapshot.days.find((day) => day.weekday === 'FRIDAY')?.plannedGymId).toBe('gym-af-contrelle');
    expect(v2?.snapshot.days.find((day) => day.weekday === 'FRIDAY')?.plannedGymId).toBe('gym-af-weston');

    const diff = await programDiff(repo, { proposalId, fromVersion: 1, toVersion: 2 });
    expect(diff.ok).toBe(true);
    expect(diff.text).toContain('gym-af-contrelle');
    expect(diff.text).toContain('gym-af-weston');

    const preview = await programPreview(repo, { proposalId, version: 2 });
    expect(preview.text).toContain('draft version 2');
  });

  it('refuses every proposal write that targets an assigned program cycle', async () => {
    const assignedBefore = repo.snapshotAssignedCycles();
    const editAssigned = await programEdit(repo, {
      proposalId: 'cycle-kinobody-assigned',
      edit: { name: 'Hijacked' },
    });
    expect(editAssigned.ok).toBe(false);
    expect(editAssigned.error?.code).toBe('ASSIGNED_PROGRAM_IMMUTABLE');

    await expect(
      repo.insertProposal({
        id: 'cycle-kinobody-assigned',
        name: 'Hijacked',
        snapshot: {
          name: 'Hijacked',
          splitKind: 'KINOBODY_AB',
          weeks: 12,
          startEpochDay: 1,
          historyScope: 'SHARED',
          deloadWeeks: [4, 8, 12],
          days: [],
        },
        summary: 'nope',
        nowMs: 1,
      }),
    ).rejects.toMatchObject({ code: 'ASSIGNED_PROGRAM_IMMUTABLE' });

    await expect(
      repo.appendProposalVersion({
        proposalId: 'cycle-kinobody-assigned',
        snapshot: {
          name: 'Hijacked',
          splitKind: 'KINOBODY_AB',
          weeks: 12,
          startEpochDay: 1,
          historyScope: 'SHARED',
          deloadWeeks: [4, 8, 12],
          days: [],
        },
        summary: 'nope',
        nowMs: 2,
      }),
    ).rejects.toMatchObject({ code: 'ASSIGNED_PROGRAM_IMMUTABLE' });

    expect(repo.snapshotAssignedCycles()).toEqual(assignedBefore);
    const cycle = await repo.getProgramCycle('cycle-kinobody-assigned');
    expect(cycle?.name).toBe('Kinobody A/B — assigned');
    expect(cycle?.status).toBe('ACTIVE');
  });

  it('flags equipment that is missing at the planned gym', async () => {
    const proposed = await programPropose(repo, {
      name: 'Home attempt',
      startEpochDay: 20_454,
      defaultGymId: 'gym-home',
    });
    const preview = (proposed.data as { preview: string }).preview;
    expect(preview).toContain('[not in gym inventory]');
  });
});
