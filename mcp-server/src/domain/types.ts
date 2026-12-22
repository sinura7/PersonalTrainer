/** Equipment types stored on Temper exercises (`EquipmentType` in ExerciseTraits.kt). */
export const EQUIPMENT_TYPES = [
  'BARBELL',
  'DUMBBELL',
  'CABLE',
  'MACHINE',
  'SMITH',
  'KETTLEBELL',
  'BAND',
  'BODYWEIGHT',
  'HYPER_PRO',
  'OTHER',
] as const;

export type EquipmentType = (typeof EQUIPMENT_TYPES)[number];

export const LOAD_TYPES = [
  'EXTERNAL',
  'STACK',
  'BODYWEIGHT',
  'BODYWEIGHT_PLUS',
  'ASSISTED',
] as const;

export type LoadType = (typeof LOAD_TYPES)[number];

export type LoadClass = 'LOADED' | 'BODYWEIGHT' | 'BODYWEIGHT_ADDED' | 'BODYWEIGHT_ASSISTED';

export type ProgramSplitKind = 'KINOBODY_AB';
export type ProgramHistoryScope = 'SHARED' | 'PER_GYM';
/** Phase 1 `program_cycles.status` values. ACTIVE is the assigned live cycle. */
export type ProgramCycleStatus = 'ACTIVE' | 'COMPLETED' | 'ARCHIVED';
export type ProposalStatus = 'DRAFT';
export type WeekKind = 'loading' | 'deload';
export type Weekday = 'MONDAY' | 'TUESDAY' | 'WEDNESDAY' | 'THURSDAY' | 'FRIDAY' | 'SATURDAY' | 'SUNDAY';

export interface GymRecord {
  id: string;
  name: string;
  shortName: string;
  badge: string;
  sortOrder: number;
  archivedAtMs: number | null;
  createdAtMs: number;
  updatedAtMs: number;
}

export interface ExerciseRecord {
  id: string;
  name: string;
  muscleGroup: string;
  notes: string;
  isCustom: boolean;
  equipment: EquipmentType;
  loadType: LoadType;
  movementKey: string | null;
  imageKey: string | null;
  nameKey: string;
  primaryMuscle: string | null;
}

export interface WorkoutSessionRecord {
  id: string;
  routineId: string | null;
  routineName: string | null;
  date: number;
  notes: string;
  durationMinutes: number;
  startedAt: number;
  finishedAt: number | null;
  gymId: string | null;
}

export interface SetLogRecord {
  id: string;
  sessionId: string;
  exerciseId: string;
  setNumber: number;
  weightKg: number;
  reps: number;
  rpe: number | null;
  isWarmup: boolean;
  completedAt: number;
  durationSeconds: number | null;
}

export interface ActivitySessionRecord {
  id: string;
  status: string;
  title: string;
  performedStartInstantMs: number;
  gymId: string | null;
}

export interface ActivityBlockRecord {
  id: string;
  sessionId: string | null;
  exerciseId: string | null;
  equipment: string | null;
  loadType: string | null;
}

export interface ActivityStrengthSetRecord {
  id: string;
  blockId: string;
  setNumber: number;
  weightKg: number;
  reps: number;
  rpe: number | null;
  isWarmup: boolean;
  completedAtMs: number;
}

export interface ProgramCycleRecord {
  id: string;
  name: string;
  splitKind: ProgramSplitKind;
  startEpochDay: number;
  weeks: number;
  currentWeek: number;
  blockIndex: number;
  isDeload: boolean;
  historyScope: ProgramHistoryScope;
  gymId: string | null;
  status: ProgramCycleStatus;
  createdAtMs: number;
  updatedAtMs: number;
}

export interface GymEquipmentRecord {
  gymId: string;
  exerciseId: string;
  available: boolean;
  machineName: string | null;
}

export interface HistorySetRow {
  setId: string;
  sessionId: string;
  exerciseId: string;
  gymId: string | null;
  weightKg: number;
  reps: number;
  rpe: number | null;
  isWarmup: boolean;
  completedAt: number;
  durationSeconds: number | null;
  source: 'set_logs' | 'activity_strength_sets';
}

export interface ProgramDayExercise {
  exerciseId: string;
  exerciseName: string;
  equipment: EquipmentType;
  targetSets: number;
  targetReps: number;
  targetSeconds: number | null;
  restSeconds: number;
  targetWeightKg: number | null;
  availableAtGym: boolean;
}

export interface ProgramDayPlan {
  weekIndex: number;
  weekday: Weekday;
  weekKind: WeekKind;
  routineName: string;
  plannedGymId: string | null;
  plannedGymName: string | null;
  exercises: ProgramDayExercise[];
}

export interface ProgramSnapshot {
  name: string;
  splitKind: ProgramSplitKind;
  weeks: number;
  startEpochDay: number;
  historyScope: ProgramHistoryScope;
  deloadWeeks: number[];
  days: ProgramDayPlan[];
}

export interface ProgramProposalRecord {
  id: string;
  name: string;
  status: ProposalStatus;
  currentVersion: number;
  createdAtMs: number;
  updatedAtMs: number;
}

export interface ProgramProposalVersionRecord {
  proposalId: string;
  version: number;
  summary: string;
  snapshot: ProgramSnapshot;
  createdAtMs: number;
  createdBy: 'chat';
}

export function parseEquipment(raw: string | null | undefined): EquipmentType {
  if (raw && (EQUIPMENT_TYPES as readonly string[]).includes(raw)) {
    return raw as EquipmentType;
  }
  return 'OTHER';
}

export function parseLoadType(raw: string | null | undefined): LoadType {
  if (raw && (LOAD_TYPES as readonly string[]).includes(raw)) {
    return raw as LoadType;
  }
  return 'EXTERNAL';
}

export function loadClassOf(loadType: LoadType | null): LoadClass {
  switch (loadType) {
    case 'EXTERNAL':
    case 'STACK':
    case null:
      return 'LOADED';
    case 'BODYWEIGHT':
      return 'BODYWEIGHT';
    case 'BODYWEIGHT_PLUS':
      return 'BODYWEIGHT_ADDED';
    case 'ASSISTED':
      return 'BODYWEIGHT_ASSISTED';
    default: {
      const exhaustive: never = loadType;
      return exhaustive;
    }
  }
}
