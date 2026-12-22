import type {
  ActivityBlockRecord,
  ActivitySessionRecord,
  ActivityStrengthSetRecord,
  ExerciseRecord,
  GymEquipmentRecord,
  GymRecord,
  HistorySetRow,
  ProgramCycleRecord,
  ProgramProposalRecord,
  ProgramProposalVersionRecord,
  ProgramSnapshot,
  SetLogRecord,
  WorkoutSessionRecord,
} from '../domain/types.js';

export interface TemperRepository {
  readonly userId: string;
  readonly adapterKind: 'memory' | 'supabase';

  listGyms(): Promise<GymRecord[]>;
  listExercises(): Promise<ExerciseRecord[]>;
  getExercise(exerciseId: string): Promise<ExerciseRecord | undefined>;
  listHistorySets(exerciseId?: string): Promise<HistorySetRow[]>;
  listProgramCycles(): Promise<ProgramCycleRecord[]>;
  getProgramCycle(cycleId: string): Promise<ProgramCycleRecord | undefined>;
  listGymEquipment(): Promise<GymEquipmentRecord[]>;

  listProposals(): Promise<ProgramProposalRecord[]>;
  getProposal(proposalId: string): Promise<ProgramProposalRecord | undefined>;
  getProposalVersion(
    proposalId: string,
    version: number,
  ): Promise<ProgramProposalVersionRecord | undefined>;
  listProposalVersions(proposalId: string): Promise<ProgramProposalVersionRecord[]>;

  /**
   * Insert a new draft proposal at version 1. Never writes `program_cycles`.
   */
  insertProposal(input: {
    id: string;
    name: string;
    snapshot: ProgramSnapshot;
    summary: string;
    nowMs: number;
  }): Promise<ProgramProposalVersionRecord>;

  /**
   * Append version n+1. Never mutates an earlier version or an assigned cycle.
   */
  appendProposalVersion(input: {
    proposalId: string;
    snapshot: ProgramSnapshot;
    summary: string;
    nowMs: number;
  }): Promise<ProgramProposalVersionRecord>;
}

export interface MemorySeed {
  userId: string;
  nowMs: number;
  gyms: GymRecord[];
  exercises: ExerciseRecord[];
  workoutSessions: WorkoutSessionRecord[];
  setLogs: SetLogRecord[];
  activitySessions: ActivitySessionRecord[];
  activityBlocks: ActivityBlockRecord[];
  activityStrengthSets: ActivityStrengthSetRecord[];
  programCycles: ProgramCycleRecord[];
  gymEquipment: GymEquipmentRecord[];
}
