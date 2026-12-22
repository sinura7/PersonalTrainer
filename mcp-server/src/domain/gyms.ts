/**
 * The five owner gyms from `GymSeed.kt`.
 *
 * Display name is spelled **Cotrelle**. The stable id keeps the older
 * `contrelle` spelling used by backups, migrations, and tests.
 */
import type { GymRecord } from './types.js';

export const GYM_HOME = 'gym-home';
export const GYM_AF_CONTRELLE = 'gym-af-contrelle';
export const GYM_AF_MAJOR_MACKENZIE = 'gym-af-major-mackenzie';
export const GYM_AF_WESTON = 'gym-af-weston';
export const GYM_WORK = 'gym-work';

export const OWNER_GYM_SEED: ReadonlyArray<
  Pick<GymRecord, 'id' | 'name' | 'shortName' | 'badge' | 'sortOrder'>
> = [
  { id: GYM_HOME, name: 'Home workout', shortName: 'Home', badge: 'HM', sortOrder: 0 },
  {
    id: GYM_AF_CONTRELLE,
    name: 'Anytime Fitness Cotrelle',
    shortName: 'Cotrelle',
    badge: 'CT',
    sortOrder: 1,
  },
  {
    id: GYM_AF_MAJOR_MACKENZIE,
    name: 'Anytime Fitness Major Mackenzie',
    shortName: 'Major Mac',
    badge: 'MM',
    sortOrder: 2,
  },
  {
    id: GYM_AF_WESTON,
    name: 'Anytime Fitness Weston',
    shortName: 'Weston',
    badge: 'WS',
    sortOrder: 3,
  },
  { id: GYM_WORK, name: 'Work gym', shortName: 'Work', badge: 'WK', sortOrder: 4 },
];

export function ownerGyms(nowMs: number): GymRecord[] {
  return OWNER_GYM_SEED.map((row) => ({
    ...row,
    archivedAtMs: null,
    createdAtMs: nowMs,
    updatedAtMs: nowMs,
  }));
}

export function gymById(gyms: GymRecord[], gymId: string): GymRecord | undefined {
  return gyms.find((gym) => gym.id === gymId);
}

export function isOwnerGymId(gymId: string): boolean {
  return OWNER_GYM_SEED.some((gym) => gym.id === gymId);
}
