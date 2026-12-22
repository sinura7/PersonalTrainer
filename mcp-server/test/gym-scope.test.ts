import { describe, expect, it } from 'vitest';
import {
  historyScopeOf,
  isGymSpecific,
  recordBucket,
  sessionMatchesScope,
  setVisibleAtGym,
} from '../src/domain/gymScope.js';
import { EQUIPMENT_TYPES } from '../src/domain/types.js';

describe('GymScope mirror', () => {
  it('classifies MACHINE, CABLE, SMITH, and HYPER_PRO as gym-specific', () => {
    expect(isGymSpecific('MACHINE')).toBe(true);
    expect(isGymSpecific('CABLE')).toBe(true);
    expect(isGymSpecific('SMITH')).toBe(true);
    expect(isGymSpecific('HYPER_PRO')).toBe(true);
  });

  it('classifies free weights, bands, bodyweight, and other as shared', () => {
    for (const equipment of EQUIPMENT_TYPES) {
      if (['MACHINE', 'CABLE', 'SMITH', 'HYPER_PRO'].includes(equipment)) continue;
      expect(isGymSpecific(equipment)).toBe(false);
      expect(historyScopeOf(equipment, 'gym-af-contrelle')).toEqual({ kind: 'Shared' });
    }
  });

  it('uses IS semantics: unassigned machine history matches only Unassigned', () => {
    const unassigned = historyScopeOf('CABLE', null);
    expect(sessionMatchesScope(unassigned, null)).toBe(true);
    expect(sessionMatchesScope(unassigned, 'gym-af-contrelle')).toBe(false);
    expect(setVisibleAtGym('CABLE', null, 'gym-af-contrelle')).toBe(false);
    expect(setVisibleAtGym('CABLE', 'gym-af-weston', 'gym-af-contrelle')).toBe(false);
    expect(setVisibleAtGym('CABLE', 'gym-af-contrelle', 'gym-af-contrelle')).toBe(true);
  });

  it('lets shared lifts see every gym including Unassigned', () => {
    expect(setVisibleAtGym('BARBELL', null, 'gym-af-contrelle')).toBe(true);
    expect(setVisibleAtGym('BODYWEIGHT', 'gym-home', 'gym-af-weston')).toBe(true);
    expect(setVisibleAtGym('BAND', 'gym-work', 'gym-home')).toBe(true);
  });

  it('buckets machine records per gym and free-weight records as shared', () => {
    expect(recordBucket('MACHINE', 'gym-af-contrelle')).toBe('gym-af-contrelle');
    expect(recordBucket('MACHINE', null)).toBeNull();
    expect(recordBucket('BARBELL', 'gym-af-weston')).toBe('shared');
    expect(recordBucket('BARBELL', null)).toBe('shared');
  });
});
