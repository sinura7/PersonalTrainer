import {
  DELOAD_WEEKS,
  isDeloadWeek,
} from '../domain/gymScope.js';
import { gymById } from '../domain/gyms.js';
import type {
  EquipmentType,
  ExerciseRecord,
  GymEquipmentRecord,
  GymRecord,
  ProgramDayExercise,
  ProgramDayPlan,
  ProgramHistoryScope,
  ProgramSnapshot,
  ProgramSplitKind,
  Weekday,
} from '../domain/types.js';

export const DEFAULT_WEEKDAYS: Weekday[] = ['MONDAY', 'WEDNESDAY', 'FRIDAY'];

export interface DayTemplateExercise {
  exerciseId: string;
  targetSets: number;
  targetReps: number;
  restSeconds: number;
  targetSeconds?: number | null;
  targetWeightKg?: number | null;
}

export interface ProposeInput {
  name: string;
  weeks?: number;
  splitKind?: ProgramSplitKind;
  startEpochDay: number;
  historyScope?: ProgramHistoryScope;
  weekdays?: Weekday[];
  /** Planned gym per weekday. Missing weekdays fall back to defaultGymId. */
  gymByWeekday?: Partial<Record<Weekday, string>>;
  defaultGymId?: string | null;
}

const A_DAY: DayTemplateExercise[] = [
  { exerciseId: 'ex-barbell-back-squat', targetSets: 4, targetReps: 6, restSeconds: 180 },
  { exerciseId: 'ex-barbell-bench-press', targetSets: 4, targetReps: 6, restSeconds: 180 },
  { exerciseId: 'ex-barbell-row', targetSets: 3, targetReps: 8, restSeconds: 120 },
  { exerciseId: 'ex-overhead-cable-triceps-extension', targetSets: 3, targetReps: 12, restSeconds: 90 },
];

const B_DAY: DayTemplateExercise[] = [
  { exerciseId: 'ex-romanian-deadlift', targetSets: 4, targetReps: 6, restSeconds: 180 },
  { exerciseId: 'ex-overhead-press', targetSets: 4, targetReps: 6, restSeconds: 150 },
  { exerciseId: 'ex-pull-up', targetSets: 3, targetReps: 8, restSeconds: 120 },
  { exerciseId: 'ex-machine-chest-press', targetSets: 3, targetReps: 10, restSeconds: 90 },
];

export function generateProgramSnapshot(
  input: ProposeInput,
  exercises: ExerciseRecord[],
  gyms: GymRecord[],
  equipment: GymEquipmentRecord[],
): ProgramSnapshot {
  const weeks = input.weeks ?? 12;
  const weekdays = input.weekdays ?? DEFAULT_WEEKDAYS;
  const splitKind = input.splitKind ?? 'KINOBODY_AB';
  const historyScope = input.historyScope ?? 'PER_GYM';
  const exerciseById = new Map(exercises.map((exercise) => [exercise.id, exercise]));
  const days: ProgramDayPlan[] = [];

  for (let week = 1; week <= weeks; week += 1) {
    const weekKind = isDeloadWeek(week) ? 'deload' : 'loading';
    weekdays.forEach((weekday, dayIndex) => {
      const slot = kinobodySlot(week, dayIndex);
      const template = slot === 'A' ? A_DAY : B_DAY;
      const plannedGymId =
        input.gymByWeekday?.[weekday] ?? input.defaultGymId ?? gyms[0]?.id ?? null;
      const gym = plannedGymId ? gymById(gyms, plannedGymId) : undefined;
      days.push({
        weekIndex: week,
        weekday,
        weekKind,
        routineName: `Week ${week} ${weekday} ${slot}`,
        plannedGymId,
        plannedGymName: gym?.name ?? null,
        exercises: template.map((item) =>
          toDayExercise(item, weekKind, plannedGymId, exerciseById, equipment),
        ),
      });
    });
  }

  return {
    name: input.name,
    splitKind,
    weeks,
    startEpochDay: input.startEpochDay,
    historyScope,
    deloadWeeks: [...DELOAD_WEEKS].filter((week) => week <= weeks),
    days,
  };
}

function kinobodySlot(week: number, dayIndex: number): 'A' | 'B' {
  const evenWeek = week % 2 === 0;
  const evenDay = dayIndex % 2 === 0;
  if (!evenWeek) return evenDay ? 'A' : 'B';
  return evenDay ? 'B' : 'A';
}

function toDayExercise(
  item: DayTemplateExercise,
  weekKind: 'loading' | 'deload',
  gymId: string | null,
  exerciseById: Map<string, ExerciseRecord>,
  equipment: GymEquipmentRecord[],
): ProgramDayExercise {
  const exercise = exerciseById.get(item.exerciseId);
  const equipmentType: EquipmentType = exercise?.equipment ?? 'OTHER';
  const loadingSets = item.targetSets;
  // Deload dose is a Phase 3 decision; Phase 2 preview uses a placeholder −50% sets, same lifts.
  const targetSets = weekKind === 'deload' ? Math.max(1, Math.round(loadingSets * 0.5)) : loadingSets;
  return {
    exerciseId: item.exerciseId,
    exerciseName: exercise?.name ?? item.exerciseId,
    equipment: equipmentType,
    targetSets,
    targetReps: item.targetReps,
    targetSeconds: item.targetSeconds ?? null,
    restSeconds: item.restSeconds,
    targetWeightKg: item.targetWeightKg ?? null,
    availableAtGym: isAvailable(item.exerciseId, equipmentType, gymId, equipment),
  };
}

function isAvailable(
  exerciseId: string,
  equipment: EquipmentType,
  gymId: string | null,
  inventory: GymEquipmentRecord[],
): boolean {
  if (!gymId) return true;
  const row = inventory.find((item) => item.gymId === gymId && item.exerciseId === exerciseId);
  if (row) return row.available;
  // No inventory row: free weights / bodyweight default available; machines default unknown→true
  // only when the gym has no inventory at all.
  const gymHasInventory = inventory.some((item) => item.gymId === gymId);
  if (!gymHasInventory) return true;
  if (equipment === 'MACHINE' || equipment === 'CABLE' || equipment === 'SMITH' || equipment === 'HYPER_PRO') {
    return false;
  }
  return true;
}

export interface ProgramEdit {
  name?: string;
  swapGym?: { weekday: Weekday; gymId: string; weekIndex?: number };
  replaceExercise?: {
    weekIndex?: number;
    weekday?: Weekday;
    fromExerciseId: string;
    toExerciseId: string;
  };
  setDayGym?: { weekIndex: number; weekday: Weekday; gymId: string };
}

export function applyProgramEdit(
  snapshot: ProgramSnapshot,
  edit: ProgramEdit,
  exercises: ExerciseRecord[],
  gyms: GymRecord[],
  equipment: GymEquipmentRecord[],
): { snapshot: ProgramSnapshot; summary: string } {
  const next: ProgramSnapshot = structuredClone(snapshot);
  const notes: string[] = [];
  const exerciseById = new Map(exercises.map((exercise) => [exercise.id, exercise]));

  if (edit.name && edit.name !== next.name) {
    notes.push(`Renamed to ${edit.name}`);
    next.name = edit.name;
  }

  if (edit.swapGym) {
    const gym = gymById(gyms, edit.swapGym.gymId);
    if (!gym) {
      throw new Error(`Unknown gym ${edit.swapGym.gymId}`);
    }
    for (const day of next.days) {
      if (day.weekday !== edit.swapGym.weekday) continue;
      if (edit.swapGym.weekIndex !== undefined && day.weekIndex !== edit.swapGym.weekIndex) continue;
      day.plannedGymId = gym.id;
      day.plannedGymName = gym.name;
      day.exercises = day.exercises.map((item) => ({
        ...item,
        availableAtGym: isAvailable(item.exerciseId, item.equipment, gym.id, equipment),
      }));
    }
    notes.push(
      edit.swapGym.weekIndex
        ? `Moved ${edit.swapGym.weekday} week ${edit.swapGym.weekIndex} to ${gym.name}`
        : `Moved every ${edit.swapGym.weekday} to ${gym.name}`,
    );
  }

  if (edit.setDayGym) {
    const gym = gymById(gyms, edit.setDayGym.gymId);
    if (!gym) throw new Error(`Unknown gym ${edit.setDayGym.gymId}`);
    const day = next.days.find(
      (row) => row.weekIndex === edit.setDayGym?.weekIndex && row.weekday === edit.setDayGym.weekday,
    );
    if (!day) throw new Error('That program day was not found.');
    day.plannedGymId = gym.id;
    day.plannedGymName = gym.name;
    day.exercises = day.exercises.map((item) => ({
      ...item,
      availableAtGym: isAvailable(item.exerciseId, item.equipment, gym.id, equipment),
    }));
    notes.push(`Set week ${day.weekIndex} ${day.weekday} gym to ${gym.name}`);
  }

  if (edit.replaceExercise) {
    const replacement = exerciseById.get(edit.replaceExercise.toExerciseId);
    if (!replacement) {
      throw new Error(`Unknown exercise ${edit.replaceExercise.toExerciseId}`);
    }
    let count = 0;
    for (const day of next.days) {
      if (edit.replaceExercise.weekIndex !== undefined && day.weekIndex !== edit.replaceExercise.weekIndex) {
        continue;
      }
      if (edit.replaceExercise.weekday !== undefined && day.weekday !== edit.replaceExercise.weekday) {
        continue;
      }
      day.exercises = day.exercises.map((item) => {
        if (item.exerciseId !== edit.replaceExercise?.fromExerciseId) return item;
        count += 1;
        return {
          ...item,
          exerciseId: replacement.id,
          exerciseName: replacement.name,
          equipment: replacement.equipment,
          availableAtGym: isAvailable(replacement.id, replacement.equipment, day.plannedGymId, equipment),
        };
      });
    }
    notes.push(
      `Replaced ${edit.replaceExercise.fromExerciseId} with ${replacement.name} on ${count} day(s)`,
    );
  }

  if (notes.length === 0) {
    notes.push('No field changes');
  }
  return { snapshot: next, summary: notes.join('; ') };
}
