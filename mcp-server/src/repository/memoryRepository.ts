import type {
  ExerciseRecord,
  GymEquipmentRecord,
  GymRecord,
  HistorySetRow,
  ProgramCycleRecord,
  ProgramProposalRecord,
  ProgramProposalVersionRecord,
  ProgramSnapshot,
} from '../domain/types.js';
import { parseEquipment, parseLoadType } from '../domain/types.js';
import { AssignedProgramImmutableError, NotFoundError } from './errors.js';
import type { MemorySeed, TemperRepository } from './port.js';

function clone<T>(value: T): T {
  return structuredClone(value);
}

export class MemoryTemperRepository implements TemperRepository {
  readonly adapterKind = 'memory' as const;
  readonly userId: string;

  private gyms: GymRecord[];
  private exercises: ExerciseRecord[];
  private history: HistorySetRow[];
  private cycles: ProgramCycleRecord[];
  private equipment: GymEquipmentRecord[];
  private proposals = new Map<string, ProgramProposalRecord>();
  private versions = new Map<string, ProgramProposalVersionRecord[]>();

  constructor(seed: MemorySeed) {
    this.userId = seed.userId;
    this.gyms = clone(seed.gyms);
    this.exercises = clone(seed.exercises);
    this.cycles = clone(seed.programCycles);
    this.equipment = clone(seed.gymEquipment);
    this.history = flattenHistory(seed);
  }

  async listGyms(): Promise<GymRecord[]> {
    return clone(this.gyms.filter((gym) => gym.archivedAtMs === null).sort((a, b) => a.sortOrder - b.sortOrder));
  }

  async listExercises(): Promise<ExerciseRecord[]> {
    return clone(this.exercises);
  }

  async getExercise(exerciseId: string): Promise<ExerciseRecord | undefined> {
    const found = this.exercises.find((exercise) => exercise.id === exerciseId);
    return found ? clone(found) : undefined;
  }

  async listHistorySets(exerciseId?: string): Promise<HistorySetRow[]> {
    const rows = exerciseId
      ? this.history.filter((row) => row.exerciseId === exerciseId)
      : this.history;
    return clone(rows);
  }

  async listProgramCycles(): Promise<ProgramCycleRecord[]> {
    return clone(this.cycles);
  }

  async getProgramCycle(cycleId: string): Promise<ProgramCycleRecord | undefined> {
    const found = this.cycles.find((cycle) => cycle.id === cycleId);
    return found ? clone(found) : undefined;
  }

  async listGymEquipment(): Promise<GymEquipmentRecord[]> {
    return clone(this.equipment);
  }

  async listProposals(): Promise<ProgramProposalRecord[]> {
    return clone([...this.proposals.values()]);
  }

  async getProposal(proposalId: string): Promise<ProgramProposalRecord | undefined> {
    const found = this.proposals.get(proposalId);
    return found ? clone(found) : undefined;
  }

  async getProposalVersion(
    proposalId: string,
    version: number,
  ): Promise<ProgramProposalVersionRecord | undefined> {
    const found = this.versions.get(proposalId)?.find((row) => row.version === version);
    return found ? clone(found) : undefined;
  }

  async listProposalVersions(proposalId: string): Promise<ProgramProposalVersionRecord[]> {
    return clone(this.versions.get(proposalId) ?? []);
  }

  async insertProposal(input: {
    id: string;
    name: string;
    snapshot: ProgramSnapshot;
    summary: string;
    nowMs: number;
  }): Promise<ProgramProposalVersionRecord> {
    await this.assertNotAssigned(input.id);
    if (this.proposals.has(input.id)) {
      throw new AssignedProgramImmutableError(input.id);
    }
    const proposal: ProgramProposalRecord = {
      id: input.id,
      name: input.name,
      status: 'DRAFT',
      currentVersion: 1,
      createdAtMs: input.nowMs,
      updatedAtMs: input.nowMs,
    };
    const version: ProgramProposalVersionRecord = {
      proposalId: input.id,
      version: 1,
      summary: input.summary,
      snapshot: clone(input.snapshot),
      createdAtMs: input.nowMs,
      createdBy: 'chat',
    };
    this.proposals.set(input.id, proposal);
    this.versions.set(input.id, [version]);
    return clone(version);
  }

  async appendProposalVersion(input: {
    proposalId: string;
    snapshot: ProgramSnapshot;
    summary: string;
    nowMs: number;
  }): Promise<ProgramProposalVersionRecord> {
    await this.assertNotAssigned(input.proposalId);
    const proposal = this.proposals.get(input.proposalId);
    if (!proposal) {
      throw new NotFoundError('proposal', input.proposalId);
    }
    if (proposal.status !== 'DRAFT') {
      throw new AssignedProgramImmutableError(input.proposalId);
    }
    const nextVersion = proposal.currentVersion + 1;
    const version: ProgramProposalVersionRecord = {
      proposalId: input.proposalId,
      version: nextVersion,
      summary: input.summary,
      snapshot: clone(input.snapshot),
      createdAtMs: input.nowMs,
      createdBy: 'chat',
    };
    const existing = this.versions.get(input.proposalId) ?? [];
    this.versions.set(input.proposalId, [...existing, version]);
    this.proposals.set(input.proposalId, {
      ...proposal,
      name: input.snapshot.name,
      currentVersion: nextVersion,
      updatedAtMs: input.nowMs,
    });
    return clone(version);
  }

  /** Test helper: assigned cycles stay byte-identical after proposal writes. */
  snapshotAssignedCycles(): ProgramCycleRecord[] {
    return clone(this.cycles);
  }

  private async assertNotAssigned(programId: string): Promise<void> {
    const cycle = this.cycles.find((row) => row.id === programId);
    if (cycle && (cycle.status === 'ACTIVE' || cycle.status === 'COMPLETED')) {
      throw new AssignedProgramImmutableError(programId);
    }
  }
}

function flattenHistory(seed: MemorySeed): HistorySetRow[] {
  const sessions = new Map(seed.workoutSessions.map((row) => [row.id, row]));
  const fromLogs: HistorySetRow[] = seed.setLogs.flatMap((set) => {
    const session = sessions.get(set.sessionId);
    if (!session || session.finishedAt === null) return [];
    return [
      {
        setId: set.id,
        sessionId: set.sessionId,
        exerciseId: set.exerciseId,
        gymId: session.gymId,
        weightKg: set.weightKg,
        reps: set.reps,
        rpe: set.rpe,
        isWarmup: set.isWarmup,
        completedAt: set.completedAt,
        durationSeconds: set.durationSeconds,
        source: 'set_logs' as const,
      },
    ];
  });

  const blocks = new Map(seed.activityBlocks.map((row) => [row.id, row]));
  const activitySessions = new Map(seed.activitySessions.map((row) => [row.id, row]));
  const fromActivity: HistorySetRow[] = seed.activityStrengthSets.flatMap((set) => {
    const block = blocks.get(set.blockId);
    if (!block?.sessionId || !block.exerciseId) return [];
    const session = activitySessions.get(block.sessionId);
    if (!session || session.status !== 'COMPLETED') return [];
    return [
      {
        setId: set.id,
        sessionId: session.id,
        exerciseId: block.exerciseId,
        gymId: session.gymId,
        weightKg: set.weightKg,
        reps: set.reps,
        rpe: set.rpe,
        isWarmup: set.isWarmup,
        completedAt: set.completedAtMs,
        durationSeconds: null,
        source: 'activity_strength_sets' as const,
      },
    ];
  });

  return [...fromLogs, ...fromActivity];
}

export function customExerciseFromRemote(row: {
  id: string;
  name: string;
  muscle_group: string;
  notes: string;
  equipment: string;
  load_type: string;
  movement_key: string | null;
  image_key: string | null;
  name_key: string;
}): ExerciseRecord {
  return {
    id: row.id,
    name: row.name,
    muscleGroup: row.muscle_group,
    notes: row.notes,
    isCustom: true,
    equipment: parseEquipment(row.equipment),
    loadType: parseLoadType(row.load_type),
    movementKey: row.movement_key,
    imageKey: row.image_key,
    nameKey: row.name_key,
    primaryMuscle: row.muscle_group,
  };
}
