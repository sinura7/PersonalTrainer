import { readFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { isGymSpecific } from '../src/domain/gymScope.js';
import { EQUIPMENT_TYPES, LOAD_TYPES } from '../src/domain/types.js';
import { BUILTIN_CATALOG, CATALOG_SEARCH_TERMS } from '../src/seed/catalog.generated.js';
import {
  GENERATED_CATALOG_PATH,
  generateCatalogSource,
  loadAndroidCatalog,
} from '../scripts/generate-catalog.js';

const V11_NEW_LIFTS = [
  'ex-hyper-pro-45-degree-back-extension-hold',
  'ex-hyper-pro-ql-side-bend',
  'ex-slant-board-patrick-step-up',
  'ex-slant-board-atg-split-squat',
  'ex-heel-elevated-atg-split-squat',
  'ex-slant-board-soleus-raise',
  'ex-slant-board-tibialis-raise',
  'ex-heel-elevated-soleus-raise',
  'ex-heel-elevated-tibialis-raise',
  'ex-copenhagen-plank-short-lever',
  'ex-copenhagen-plank-full-lever',
  'ex-suitcase-carry',
  'ex-banded-pallof-press',
  'ex-cable-pallof-press',
] as const;

describe('MCP catalog sync with Android Catalog v11', () => {
  const android = loadAndroidCatalog();

  it('keeps catalog.generated.ts identical to the Android sources', () => {
    expect(readFileSync(GENERATED_CATALOG_PATH, 'utf8')).toBe(generateCatalogSource());
  });

  it('ships all 157 Catalog v11 lifts with matching ids and metadata', () => {
    expect(android.version).toBe(11);
    expect(android.lifts).toHaveLength(157);
    expect(BUILTIN_CATALOG).toHaveLength(157);
    expect(BUILTIN_CATALOG.map((row) => row.id)).toEqual(android.lifts.map((row) => row.id));

    for (const [index, lift] of android.lifts.entries()) {
      const row = BUILTIN_CATALOG[index];
      expect(row).toMatchObject({
        id: lift.id,
        name: lift.name,
        muscleGroup: lift.muscleGroup,
        notes: '',
        isCustom: false,
        equipment: lift.equipment,
        loadType: lift.loadType,
        movementKey: lift.movementKey,
        imageKey: lift.imageKey,
        nameKey: lift.nameKey,
        primaryMuscle: lift.primaryMuscle,
      });
      expect(EQUIPMENT_TYPES).toContain(lift.equipment);
      expect(LOAD_TYPES).toContain(lift.loadType);
      expect(lift.imageKey).toBe(lift.id.replace(/-/g, '_'));
    }
  });

  it('includes the 14 Kinobody longevity, Hyper Pro, and slant-board lifts', () => {
    const ids = new Set(BUILTIN_CATALOG.map((row) => row.id));
    for (const id of V11_NEW_LIFTS) {
      expect(ids.has(id)).toBe(true);
    }

    const byId = new Map(BUILTIN_CATALOG.map((row) => [row.id, row]));
    expect(byId.get('ex-hyper-pro-45-degree-back-extension-hold')?.equipment).toBe('HYPER_PRO');
    expect(byId.get('ex-hyper-pro-ql-side-bend')?.equipment).toBe('HYPER_PRO');
    expect(byId.get('ex-cable-pallof-press')?.equipment).toBe('CABLE');
    expect(byId.get('ex-banded-pallof-press')?.equipment).toBe('BAND');
    expect(byId.get('ex-suitcase-carry')?.equipment).toBe('DUMBBELL');
    expect(byId.get('ex-slant-board-atg-split-squat')?.equipment).toBe('BODYWEIGHT');

    expect(isGymSpecific('HYPER_PRO')).toBe(true);
    expect(isGymSpecific('CABLE')).toBe(true);
    expect(isGymSpecific('BAND')).toBe(false);
    expect(isGymSpecific('BODYWEIGHT')).toBe(false);
    expect(isGymSpecific('DUMBBELL')).toBe(false);
  });

  it('copies CatalogMeta search terms, including the new v11 nicknames', () => {
    expect(Object.keys(CATALOG_SEARCH_TERMS)).toEqual(android.searchTerms.map((row) => row.id));
    for (const row of android.searchTerms) {
      expect(CATALOG_SEARCH_TERMS[row.id]).toEqual(row.terms);
    }
    expect(CATALOG_SEARCH_TERMS['ex-banded-pallof-press']).toEqual(['band pallof', 'pallof']);
    expect(CATALOG_SEARCH_TERMS['ex-slant-board-tibialis-raise']).toEqual(['slant tibialis', 'tib raise']);
  });
});
