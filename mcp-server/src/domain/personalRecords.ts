/**
 * Mirror of `PersonalRecords.kt` standing bests. Warm-up sets are excluded
 * by the caller before these functions run.
 */
import type { LoadClass } from './types.js';

export const MAX_REPS_FOR_ESTIMATE = 12;

export type PersonalRecordKind = 'WEIGHT' | 'REPS_AT_WEIGHT' | 'ESTIMATED_ONE_REP_MAX' | 'REPS';

export interface RecordSet {
  setId: string;
  sessionId: string;
  weightKg: number;
  reps: number;
  completedAt: number;
}

export interface PersonalRecord {
  kind: PersonalRecordKind;
  setId: string;
  sessionId: string;
  weightKg: number;
  reps: number;
  value: number;
  achievedAt: number;
}

export function estimatedOneRepMaxKg(weightKg: number, reps: number): number | null {
  if (weightKg <= 0 || reps <= 0) return null;
  if (reps === 1) return weightKg;
  if (reps > MAX_REPS_FOR_ESTIMATE) return null;
  return weightKg * (1 + reps / 30);
}

function bestBy(sets: RecordSet[], score: (set: RecordSet) => number | null): RecordSet | undefined {
  let best: RecordSet | undefined;
  let bestScore = Number.NEGATIVE_INFINITY;
  for (const set of sets) {
    const value = score(set);
    if (value === null) continue;
    if (
      best === undefined ||
      value > bestScore ||
      (value === bestScore && compareSets(set, best) < 0)
    ) {
      best = set;
      bestScore = value;
    }
  }
  return best;
}

function compareSets(a: RecordSet, b: RecordSet): number {
  if (a.completedAt !== b.completedAt) return a.completedAt - b.completedAt;
  if (a.sessionId !== b.sessionId) return a.sessionId < b.sessionId ? -1 : 1;
  if (a.setId !== b.setId) return a.setId < b.setId ? -1 : 1;
  if (a.weightKg !== b.weightKg) return a.weightKg - b.weightKg;
  return a.reps - b.reps;
}

function toRecord(kind: PersonalRecordKind, set: RecordSet, value: number): PersonalRecord {
  return {
    kind,
    setId: set.setId,
    sessionId: set.sessionId,
    weightKg: set.weightKg,
    reps: set.reps,
    value,
    achievedAt: set.completedAt,
  };
}

export function bests(
  history: RecordSet[],
  loadClass: LoadClass,
): Partial<Record<PersonalRecordKind, PersonalRecord>> {
  const result: Partial<Record<PersonalRecordKind, PersonalRecord>> = {};
  const repsAreTheMeasure = loadClass !== 'LOADED';

  if (repsAreTheMeasure) {
    const mostReps = bestBy(history, (set) => set.reps);
    if (mostReps) {
      result.REPS = toRecord('REPS', mostReps, mostReps.reps);
    }
    if (loadClass === 'BODYWEIGHT_ADDED') {
      const heaviest = bestBy(
        history.filter((set) => set.weightKg > 0),
        (set) => set.weightKg,
      );
      if (heaviest) {
        result.WEIGHT = toRecord('WEIGHT', heaviest, heaviest.weightKg);
      }
    }
    return result;
  }

  const heaviest = bestBy(history, (set) => set.weightKg);
  if (heaviest) {
    result.WEIGHT = toRecord('WEIGHT', heaviest, heaviest.weightKg);
  }
  const e1rmSet = bestBy(history, (set) => estimatedOneRepMaxKg(set.weightKg, set.reps));
  if (e1rmSet) {
    const estimate = estimatedOneRepMaxKg(e1rmSet.weightKg, e1rmSet.reps);
    if (estimate !== null) {
      result.ESTIMATED_ONE_REP_MAX = toRecord('ESTIMATED_ONE_REP_MAX', e1rmSet, estimate);
    }
  }
  const topWeight = result.WEIGHT?.weightKg;
  if (topWeight !== undefined) {
    const repsAtWeight = bestBy(
      history.filter((set) => set.weightKg === topWeight),
      (set) => set.reps,
    );
    if (repsAtWeight) {
      result.REPS_AT_WEIGHT = toRecord('REPS_AT_WEIGHT', repsAtWeight, repsAtWeight.reps);
    }
  }
  return result;
}
