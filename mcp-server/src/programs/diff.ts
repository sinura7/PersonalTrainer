import type { ProgramDayPlan, ProgramSnapshot } from '../domain/types.js';

export interface ProgramDiffEntry {
  path: string;
  before: string | null;
  after: string | null;
}

export function diffProgramSnapshots(
  before: ProgramSnapshot,
  after: ProgramSnapshot,
): ProgramDiffEntry[] {
  const entries: ProgramDiffEntry[] = [];
  pushIfChanged(entries, 'name', before.name, after.name);
  pushIfChanged(entries, 'weeks', String(before.weeks), String(after.weeks));
  pushIfChanged(entries, 'splitKind', before.splitKind, after.splitKind);
  pushIfChanged(entries, 'historyScope', before.historyScope, after.historyScope);
  pushIfChanged(entries, 'startEpochDay', String(before.startEpochDay), String(after.startEpochDay));
  pushIfChanged(entries, 'deloadWeeks', before.deloadWeeks.join(','), after.deloadWeeks.join(','));

  const beforeDays = indexDays(before.days);
  const afterDays = indexDays(after.days);
  const keys = new Set([...beforeDays.keys(), ...afterDays.keys()]);
  for (const key of [...keys].sort()) {
    const left = beforeDays.get(key);
    const right = afterDays.get(key);
    if (!left && right) {
      entries.push({ path: `days.${key}`, before: null, after: summarizeDay(right) });
      continue;
    }
    if (left && !right) {
      entries.push({ path: `days.${key}`, before: summarizeDay(left), after: null });
      continue;
    }
    if (!left || !right) continue;
    pushIfChanged(entries, `days.${key}.plannedGymId`, left.plannedGymId, right.plannedGymId);
    pushIfChanged(entries, `days.${key}.weekKind`, left.weekKind, right.weekKind);
    pushIfChanged(entries, `days.${key}.routineName`, left.routineName, right.routineName);
    const leftEx = left.exercises.map(summarizeExercise).join(' | ');
    const rightEx = right.exercises.map(summarizeExercise).join(' | ');
    pushIfChanged(entries, `days.${key}.exercises`, leftEx, rightEx);
  }
  return entries;
}

export function renderProgramDiff(entries: ProgramDiffEntry[]): string {
  if (entries.length === 0) return 'No differences.';
  return entries
    .map((entry) => `${entry.path}: ${entry.before ?? '∅'} → ${entry.after ?? '∅'}`)
    .join('\n');
}

function indexDays(days: ProgramDayPlan[]): Map<string, ProgramDayPlan> {
  return new Map(days.map((day) => [`w${day.weekIndex}.${day.weekday}`, day]));
}

function summarizeDay(day: ProgramDayPlan): string {
  return `${day.weekday} ${day.plannedGymId ?? 'unassigned'} ${day.exercises.map((item) => item.exerciseId).join(',')}`;
}

function summarizeExercise(exercise: ProgramDayPlan['exercises'][number]): string {
  return `${exercise.exerciseId}:${exercise.targetSets}x${exercise.targetReps}:${exercise.availableAtGym ? 'ok' : 'missing'}`;
}

function pushIfChanged(
  entries: ProgramDiffEntry[],
  path: string,
  before: string | null,
  after: string | null,
): void {
  if (before !== after) {
    entries.push({ path, before, after });
  }
}
