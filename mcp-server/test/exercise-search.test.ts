import { describe, expect, it } from 'vitest';
import { MemoryTemperRepository } from '../src/repository/memoryRepository.js';
import { ownerSeed } from '../src/seed/ownerSeed.js';
import { exerciseSearch } from '../src/tools/handlers.js';

describe('exercise_search', () => {
  it('finds catalog lifts by alias and custom lifts by name', async () => {
    const repo = new MemoryTemperRepository(ownerSeed());
    const bench = await exerciseSearch(repo, { query: 'bp' });
    const ids = (bench.data as { exercises: Array<{ id: string }> }).exercises.map((row) => row.id);
    expect(ids).toContain('ex-barbell-bench-press');

    const cable = await exerciseSearch(repo, { query: 'cable', equipment: 'CABLE' });
    const cableRows = (cable.data as { exercises: Array<{ equipment: string }> }).exercises;
    expect(cableRows.length).toBeGreaterThan(0);
    expect(cableRows.every((row) => row.equipment === 'CABLE')).toBe(true);

    const band = await exerciseSearch(repo, { query: 'band pull' });
    const bandIds = (band.data as { exercises: Array<{ id: string }> }).exercises.map((row) => row.id);
    expect(bandIds).toContain('ex-custom-band-pull-apart');

    const pallof = await exerciseSearch(repo, { query: 'pallof' });
    const pallofIds = (pallof.data as { exercises: Array<{ id: string }> }).exercises.map((row) => row.id);
    expect(pallofIds).toContain('ex-banded-pallof-press');
    expect(pallofIds).toContain('ex-cable-pallof-press');

    const tibialis = await exerciseSearch(repo, { query: 'tib raise' });
    const tibialisIds = (tibialis.data as { exercises: Array<{ id: string }> }).exercises.map((row) => row.id);
    expect(tibialisIds).toContain('ex-slant-board-tibialis-raise');
  });
});
