import { beforeEach, describe, expect, it } from 'vitest';
import { MemoryTemperRepository } from '../src/repository/memoryRepository.js';
import { ownerSeed } from '../src/seed/ownerSeed.js';
import { gymList, historyExerciseByGym, historyPrs } from '../src/tools/handlers.js';

describe('gym-scoped history against seeded data', () => {
  let repo: MemoryTemperRepository;

  beforeEach(() => {
    repo = new MemoryTemperRepository(ownerSeed());
  });

  it('lists the five owner gyms with Cotrelle spelling and stable id', async () => {
    const result = await gymList(repo);
    expect(result.ok).toBe(true);
    const gyms = (result.data as { gyms: Array<{ id: string; name: string }> }).gyms;
    expect(gyms).toHaveLength(5);
    expect(gyms.map((gym) => gym.id)).toEqual([
      'gym-home',
      'gym-af-contrelle',
      'gym-af-major-mackenzie',
      'gym-af-weston',
      'gym-work',
    ]);
    const cotrelle = gyms.find((gym) => gym.id === 'gym-af-contrelle');
    expect(cotrelle?.name).toBe('Anytime Fitness Cotrelle');
  });

  it('never lets machine/cable history cross gym-af-contrelle and gym-af-weston', async () => {
    const cotrelle = await historyExerciseByGym(repo, {
      exerciseId: 'ex-overhead-cable-triceps-extension',
      gymId: 'gym-af-contrelle',
    });
    const weston = await historyExerciseByGym(repo, {
      exerciseId: 'ex-overhead-cable-triceps-extension',
      gymId: 'gym-af-weston',
    });
    expect(cotrelle.ok).toBe(true);
    expect(weston.ok).toBe(true);
    const cotrelleSets = (cotrelle.data as { sets: Array<{ weightKg: number; gymId: string | null }> }).sets;
    const westonSets = (weston.data as { sets: Array<{ weightKg: number; gymId: string | null }> }).sets;
    expect(cotrelleSets.map((set) => set.weightKg)).toEqual([25]);
    expect(westonSets.map((set) => set.weightKg).sort((a, b) => a - b)).toEqual([40, 42.5]);
    expect(cotrelleSets.every((set) => set.gymId === 'gym-af-contrelle')).toBe(true);
    expect(westonSets.every((set) => set.gymId === 'gym-af-weston')).toBe(true);
  });

  it('shares free-weight and bodyweight history across gyms, including Unassigned', async () => {
    const atCotrelle = await historyExerciseByGym(repo, {
      exerciseId: 'ex-barbell-bench-press',
      gymId: 'gym-af-contrelle',
    });
    const atWeston = await historyExerciseByGym(repo, {
      exerciseId: 'ex-barbell-bench-press',
      gymId: 'gym-af-weston',
    });
    const pullCotrelle = await historyExerciseByGym(repo, {
      exerciseId: 'ex-pull-up',
      gymId: 'gym-af-contrelle',
    });
    const pullWeston = await historyExerciseByGym(repo, {
      exerciseId: 'ex-pull-up',
      gymId: 'gym-af-weston',
    });
    const benchA = (atCotrelle.data as { sets: Array<{ weightKg: number }> }).sets.map((s) => s.weightKg).sort((a, b) => a - b);
    const benchB = (atWeston.data as { sets: Array<{ weightKg: number }> }).sets.map((s) => s.weightKg).sort((a, b) => a - b);
    expect(benchA).toEqual([80, 82.5, 85]);
    expect(benchB).toEqual(benchA);
    const repsA = (pullCotrelle.data as { sets: Array<{ reps: number }> }).sets.map((s) => s.reps).sort((a, b) => a - b);
    const repsB = (pullWeston.data as { sets: Array<{ reps: number }> }).sets.map((s) => s.reps).sort((a, b) => a - b);
    expect(repsA).toEqual([8, 10]);
    expect(repsB).toEqual(repsA);
  });

  it('never leaks unassigned machine history into a gym history or PRs', async () => {
    const history = await historyExerciseByGym(repo, {
      exerciseId: 'ex-machine-chest-press',
      gymId: 'gym-af-contrelle',
    });
    const sets = (history.data as { sets: Array<{ weightKg: number; gymId: string | null }> }).sets;
    expect(sets.map((set) => set.weightKg)).toEqual([50]);
    expect(sets.some((set) => set.weightKg === 120 || set.gymId === null)).toBe(false);

    const prs = await historyPrs(repo, {
      gymId: 'gym-af-contrelle',
      exerciseId: 'ex-machine-chest-press',
    });
    const records = (prs.data as { records: Array<{ bucket: string | null; records: { WEIGHT?: { value: number } } }> }).records;
    expect(records).toHaveLength(1);
    expect(records[0]?.bucket).toBe('gym-af-contrelle');
    expect(records[0]?.records.WEIGHT?.value).toBe(50);
    expect(records.some((row) => row.bucket === null)).toBe(false);
    expect(records.some((row) => row.records.WEIGHT?.value === 120)).toBe(false);
  });

  it('keeps machine PRs per gym and free-weight PRs global', async () => {
    const cotrelle = await historyPrs(repo, { gymId: 'gym-af-contrelle' });
    const weston = await historyPrs(repo, { gymId: 'gym-af-weston' });
    const cotrelleRows = (cotrelle.data as { records: Array<{ exerciseId: string; bucket: string | null; records: { WEIGHT?: { value: number } } }> }).records;
    const westonRows = (weston.data as { records: Array<{ exerciseId: string; bucket: string | null; records: { WEIGHT?: { value: number } } }> }).records;

    const cableC = cotrelleRows.find((row) => row.exerciseId === 'ex-overhead-cable-triceps-extension');
    const cableW = westonRows.find((row) => row.exerciseId === 'ex-overhead-cable-triceps-extension');
    expect(cableC?.bucket).toBe('gym-af-contrelle');
    expect(cableC?.records.WEIGHT?.value).toBe(25);
    expect(cableW?.bucket).toBe('gym-af-weston');
    expect(cableW?.records.WEIGHT?.value).toBe(42.5);

    const benchC = cotrelleRows.find((row) => row.exerciseId === 'ex-barbell-bench-press');
    const benchW = westonRows.find((row) => row.exerciseId === 'ex-barbell-bench-press');
    expect(benchC?.bucket).toBe('shared');
    expect(benchW?.bucket).toBe('shared');
    expect(benchC?.records.WEIGHT?.value).toBe(85);
    expect(benchW?.records.WEIGHT?.value).toBe(85);
  });

  it('excludes warm-up sets from default history', async () => {
    const history = await historyExerciseByGym(repo, {
      exerciseId: 'ex-overhead-cable-triceps-extension',
      gymId: 'gym-af-contrelle',
    });
    const sets = (history.data as { sets: Array<{ weightKg: number }> }).sets;
    expect(sets.some((set) => set.weightKg === 10)).toBe(false);
  });
});
