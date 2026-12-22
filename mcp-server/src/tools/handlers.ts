import { randomUUID } from 'node:crypto';
import { bests } from '../domain/personalRecords.js';
import {
  isGymSpecific,
  recordBucket,
  setVisibleAtGym,
} from '../domain/gymScope.js';
import { CATALOG_SEARCH_TERMS } from '../seed/catalog.generated.js';
import {
  loadClassOf,
  type HistorySetRow,
  type Weekday,
} from '../domain/types.js';
import { applyProgramEdit, generateProgramSnapshot, type ProgramEdit, type ProposeInput } from '../programs/generate.js';
import { diffProgramSnapshots, renderProgramDiff } from '../programs/diff.js';
import { renderProgramPreview } from '../programs/preview.js';
import { AssignedProgramImmutableError, NotFoundError, TemperMcpError } from '../repository/errors.js';
import type { TemperRepository } from '../repository/port.js';

export interface ToolResult {
  ok: boolean;
  data?: unknown;
  text: string;
  error?: { code: string; message: string };
}

function ok(data: unknown, text: string): ToolResult {
  return { ok: true, data, text };
}

function fail(error: unknown): ToolResult {
  if (error instanceof TemperMcpError) {
    return { ok: false, text: error.message, error: { code: error.code, message: error.message } };
  }
  const message = error instanceof Error ? error.message : String(error);
  return { ok: false, text: message, error: { code: 'TOOL_ERROR', message } };
}

export async function gymList(repo: TemperRepository): Promise<ToolResult> {
  try {
    const gyms = await repo.listGyms();
    const cotrelle = gyms.find((gym) => gym.id === 'gym-af-contrelle');
    if (!cotrelle || cotrelle.name !== 'Anytime Fitness Cotrelle') {
      throw new TemperMcpError(
        'GYM_SEED',
        'gym-af-contrelle must keep display name Anytime Fitness Cotrelle.',
      );
    }
    return ok(
      { gyms },
      gyms.map((gym) => `${gym.id}  ${gym.name} (${gym.badge})`).join('\n'),
    );
  } catch (error) {
    return fail(error);
  }
}

export async function exerciseSearch(
  repo: TemperRepository,
  input: { query?: string; equipment?: string; limit?: number },
): Promise<ToolResult> {
  try {
    const query = (input.query ?? '').trim().toLowerCase();
    const limit = input.limit ?? 20;
    const exercises = await repo.listExercises();
    const matches = exercises.filter((exercise) => {
      if (input.equipment && exercise.equipment !== input.equipment) return false;
      if (!query) return true;
      const terms = CATALOG_SEARCH_TERMS[exercise.id] ?? [];
      const haystack = [exercise.id, exercise.name, exercise.muscleGroup, exercise.nameKey, ...terms]
        .join(' ')
        .toLowerCase();
      return haystack.includes(query);
    });
    const sliced = matches.slice(0, limit);
    return ok(
      { count: matches.length, exercises: sliced },
      sliced
        .map((exercise) => `${exercise.id}  ${exercise.name}  [${exercise.equipment}]`)
        .join('\n') || 'No exercises matched.',
    );
  } catch (error) {
    return fail(error);
  }
}

export async function historyExerciseByGym(
  repo: TemperRepository,
  input: { exerciseId: string; gymId: string; includeWarmups?: boolean },
): Promise<ToolResult> {
  try {
    const exercise = await repo.getExercise(input.exerciseId);
    if (!exercise) throw new NotFoundError('exercise', input.exerciseId);
    const gyms = await repo.listGyms();
    const gym = gyms.find((row) => row.id === input.gymId);
    if (!gym) throw new NotFoundError('gym', input.gymId);

    const rows = (await repo.listHistorySets(exercise.id))
      .filter((row) => input.includeWarmups || !row.isWarmup)
      .filter((row) => setVisibleAtGym(exercise.equipment, row.gymId, input.gymId))
      .sort((a, b) => a.completedAt - b.completedAt);

    const scope = isGymSpecific(exercise.equipment) ? 'AtGym' : 'Shared';
    return ok(
      {
        exerciseId: exercise.id,
        exerciseName: exercise.name,
        equipment: exercise.equipment,
        gymId: gym.id,
        gymName: gym.name,
        scope,
        sets: rows,
      },
      [
        `${exercise.name} at ${gym.name} (${scope})`,
        ...rows.map(
          (row) =>
            `${row.completedAt}  gym=${row.gymId ?? 'unassigned'}  ${row.weightKg} kg × ${row.reps}`,
        ),
      ].join('\n'),
    );
  } catch (error) {
    return fail(error);
  }
}

export async function historyPrs(
  repo: TemperRepository,
  input: { gymId?: string; exerciseId?: string },
): Promise<ToolResult> {
  try {
    const gyms = await repo.listGyms();
    if (input.gymId && !gyms.some((gym) => gym.id === input.gymId)) {
      throw new NotFoundError('gym', input.gymId);
    }
    const exercises = await repo.listExercises();
    const exerciseById = new Map(exercises.map((exercise) => [exercise.id, exercise]));
    const sets = (await repo.listHistorySets(input.exerciseId)).filter((row) => !row.isWarmup);

    type Bucket = {
      exerciseId: string;
      bucket: string | null;
      sets: HistorySetRow[];
    };
    const buckets = new Map<string, Bucket>();
    for (const set of sets) {
      const exercise = exerciseById.get(set.exerciseId);
      if (!exercise) continue;
      const bucket = recordBucket(exercise.equipment, set.gymId);
      // Named-gym PR lists include that gym's machine bucket plus shared free-weight PRs.
      // Unassigned machine history (bucket null) never enters a named gym.
      if (input.gymId) {
        const machineBucket = isGymSpecific(exercise.equipment);
        if (machineBucket && bucket !== input.gymId) continue;
        if (!machineBucket && bucket !== 'shared') continue;
      }
      const key = `${set.exerciseId}::${bucket ?? 'unassigned'}`;
      const existing = buckets.get(key);
      if (existing) existing.sets.push(set);
      else buckets.set(key, { exerciseId: set.exerciseId, bucket, sets: [set] });
    }

    const records = [...buckets.values()].map((bucket) => {
      const exercise = exerciseById.get(bucket.exerciseId);
      const loadClass = loadClassOf(exercise?.loadType ?? 'EXTERNAL');
      return {
        exerciseId: bucket.exerciseId,
        exerciseName: exercise?.name ?? bucket.exerciseId,
        equipment: exercise?.equipment ?? 'OTHER',
        bucket: bucket.bucket,
        records: bests(
          bucket.sets.map((set) => ({
            setId: set.setId,
            sessionId: set.sessionId,
            weightKg: set.weightKg,
            reps: set.reps,
            completedAt: set.completedAt,
          })),
          loadClass,
        ),
      };
    });

    return ok(
      { gymId: input.gymId ?? null, records },
      records
        .map((row) => {
          const weight = row.records.WEIGHT?.value ?? row.records.REPS?.value;
          return `${row.exerciseName}  bucket=${row.bucket ?? 'unassigned'}  best=${weight ?? '—'}`;
        })
        .join('\n') || 'No records.',
    );
  } catch (error) {
    return fail(error);
  }
}

export async function programList(repo: TemperRepository): Promise<ToolResult> {
  try {
    const [cycles, proposals] = await Promise.all([repo.listProgramCycles(), repo.listProposals()]);
    const assigned = cycles.map((cycle) => ({
      id: cycle.id,
      kind: 'assigned_cycle' as const,
      name: cycle.name,
      status: cycle.status,
      weeks: cycle.weeks,
      currentWeek: cycle.currentWeek,
      gymId: cycle.gymId,
      historyScope: cycle.historyScope,
    }));
    const drafts = proposals.map((proposal) => ({
      id: proposal.id,
      kind: 'draft_proposal' as const,
      name: proposal.name,
      status: proposal.status,
      currentVersion: proposal.currentVersion,
    }));
    return ok(
      { assigned, drafts },
      [
        ...assigned.map((row) => `ASSIGNED  ${row.id}  ${row.name}  ${row.status}`),
        ...drafts.map((row) => `DRAFT     ${row.id}  ${row.name}  v${row.currentVersion}`),
      ].join('\n') || 'No programs.',
    );
  } catch (error) {
    return fail(error);
  }
}

export async function programPropose(
  repo: TemperRepository,
  input: ProposeInput,
): Promise<ToolResult> {
  try {
    const [exercises, gyms, equipment] = await Promise.all([
      repo.listExercises(),
      repo.listGyms(),
      repo.listGymEquipment(),
    ]);
    const snapshot = generateProgramSnapshot(input, exercises, gyms, equipment);
    const id = `proposal-${randomUUID()}`;
    const version = await repo.insertProposal({
      id,
      name: snapshot.name,
      snapshot,
      summary: 'Initial draft',
      nowMs: Date.now(),
    });
    const preview = renderProgramPreview(snapshot, version.version);
    return ok(
      {
        proposalId: id,
        version: version.version,
        snapshot,
        preview,
      },
      preview,
    );
  } catch (error) {
    return fail(error);
  }
}

export async function programEdit(
  repo: TemperRepository,
  input: { proposalId: string; edit: ProgramEdit },
): Promise<ToolResult> {
  try {
    const cycle = await repo.getProgramCycle(input.proposalId);
    if (cycle && (cycle.status === 'ACTIVE' || cycle.status === 'COMPLETED')) {
      throw new AssignedProgramImmutableError(input.proposalId);
    }
    const proposal = await repo.getProposal(input.proposalId);
    if (!proposal) throw new NotFoundError('proposal', input.proposalId);
    const current = await repo.getProposalVersion(proposal.id, proposal.currentVersion);
    if (!current) throw new NotFoundError('proposal version', `${proposal.id}@${proposal.currentVersion}`);

    const [exercises, gyms, equipment] = await Promise.all([
      repo.listExercises(),
      repo.listGyms(),
      repo.listGymEquipment(),
    ]);
    const applied = applyProgramEdit(current.snapshot, input.edit, exercises, gyms, equipment);
    const version = await repo.appendProposalVersion({
      proposalId: proposal.id,
      snapshot: applied.snapshot,
      summary: applied.summary,
      nowMs: Date.now(),
    });
    const preview = renderProgramPreview(applied.snapshot, version.version);
    return ok(
      {
        proposalId: proposal.id,
        version: version.version,
        summary: applied.summary,
        snapshot: applied.snapshot,
        preview,
      },
      `Version ${version.version}: ${applied.summary}\n\n${preview}`,
    );
  } catch (error) {
    return fail(error);
  }
}

export async function programPreview(
  repo: TemperRepository,
  input: { proposalId: string; version?: number },
): Promise<ToolResult> {
  try {
    const proposal = await repo.getProposal(input.proposalId);
    if (!proposal) throw new NotFoundError('proposal', input.proposalId);
    const versionNumber = input.version ?? proposal.currentVersion;
    const version = await repo.getProposalVersion(proposal.id, versionNumber);
    if (!version) throw new NotFoundError('proposal version', `${proposal.id}@${versionNumber}`);
    const preview = renderProgramPreview(version.snapshot, version.version);
    return ok({ proposalId: proposal.id, version: version.version, snapshot: version.snapshot, preview }, preview);
  } catch (error) {
    return fail(error);
  }
}

export async function programDiff(
  repo: TemperRepository,
  input: {
    proposalId: string;
    fromVersion: number;
    toVersion?: number;
    againstAssignedCycleId?: string;
  },
): Promise<ToolResult> {
  try {
    const from = await repo.getProposalVersion(input.proposalId, input.fromVersion);
    if (!from) throw new NotFoundError('proposal version', `${input.proposalId}@${input.fromVersion}`);

    if (input.againstAssignedCycleId) {
      const cycle = await repo.getProgramCycle(input.againstAssignedCycleId);
      if (!cycle) throw new NotFoundError('program cycle', input.againstAssignedCycleId);
      const assignedSummary = {
        name: cycle.name,
        splitKind: cycle.splitKind,
        weeks: cycle.weeks,
        startEpochDay: cycle.startEpochDay,
        historyScope: cycle.historyScope,
        deloadWeeks: [4, 8, 12].filter((week) => week <= cycle.weeks),
        days: [],
      };
      const entries = diffProgramSnapshots(assignedSummary, from.snapshot);
      return ok(
        { from: `cycle:${cycle.id}`, to: `${from.proposalId}@${from.version}`, entries },
        renderProgramDiff(entries),
      );
    }

    const toVersion = input.toVersion ?? from.version;
    const to = await repo.getProposalVersion(input.proposalId, toVersion);
    if (!to) throw new NotFoundError('proposal version', `${input.proposalId}@${toVersion}`);
    const entries = diffProgramSnapshots(from.snapshot, to.snapshot);
    return ok(
      { from: `${from.proposalId}@${from.version}`, to: `${to.proposalId}@${to.version}`, entries },
      renderProgramDiff(entries),
    );
  } catch (error) {
    return fail(error);
  }
}

export const WEEKDAYS: Weekday[] = [
  'MONDAY',
  'TUESDAY',
  'WEDNESDAY',
  'THURSDAY',
  'FRIDAY',
  'SATURDAY',
  'SUNDAY',
];
