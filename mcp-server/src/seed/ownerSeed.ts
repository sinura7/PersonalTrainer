import { ownerGyms, GYM_AF_CONTRELLE, GYM_AF_WESTON, GYM_HOME } from '../domain/gyms.js';
import type { MemorySeed } from '../repository/port.js';
import type {
  ActivityBlockRecord,
  ActivitySessionRecord,
  ActivityStrengthSetRecord,
  ExerciseRecord,
  GymEquipmentRecord,
  ProgramCycleRecord,
  SetLogRecord,
  WorkoutSessionRecord,
} from '../domain/types.js';
import { BUILTIN_CATALOG } from './catalog.generated.js';

export const SEED_USER_ID = '00000000-0000-4000-8000-000000000001';
export const SEED_NOW_MS = 1_735_689_600_000; // 2025-01-01T00:00:00Z, deterministic

const CUSTOM_BAND: ExerciseRecord = {
  id: 'ex-custom-band-pull-apart',
  name: 'Band Pull-Apart',
  muscleGroup: 'Rear delts',
  notes: 'Owner custom band lift used to prove BAND history is shared.',
  isCustom: true,
  equipment: 'BAND',
  loadType: 'EXTERNAL',
  movementKey: 'rear-delt',
  imageKey: null,
  nameKey: 'band pull-apart',
  primaryMuscle: 'rear_delts',
};

function session(
  id: string,
  gymId: string | null,
  startedAt: number,
  routineName: string,
): WorkoutSessionRecord {
  return {
    id,
    routineId: null,
    routineName,
    date: startedAt,
    notes: '',
    durationMinutes: 45,
    startedAt,
    finishedAt: startedAt + 45 * 60_000,
    gymId,
  };
}

function setLog(
  id: string,
  sessionId: string,
  exerciseId: string,
  weightKg: number,
  reps: number,
  completedAt: number,
  extras: Partial<SetLogRecord> = {},
): SetLogRecord {
  return {
    id,
    sessionId,
    exerciseId,
    setNumber: extras.setNumber ?? 1,
    weightKg,
    reps,
    rpe: extras.rpe ?? 8,
    isWarmup: extras.isWarmup ?? false,
    completedAt,
    durationSeconds: extras.durationSeconds ?? null,
  };
}

/**
 * Deterministic owner fixture:
 * - Cotrelle cable 25 kg, Weston cable 40 kg, Unassigned cable 99 kg
 * - Barbell bench at Cotrelle, Weston, and Unassigned
 * - Pull-up at home and Weston
 * - Band pull-apart at home and work
 * - One assigned 12-week program cycle
 */
export function ownerSeed(): MemorySeed {
  const nowMs = SEED_NOW_MS;
  const tCotrelle = nowMs + 1_000;
  const tWeston = nowMs + 2_000;
  const tUnassigned = nowMs + 3_000;
  const tHome = nowMs + 4_000;
  const tWork = nowMs + 5_000;
  const tWarmup = nowMs + 500;

  const workoutSessions: WorkoutSessionRecord[] = [
    session('ws-cotrelle-push', GYM_AF_CONTRELLE, tCotrelle, 'Push'),
    session('ws-weston-push', GYM_AF_WESTON, tWeston, 'Push'),
    session('ws-unassigned-push', null, tUnassigned, 'Push'),
    session('ws-home-pull', GYM_HOME, tHome, 'Pull'),
    session('ws-work-band', 'gym-work', tWork, 'Accessories'),
  ];

  const setLogs: SetLogRecord[] = [
    setLog('sl-cotrelle-cable-warmup', 'ws-cotrelle-push', 'ex-overhead-cable-triceps-extension', 10, 12, tWarmup, {
      isWarmup: true,
    }),
    setLog('sl-cotrelle-cable', 'ws-cotrelle-push', 'ex-overhead-cable-triceps-extension', 25, 10, tCotrelle),
    setLog('sl-weston-cable', 'ws-weston-push', 'ex-overhead-cable-triceps-extension', 40, 8, tWeston),
    setLog('sl-unassigned-cable', 'ws-unassigned-push', 'ex-overhead-cable-triceps-extension', 99, 5, tUnassigned),
    setLog('sl-cotrelle-machine', 'ws-cotrelle-push', 'ex-machine-chest-press', 50, 10, tCotrelle + 10),
    setLog('sl-weston-machine', 'ws-weston-push', 'ex-machine-chest-press', 70, 8, tWeston + 10),
    setLog('sl-unassigned-machine', 'ws-unassigned-push', 'ex-machine-chest-press', 120, 3, tUnassigned + 10),
    setLog('sl-cotrelle-bench', 'ws-cotrelle-push', 'ex-barbell-bench-press', 80, 5, tCotrelle + 20),
    setLog('sl-weston-bench', 'ws-weston-push', 'ex-barbell-bench-press', 85, 5, tWeston + 20),
    setLog('sl-unassigned-bench', 'ws-unassigned-push', 'ex-barbell-bench-press', 82.5, 5, tUnassigned + 20),
    setLog('sl-home-pullup', 'ws-home-pull', 'ex-pull-up', 0, 8, tHome),
    setLog('sl-weston-pullup', 'ws-weston-push', 'ex-pull-up', 0, 10, tWeston + 30),
    setLog('sl-home-band', 'ws-home-pull', 'ex-custom-band-pull-apart', 15, 15, tHome + 10),
    setLog('sl-work-band', 'ws-work-band', 'ex-custom-band-pull-apart', 20, 12, tWork),
    setLog('sl-home-hyper', 'ws-home-pull', 'ex-hyper-pro-45-degree-back-extension', 10, 12, tHome + 20),
    setLog('sl-cotrelle-smith', 'ws-cotrelle-push', 'ex-smith-machine-bench-press', 60, 8, tCotrelle + 40),
    setLog('sl-weston-smith', 'ws-weston-push', 'ex-smith-machine-bench-press', 65, 8, tWeston + 40),
  ];

  const activitySessions: ActivitySessionRecord[] = [
    {
      id: 'as-weston-cable',
      status: 'COMPLETED',
      title: 'Weston accessories',
      performedStartInstantMs: tWeston + 86_400_000,
      gymId: GYM_AF_WESTON,
    },
  ];
  const activityBlocks: ActivityBlockRecord[] = [
    {
      id: 'ab-weston-cable',
      sessionId: 'as-weston-cable',
      exerciseId: 'ex-overhead-cable-triceps-extension',
      equipment: 'CABLE',
      loadType: 'STACK',
    },
  ];
  const activityStrengthSets: ActivityStrengthSetRecord[] = [
    {
      id: 'ass-weston-cable',
      blockId: 'ab-weston-cable',
      setNumber: 1,
      weightKg: 42.5,
      reps: 8,
      rpe: 8,
      isWarmup: false,
      completedAtMs: tWeston + 86_400_000,
    },
  ];

  const programCycles: ProgramCycleRecord[] = [
    {
      id: 'cycle-kinobody-assigned',
      name: 'Kinobody A/B — assigned',
      splitKind: 'KINOBODY_AB',
      startEpochDay: 20_454,
      weeks: 12,
      currentWeek: 1,
      blockIndex: 1,
      isDeload: false,
      historyScope: 'PER_GYM',
      gymId: GYM_AF_CONTRELLE,
      status: 'ACTIVE',
      createdAtMs: nowMs,
      updatedAtMs: nowMs,
    },
  ];

  const gymEquipment: GymEquipmentRecord[] = [
    { gymId: GYM_HOME, exerciseId: 'ex-hyper-pro-45-degree-back-extension', available: true, machineName: 'Freak Athlete Hyper Pro' },
    { gymId: GYM_HOME, exerciseId: 'ex-barbell-bench-press', available: true, machineName: null },
    { gymId: GYM_HOME, exerciseId: 'ex-pull-up', available: true, machineName: 'Pull-up bar' },
    { gymId: GYM_HOME, exerciseId: 'ex-custom-band-pull-apart', available: true, machineName: null },
    { gymId: GYM_HOME, exerciseId: 'ex-machine-chest-press', available: false, machineName: null },
    { gymId: GYM_HOME, exerciseId: 'ex-overhead-cable-triceps-extension', available: false, machineName: null },
    { gymId: GYM_AF_CONTRELLE, exerciseId: 'ex-machine-chest-press', available: true, machineName: 'Cotrelle chest press' },
    { gymId: GYM_AF_CONTRELLE, exerciseId: 'ex-overhead-cable-triceps-extension', available: true, machineName: 'Cotrelle cable stack' },
    { gymId: GYM_AF_CONTRELLE, exerciseId: 'ex-barbell-bench-press', available: true, machineName: null },
    { gymId: GYM_AF_CONTRELLE, exerciseId: 'ex-smith-machine-bench-press', available: true, machineName: 'Cotrelle Smith' },
    { gymId: GYM_AF_WESTON, exerciseId: 'ex-machine-chest-press', available: true, machineName: 'Weston chest press' },
    { gymId: GYM_AF_WESTON, exerciseId: 'ex-overhead-cable-triceps-extension', available: true, machineName: 'Weston cable stack' },
    { gymId: GYM_AF_WESTON, exerciseId: 'ex-barbell-bench-press', available: true, machineName: null },
    { gymId: GYM_AF_WESTON, exerciseId: 'ex-smith-machine-bench-press', available: false, machineName: null },
  ];

  return {
    userId: SEED_USER_ID,
    nowMs,
    gyms: ownerGyms(nowMs),
    exercises: [...BUILTIN_CATALOG, CUSTOM_BAND],
    workoutSessions,
    setLogs,
    activitySessions,
    activityBlocks,
    activityStrengthSets,
    programCycles,
    gymEquipment,
  };
}
