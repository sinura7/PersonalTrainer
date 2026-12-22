/**
 * Server-side mirror of `domain/GymScope.kt`.
 *
 * Gym-specific equipment keeps history per gym. Everything else is shared
 * across every gym, including Unassigned sessions. Unassigned machine
 * history never feeds a named gym.
 */
import type { EquipmentType } from './types.js';

export const GYM_SPECIFIC: ReadonlySet<EquipmentType> = new Set([
  'MACHINE',
  'CABLE',
  'SMITH',
  'HYPER_PRO',
]);

export const RECORD_BUCKET_SHARED = 'shared';

export type HistoryScope =
  | { kind: 'Shared' }
  | { kind: 'AtGym'; gymId: string | null };

export function isGymSpecific(equipment: EquipmentType): boolean {
  return GYM_SPECIFIC.has(equipment);
}

export function historyScopeOf(
  equipment: EquipmentType,
  sessionGymId: string | null,
): HistoryScope {
  return isGymSpecific(equipment)
    ? { kind: 'AtGym', gymId: sessionGymId }
    : { kind: 'Shared' };
}

/**
 * SQL-equivalent of `ws.gymId IS :scopeGymId`. Shared skips the gym filter.
 * `===` matches SQLite `IS` for both named gyms and Unassigned (`null`).
 */
export function sessionMatchesScope(
  scope: HistoryScope,
  sessionGymId: string | null,
): boolean {
  switch (scope.kind) {
    case 'Shared':
      return true;
    case 'AtGym':
      return sessionGymId === scope.gymId;
    default: {
      const exhaustive: never = scope;
      return exhaustive;
    }
  }
}

/** Whether a logged set belongs in a query for this exercise at `queryGymId`. */
export function setVisibleAtGym(
  equipment: EquipmentType,
  sessionGymId: string | null,
  queryGymId: string,
): boolean {
  return sessionMatchesScope(historyScopeOf(equipment, queryGymId), sessionGymId);
}

/**
 * Record standing-bests bucket: machines per gym (`null` = Unassigned),
 * free weights overall (`shared`). Mirrors `GymScope.recordBucket`.
 */
export function recordBucket(
  equipment: EquipmentType | null,
  sessionGymId: string | null,
): string | null {
  if (equipment !== null && isGymSpecific(equipment)) {
    return sessionGymId;
  }
  return RECORD_BUCKET_SHARED;
}

export function recordKey(
  exerciseId: string,
  equipment: EquipmentType | null,
  sessionGymId: string | null,
): { exerciseId: string; bucket: string | null } {
  return { exerciseId, bucket: recordBucket(equipment, sessionGymId) };
}

/** Deload weeks of a 12-week cycle (`ProgramCycleWeeks` in Phase1Models.kt). */
export const PROGRAM_CYCLE_LENGTH = 12;
export const DELOAD_WEEKS: ReadonlySet<number> = new Set([4, 8, 12]);

export function isDeloadWeek(week: number): boolean {
  return DELOAD_WEEKS.has(week);
}

export function blockIndexForWeek(week: number): number {
  if (week <= 4) return 1;
  if (week <= 8) return 2;
  return 3;
}
