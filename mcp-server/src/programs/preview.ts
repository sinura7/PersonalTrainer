import type { ProgramSnapshot } from '../domain/types.js';

export function renderProgramPreview(snapshot: ProgramSnapshot, version: number): string {
  const lines: string[] = [
    `${snapshot.name} — draft version ${version}`,
    `${snapshot.weeks} weeks, ${snapshot.splitKind}, history ${snapshot.historyScope}`,
    `Deload weeks: ${snapshot.deloadWeeks.join(', ') || 'none'}`,
    '',
  ];

  for (let week = 1; week <= snapshot.weeks; week += 1) {
    const days = snapshot.days.filter((day) => day.weekIndex === week);
    const kind = days[0]?.weekKind ?? 'loading';
    lines.push(`Week ${week} (${kind})`);
    for (const day of days) {
      const gym = day.plannedGymName ?? 'Unassigned';
      lines.push(`  ${day.weekday} @ ${gym} — ${day.routineName}`);
      for (const exercise of day.exercises) {
        const flag = exercise.availableAtGym ? '' : ' [not in gym inventory]';
        const load =
          exercise.targetWeightKg === null ? '' : ` @ ${exercise.targetWeightKg} kg`;
        lines.push(
          `    ${exercise.exerciseName}: ${exercise.targetSets}×${exercise.targetReps}${load}, rest ${exercise.restSeconds}s${flag}`,
        );
      }
    }
    lines.push('');
  }
  return lines.join('\n').trimEnd();
}
