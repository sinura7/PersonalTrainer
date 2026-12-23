/**
 * Regenerates `src/seed/catalog.generated.ts` from the Android catalog sources.
 *
 * Built-in lifts live in `DefaultExercises.kt`. Search nicknames live in
 * `CatalogMeta.kt`. The MCP server keeps a generated TypeScript copy so
 * `exercise_search` can run without the phone. Run this after every catalog
 * bump so the two copies cannot drift.
 *
 *   npm run generate:catalog
 *   npm run check:catalog
 */
import { readFileSync, writeFileSync } from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const SCRIPT_DIR = path.dirname(fileURLToPath(import.meta.url));
const MCP_ROOT = path.resolve(SCRIPT_DIR, '..');
const REPO_ROOT = path.resolve(MCP_ROOT, '..');

export const DEFAULT_EXERCISES_PATH = path.join(
  REPO_ROOT,
  'app/src/main/java/com/sinura/personaltrainer/domain/DefaultExercises.kt',
);
export const CATALOG_META_PATH = path.join(
  REPO_ROOT,
  'app/src/main/java/com/sinura/personaltrainer/domain/CatalogMeta.kt',
);
export const GENERATED_CATALOG_PATH = path.join(MCP_ROOT, 'src/seed/catalog.generated.ts');

export interface AndroidCatalogLift {
  id: string;
  name: string;
  muscleGroup: string;
  equipment: string;
  loadType: string;
  movementKey: string;
  imageKey: string;
  nameKey: string;
  primaryMuscle: string;
}

export interface AndroidCatalogSnapshot {
  version: number;
  lifts: AndroidCatalogLift[];
  searchTerms: Array<{ id: string; terms: string[] }>;
}

function extractCalls(source: string, name: string): string[] {
  const calls: string[] = [];
  const needle = `${name}(`;
  let index = 0;
  while (index < source.length) {
    const start = source.indexOf(needle, index);
    if (start < 0) break;
    let cursor = start + needle.length;
    let depth = 1;
    while (cursor < source.length && depth > 0) {
      const char = source[cursor];
      if (char === '(') depth += 1;
      else if (char === ')') depth -= 1;
      cursor += 1;
    }
    calls.push(source.slice(start + needle.length, cursor - 1));
    index = cursor;
  }
  return calls;
}

function namedString(block: string, field: string): string | null {
  const match = block.match(new RegExp(`${field}\\s*=\\s*"([^"]*)"`));
  return match?.[1] ?? null;
}

function namedEnum(block: string, field: string, enumName: string): string | null {
  const match = block.match(new RegExp(`${field}\\s*=\\s*${enumName}\\.([A-Z_]+)`));
  return match?.[1] ?? null;
}

/** Same rule as `MuscleNormalizer.nameKeyOf`: trim, lowercase, collapse whitespace. */
export function nameKeyOf(name: string): string {
  return name.trim().toLowerCase().replace(/\s+/g, ' ');
}

function requireField(value: string | null, label: string, context: string): string {
  if (!value) {
    throw new Error(`Android catalog parse failed: missing ${label} in ${context}`);
  }
  return value;
}

export function parseDefaultExercises(source: string): { version: number; lifts: AndroidCatalogLift[] } {
  const versionMatch = source.match(/const val CATALOG_VERSION\s*=\s*(\d+)/);
  if (!versionMatch) {
    throw new Error('Android catalog parse failed: CATALOG_VERSION not found');
  }
  const version = Number(versionMatch[1]);
  const lifts: AndroidCatalogLift[] = [];
  for (const block of extractCalls(source, 'seed')) {
    if (!/\bid\s*=\s*"/.test(block)) continue;
    const id = requireField(namedString(block, 'id'), 'id', block.slice(0, 80));
    const name = requireField(namedString(block, 'name'), 'name', id);
    lifts.push({
      id,
      name,
      muscleGroup: requireField(namedString(block, 'muscleGroup'), 'muscleGroup', id),
      equipment: requireField(namedEnum(block, 'equipment', 'EquipmentType'), 'equipment', id),
      loadType: requireField(namedEnum(block, 'loadType', 'LoadType'), 'loadType', id),
      movementKey: requireField(namedString(block, 'movementKey'), 'movementKey', id),
      imageKey: id.replace(/-/g, '_'),
      nameKey: nameKeyOf(name),
      primaryMuscle: requireField(namedString(block, 'primary'), 'primary', id),
    });
  }
  if (lifts.length === 0) {
    throw new Error('Android catalog parse failed: no seed() rows found');
  }
  const ids = new Set(lifts.map((lift) => lift.id));
  if (ids.size !== lifts.length) {
    throw new Error('Android catalog parse failed: duplicate lift ids');
  }
  return { version, lifts };
}

export function parseCatalogMeta(source: string): Array<{ id: string; terms: string[] }> {
  const rows: Array<{ id: string; terms: string[] }> = [];
  const pattern = /meta\(\s*"([^"]+)"\s*,\s*(\d+)\s*,\s*(emptySet\(\)|setOf\(([\s\S]*?)\))\s*\)/g;
  for (const match of source.matchAll(pattern)) {
    const id = match[1];
    const kind = match[3];
    if (!id || !kind) continue;
    if (kind.startsWith('emptySet')) continue;
    const inner = match[4] ?? '';
    const terms = [...inner.matchAll(/"([^"]*)"/g)].map((term) => term[1] ?? '');
    rows.push({ id, terms });
  }
  if (rows.length === 0) {
    throw new Error('CatalogMeta parse failed: no search-term rows found');
  }
  return rows;
}

export function loadAndroidCatalog(
  exercisesPath = DEFAULT_EXERCISES_PATH,
  metaPath = CATALOG_META_PATH,
): AndroidCatalogSnapshot {
  const exercises = parseDefaultExercises(readFileSync(exercisesPath, 'utf8'));
  const searchTerms = parseCatalogMeta(readFileSync(metaPath, 'utf8'));
  const liftIds = new Set(exercises.lifts.map((lift) => lift.id));
  for (const row of searchTerms) {
    if (!liftIds.has(row.id)) {
      throw new Error(`CatalogMeta search terms name unknown lift ${row.id}`);
    }
  }
  return { version: exercises.version, lifts: exercises.lifts, searchTerms };
}

function tsString(value: string): string {
  return JSON.stringify(value);
}

export function renderCatalogGenerated(snapshot: AndroidCatalogSnapshot): string {
  const liftLines = snapshot.lifts.map((lift) => {
    return (
      `  { id: ${tsString(lift.id)}, name: ${tsString(lift.name)}, muscleGroup: ${tsString(lift.muscleGroup)}, ` +
      `notes: '', isCustom: false, equipment: ${tsString(lift.equipment)}, loadType: ${tsString(lift.loadType)}, ` +
      `movementKey: ${tsString(lift.movementKey)}, imageKey: ${tsString(lift.imageKey)}, ` +
      `nameKey: ${tsString(lift.nameKey)}, primaryMuscle: ${tsString(lift.primaryMuscle)} },`
    );
  });
  const termLines = snapshot.searchTerms.map((row) => {
    const terms = row.terms.map((term) => tsString(term)).join(', ');
    return `  ${tsString(row.id)}: [${terms}],`;
  });
  return [
    '/** Generated from DefaultExercises.kt / CatalogMeta.kt. Do not edit by hand. */',
    "import type { ExerciseRecord } from '../domain/types.js';",
    '',
    'export const BUILTIN_CATALOG: ExerciseRecord[] = [',
    ...liftLines,
    '];',
    '',
    'export const CATALOG_SEARCH_TERMS: Record<string, string[]> = {',
    ...termLines,
    '};',
    '',
    '',
  ].join('\n');
}

export function generateCatalogSource(): string {
  return renderCatalogGenerated(loadAndroidCatalog());
}

function writeOrCheck(checkOnly: boolean): void {
  const next = generateCatalogSource();
  if (checkOnly) {
    const current = readFileSync(GENERATED_CATALOG_PATH, 'utf8');
    if (current !== next) {
      throw new Error(
        `${path.relative(REPO_ROOT, GENERATED_CATALOG_PATH)} is stale. Run npm run generate:catalog.`,
      );
    }
    const snapshot = loadAndroidCatalog();
    process.stdout.write(
      `catalog.generated.ts matches Android Catalog v${snapshot.version} (${snapshot.lifts.length} lifts).\n`,
    );
    return;
  }
  writeFileSync(GENERATED_CATALOG_PATH, next);
  const snapshot = loadAndroidCatalog();
  process.stdout.write(
    `Wrote ${path.relative(REPO_ROOT, GENERATED_CATALOG_PATH)} from Android Catalog v${snapshot.version} (${snapshot.lifts.length} lifts).\n`,
  );
}

const invokedDirectly =
  process.argv[1] !== undefined && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url);

if (invokedDirectly) {
  writeOrCheck(process.argv.includes('--check'));
}
